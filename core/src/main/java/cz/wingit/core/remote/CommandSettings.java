package cz.wingit.core.remote;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.eclipse.jgit.errors.ConfigInvalidException;
import org.eclipse.jgit.lib.Config;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.storage.file.FileBasedConfig;
import org.eclipse.jgit.util.FS;

/**
 * Finds settings of a repository itself (its {@code .git/config} and hooks, not the user's global
 * configuration) that make {@code git fetch} or a merge tried in advance run a program. A repository that came as a downloaded archive
 * brings these along, and Git honors them; WinGit must not run Git there on its own, only when the user asks.
 */
public final class CommandSettings {

    /**
     * {@code section.key} (lower case) that hold a command or program Git may run during a fetch (also in the
     * automatic maintenance after it).
     */
    private static final Set<String> COMMAND_KEYS = Set.of(
            "core.sshcommand", "core.gitproxy", "core.fsmonitor", "core.askpass",
            "core.alternaterefscommand", "gc.recentobjectshook", "credential.helper", "protocol.allow");

    /** Sections in which any key counts (keys of subsections too, e.g. {@code filter.lfs.clean}). */
    private static final Set<String> COMMAND_SECTIONS = Set.of("filter", "include", "includeif");

    /** Keys of {@code [remote "name"]} that hold a command. */
    private static final Set<String> REMOTE_COMMAND_KEYS = Set.of("uploadpack", "receivepack", "vcs");

    /** Hooks Git runs during a fetch or in the automatic maintenance after it. */
    private static final List<String> FETCH_HOOKS =
            List.of("reference-transaction", "post-index-change", "pre-auto-gc");

    private CommandSettings() {
    }

    /**
     * The settings of {@code repository} that could run a program during a fetch or a merge tried in advance,
     * e.g. {@code core.sshCommand} or {@code hooks/reference-transaction}; empty if there are none.
     * <p>
     * A linked work tree (or any git directory with a {@code commondir} file) takes its configuration and
     * hooks from the common git directory, so both directories are looked at.
     */
    public static List<String> find(Repository repository) {
        Set<String> found = new LinkedHashSet<>();
        Path gitDir = repository.getDirectory().toPath();
        Path commonDir = repository.getCommonDirectory().toPath();
        Set<Path> files = new LinkedHashSet<>(); // in Git's order: a later hooksPath wins
        for (Path dir : List.of(commonDir, gitDir)) {
            files.add(dir.resolve("config"));
            files.add(dir.resolve("config.worktree"));
        }
        String hooksPath = null;
        for (Path path : files) {
            if (Files.isRegularFile(path)) {
                Config config = readWithoutIncludes(path);
                found.addAll(find(config));
                String value = config.getString("core", null, "hooksPath");
                if (value != null) {
                    hooksPath = value;
                }
            }
        }
        // Tools such as Husky set core.hooksPath for commit hooks; only hooks a fetch runs count.
        Path hooks = hooksPath == null ? commonDir.resolve("hooks") : hooksDir(repository, hooksPath);
        for (String hook : FETCH_HOOKS) {
            if (hooks == null || Files.exists(hooks.resolve(hook)) || Files.exists(hooks.resolve(hook + ".exe"))) {
                found.add(hooksPath == null ? "hooks/" + hook : "core.hooksPath/" + hook);
            }
        }
        return List.copyOf(found);
    }

    /** The folder {@code core.hooksPath} names; {@code null} if it cannot be told (then it counts). */
    private static Path hooksDir(Repository repository, String hooksPath) {
        if (hooksPath.isBlank() || hooksPath.startsWith("~")) {
            return null;
        }
        try {
            Path path = Path.of(hooksPath);
            if (path.isAbsolute()) {
                return path;
            }
            // Git resolves a relative hooksPath against the work tree (the git dir of a bare repository)
            Path base = repository.isBare() ? repository.getDirectory().toPath()
                    : repository.getWorkTree().toPath();
            return base.resolve(path);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The command settings of {@code config} alone (its base configuration is not looked at). */
    static List<String> find(Config config) {
        List<String> found = new ArrayList<>();
        for (String section : config.getSections()) {
            String lowerSection = section.toLowerCase(Locale.ROOT);
            if (COMMAND_SECTIONS.contains(lowerSection)) {
                // e.g. filter.lfs; the section alone when it has keys of its own (include.path)
                if (!config.getNames(section).isEmpty() || config.getSubsections(section).isEmpty()) {
                    found.add(section);
                }
                config.getSubsections(section).forEach(subsection -> found.add(section + "." + subsection));
                continue;
            }
            for (String name : config.getNames(section)) {
                String key = lowerSection + "." + name.toLowerCase(Locale.ROOT);
                if (COMMAND_KEYS.contains(key) && !(key.equals("core.sshcommand") && ownKeyCommand(config))) {
                    found.add(section + "." + name);
                }
            }
            for (String subsection : config.getSubsections(section)) {
                if (lowerSection.equals("hook") && runsOnFetch(config, section, subsection)) {
                    found.add(section + "." + subsection);
                }
                for (String name : config.getNames(section, subsection)) {
                    String lowerName = name.toLowerCase(Locale.ROOT);
                    if (lowerSection.equals("remote") && REMOTE_COMMAND_KEYS.contains(lowerName)
                            || lowerSection.equals("merge") && lowerName.equals("driver")
                            || lowerSection.equals("protocol") && lowerName.equals("allow")
                            || lowerSection.equals("credential") && lowerName.equals("helper")) {
                        found.add(section + "." + subsection + "." + name);
                    }
                }
            }
        }
        return found;
    }

    /**
     * Whether the hook {@code [hook "name"]} (Git 2.54 and newer) has a command for one of the
     * {@link #FETCH_HOOKS}; without an event (another file may name it) it counts too.
     */
    private static boolean runsOnFetch(Config config, String section, String name) {
        if (config.getStringList(section, name, "command").length == 0) {
            return false;
        }
        List<String> events = List.of(config.getStringList(section, name, "event"));
        return events.isEmpty() || events.stream().anyMatch(FETCH_HOOKS::contains);
    }

    /**
     * Whether every {@code core.sshCommand} of {@code config} is the one WinGit writes for a key chosen in the
     * repository settings ({@link SshCommand#isPlainKeyCommand}): plain {@code ssh} with that key, so it runs
     * nothing else.
     */
    private static boolean ownKeyCommand(Config config) {
        String[] commands = config.getStringList("core", null, "sshCommand");
        for (String command : commands) {
            if (!SshCommand.isPlainKeyCommand(command)) {
                return false;
            }
        }
        return commands.length > 0;
    }

    /**
     * Makes JGit ignore the {@code filter.<driver>} commands that {@code repository}'s own configuration
     * sets (also through {@code include}): reading the status or a diff would otherwise run them. Filters of
     * the user's global and system configuration (e.g. Git LFS) stay. Changes only the configuration in
     * memory; the repository's files stay as they are, so never save this configuration.
     */
    public static void ignoreOwnFilters(Repository repository) {
        ignoreOwnFilters(repository.getConfig());
    }

    /** {@code config}'s own filter settings are dropped; those of its base configuration stay. */
    static void ignoreOwnFilters(Config config) {
        for (String driver : config.getSubsections("filter")) {
            config.unsetSection("filter", driver);
        }
        config.unsetSection("filter", null);
    }

    /** {@code path} on its own: no user or system configuration below it, {@code include} not followed. */
    private static Config readWithoutIncludes(Path path) {
        FileBasedConfig config = new FileBasedConfig(null, path.toFile(), FS.DETECTED) {
            @Override
            protected byte[] readIncludedConfig(String relPath) {
                return null; // the include itself is reported; its target is not read
            }
        };
        try {
            config.load();
        } catch (IOException | ConfigInvalidException e) {
            // unreadable: Git would fail on it too, but to be safe treat it as suspicious
            Config marker = new Config();
            marker.setString("include", null, "path", "unreadable config");
            return marker;
        }
        return config;
    }
}
