package cz.wingit.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.Status;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.diff.RawText;
import org.eclipse.jgit.dircache.DirCache;
import org.eclipse.jgit.dircache.DirCacheEntry;
import org.eclipse.jgit.errors.ConfigInvalidException;
import org.eclipse.jgit.lib.Config;
import org.eclipse.jgit.lib.ConfigConstants;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.lib.RepositoryState;
import org.eclipse.jgit.lib.StoredConfig;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevSort;
import org.eclipse.jgit.revwalk.filter.RevFilter;
import org.eclipse.jgit.revwalk.RevObject;
import org.eclipse.jgit.revwalk.RevTag;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.eclipse.jgit.util.SystemReader;

import cz.wingit.core.cli.CommandLog;
import cz.wingit.core.cli.GitCli;
import cz.wingit.core.cli.GitResult;
import cz.wingit.core.cli.LoggedCommand;
import cz.wingit.core.cli.WslPath;
import cz.wingit.core.diff.DiffReader;
import cz.wingit.core.diff.FileDiff;
import cz.wingit.core.ignore.GitIgnoreFile;
import cz.wingit.core.log.CommitInfo;
import cz.wingit.core.log.CommitDetails;
import cz.wingit.core.log.CommitFile;
import cz.wingit.core.log.StashReader;
import cz.wingit.core.log.CommitReader;
import cz.wingit.core.log.HistoryReader;
import cz.wingit.core.log.HistoryVersion;
import cz.wingit.core.log.LogReader;
import cz.wingit.core.log.PathHistory;
import cz.wingit.core.merge.ConflictFile;
import cz.wingit.core.merge.ConflictText;
import cz.wingit.core.merge.MergeConflicts;
import cz.wingit.core.merge.MergePreview;
import cz.wingit.core.merge.MergePreviewReader;
import cz.wingit.core.merge.MergeResult;
import cz.wingit.core.merge.MergeState;
import cz.wingit.core.merge.CherryPickCandidates;
import cz.wingit.core.merge.CherryPickCheck;
import cz.wingit.core.merge.CherryPickResult;
import cz.wingit.core.merge.RevertCheck;
import cz.wingit.core.merge.RevertResult;
import cz.wingit.core.merge.StashedMerge;
import cz.wingit.core.merge.MergeStateReader;
import cz.wingit.core.reflog.BranchMove;
import cz.wingit.core.reflog.LostWorkEvent;
import cz.wingit.core.reflog.LostWorkReader;
import cz.wingit.core.reflog.ResetMode;
import cz.wingit.core.refs.BranchNames;
import cz.wingit.core.refs.RefsReader;
import cz.wingit.core.refs.RepositoryRefs;
import cz.wingit.core.refs.Stash;
import cz.wingit.core.refs.StashedSwitch;
import cz.wingit.core.refs.StashedPull;
import cz.wingit.core.refs.SwitchClash;
import cz.wingit.core.refs.TagNames;
import cz.wingit.core.remote.AskPass;
import cz.wingit.core.remote.AuthFailures;
import cz.wingit.core.remote.CommandSettings;
import cz.wingit.core.remote.RemoteFailures;
import cz.wingit.core.remote.Credentials;
import cz.wingit.core.remote.RemoteTarget;
import cz.wingit.core.remote.SshCommand;
import cz.wingit.core.repo.Repositories;
import cz.wingit.core.repo.TrustedRepositories;
import cz.wingit.core.status.ChangeType;
import cz.wingit.core.status.FileChange;
import cz.wingit.core.status.RepositoryStatus;
import cz.wingit.core.status.StagedRenames;
import cz.wingit.core.status.StatusMapper;
import cz.wingit.core.status.WorkingTreeRenames;
import cz.wingit.core.text.RepositoryEncoding;
import cz.wingit.core.watch.RepositoryWatch;
import cz.wingit.core.watch.RepositoryWatcher;
import cz.wingit.core.watch.RepositoryWatches;

/**
 * {@link GitService} that reads with JGit and writes through the {@code git} CLI.
 */
public final class DefaultGitService implements GitService {

    private static final int ABBREV_LENGTH = 7;
    /** Git from {@code PATH}. */
    private static final String DEFAULT_EXECUTABLE = "git";

    private final GitCli cli;
    /** Private key for SSH remotes of repositories without their own ({@code null}: ssh's defaults). */
    private volatile Path sshKey;

    private final TrustedRepositories trusted;

    public DefaultGitService(GitCli cli) {
        this(cli, TrustedRepositories.inMemory());
    }

    /** @param trusted repositories whose own settings may make Git run programs ({@link #trustRepository}) */
    public DefaultGitService(GitCli cli, TrustedRepositories trusted) {
        this.cli = cli;
        this.trusted = trusted;
    }

    @Override
    public void setSshKey(Optional<Path> key) {
        sshKey = key.orElse(null);
    }

    @Override
    public Optional<String> repositorySshCommand(Path workTree) {
        try {
            String out = cli.run(workTree, List.of("config", "--local", "--get", "core.sshCommand")).stdout();
            String command = out.strip();
            return command.isEmpty() ? Optional.empty() : Optional.of(command);
        } catch (GitCommandException e) {
            if (e.exitCode() == 1) {
                return Optional.empty(); // not set
            }
            throw e;
        }
    }

    @Override
    public void setRepositorySshKey(Path workTree, Optional<Path> key) {
        if (key.isPresent()) {
            cli.run(workTree, List.of("config", "--local", "core.sshCommand", SshCommand.forKey(key.get(), false)));
            return;
        }
        try {
            cli.run(workTree, List.of("config", "--local", "--unset-all", "core.sshCommand"));
        } catch (GitCommandException e) {
            if (e.exitCode() != 5) { // 5: was not set
                throw e;
            }
        }
    }

    @Override
    public void setRepositoryIdentity(Path workTree, String name, String email) {
        setConfig(cli, workTree, "--local", "user.name", name, Map.of());
        setConfig(cli, workTree, "--local", "user.email", email, Map.of());
    }

    @Override
    public List<String> ignore(Path workTree, List<String> patterns) {
        try {
            return GitIgnoreFile.append(workTree.resolve(Constants.DOT_GIT_IGNORE), patterns);
        } catch (IOException e) {
            throw new GitException("Cannot write .gitignore: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean pullRebases(Path workTree) {
        if (cli.wslLocation(workTree).isPresent()) {
            String branch = readRepository(workTree, DefaultGitService::currentBranchName);
            PullConfig config = wslPullConfig(workTree, branch);
            return config.rebases();
        }
        return readRepository(workTree, repository -> {
            StoredConfig config = repository.getConfig();
            String value = null;
            try {
                String branch = repository.getBranch();
                if (branch != null && !ObjectId.isId(branch)) {
                    value = config.getString(ConfigConstants.CONFIG_BRANCH_SECTION, branch, "rebase");
                }
            } catch (IOException e) {
                // no branch: only pull.rebase counts
            }
            return parseRebase(value != null ? value : config.getString("pull", null, "rebase"));
        });
    }

    /**
     * {@code branch.<name>.rebase} and {@code pull.rebase} as Git finds them (each {@code null} if not set).
     */
    record PullConfig(String branchRebase, String pullRebase) {

        /** Whether one of the values is set. */
        boolean configured() {
            return branchRebase != null || pullRebase != null;
        }

        /** Whether a pull rebases: the branch value wins over {@code pull.rebase}. */
        boolean rebases() {
            return parseRebase(branchRebase != null ? branchRebase : pullRebase);
        }
    }

    /** {@link PullConfig} read by the Git in WSL (all its configuration files) for {@code branch} (may be null). */
    private PullConfig wslPullConfig(Path workTree, String branch) {
        return new PullConfig(branch == null ? null : configValue(workTree, "branch." + branch + ".rebase"),
                configValue(workTree, "pull.rebase"));
    }

    /** {@code git config --get key} in {@code workTree}; {@code null} if the key is not set. */
    private String configValue(Path workTree, String key) {
        try {
            return cli.run(workTree, List.of("config", "--get", key)).stdout().strip();
        } catch (GitCommandException e) {
            if (e.exitCode() == 1) {
                return null;
            }
            throw e;
        }
    }

    /** The current branch, or {@code null} when HEAD is detached or unreadable. */
    private static String currentBranchName(Repository repository) {
        try {
            String branch = repository.getBranch();
            return branch == null || ObjectId.isId(branch) ? null : branch;
        } catch (IOException e) {
            return null;
        }
    }

    /** A {@code pull.rebase} value: anything but false/no/off/0 (e.g. {@code true}, {@code merges}) rebases. */
    static boolean parseRebase(String value) {
        if (value == null) {
            return false;
        }
        String v = value.strip().toLowerCase(Locale.ROOT);
        return !(v.isEmpty() || v.equals("false") || v.equals("no") || v.equals("off") || v.equals("0"));
    }

    @Override
    public Optional<Boolean> globalPullRebase() {
        return readPullRebase(cli, Path.of(System.getProperty("user.home")), "--global", Map.of());
    }

    @Override
    public Optional<Boolean> globalPullRebase(Path workTree) {
        return cli.wslLocation(workTree).isPresent() ? readPullRebase(cli, workTree, "--global", Map.of())
                : globalPullRebase();
    }

    @Override
    public void setGlobalPullRebase(boolean rebase) {
        writeGlobalPullRebase(cli, rebase, Map.of());
    }

    @Override
    public Optional<Boolean> repositoryPullRebase(Path workTree) {
        return readPullRebase(cli, workTree, "--local", Map.of());
    }

    @Override
    public void setRepositoryPullRebase(Path workTree, Optional<Boolean> rebase) {
        setConfig(cli, workTree, "--local", "pull.rebase", rebase.map(String::valueOf).orElse(null), Map.of());
    }

    @Override
    public Optional<String> repositoryEncoding(Path workTree) {
        try {
            String out = cli.run(workTree, List.of("config", "--local", "--get", RepositoryEncoding.KEY), null,
                    Map.of(), null).stdout().strip();
            return out.isEmpty() ? Optional.empty() : Optional.of(out);
        } catch (GitCommandException e) {
            if (e.exitCode() == 1) {
                return Optional.empty(); // not set
            }
            throw e;
        }
    }

    @Override
    public void setRepositoryEncoding(Path workTree, Optional<String> encoding) {
        setConfig(cli, workTree, "--local", RepositoryEncoding.KEY, encoding.orElse(null), Map.of());
    }

    /** {@code environment} lets tests point {@code GIT_CONFIG_GLOBAL} at their own file. */
    static Optional<Boolean> readPullRebase(GitCli cli, Path dir, String scope, Map<String, String> environment) {
        try {
            String out = cli.run(dir, List.of("config", scope, "--get", "pull.rebase"), null, environment, null)
                    .stdout();
            return Optional.of(parseRebase(out));
        } catch (GitCommandException e) {
            if (e.exitCode() == 1) {
                return Optional.empty(); // not set
            }
            throw e;
        }
    }

    /** {@code environment} lets tests point {@code GIT_CONFIG_GLOBAL} at their own file. */
    static void writeGlobalPullRebase(GitCli cli, boolean rebase, Map<String, String> environment) {
        setConfig(cli, Path.of(System.getProperty("user.home")), "--global", "pull.rebase", String.valueOf(rebase),
                environment);
    }

    @Override
    public void setGlobalIdentity(String name, String email) {
        writeGlobalIdentity(cli, name, email, Map.of());
    }

    /** {@code environment} lets tests point {@code GIT_CONFIG_GLOBAL} at their own file. */
    static void writeGlobalIdentity(GitCli cli, String name, String email, Map<String, String> environment) {
        Path home = Path.of(System.getProperty("user.home"));
        setConfig(cli, home, "--global", "user.name", name, environment);
        setConfig(cli, home, "--global", "user.email", email, environment);
    }

    /**
     * {@code git config <scope> key value}; a blank value removes the key (nothing to remove is fine).
     *
     * @param scope {@code --local} or {@code --global}
     */
    private static void setConfig(GitCli cli, Path dir, String scope, String key, String value,
                                  Map<String, String> environment) {
        if (value != null && !value.isBlank()) {
            cli.run(dir, List.of("config", scope, key, value.strip()), null, environment, null);
            return;
        }
        try {
            cli.run(dir, List.of("config", scope, "--unset-all", key), null, environment, null);
        } catch (GitCommandException e) {
            if (e.exitCode() != 5) { // 5: was not set
                throw e;
            }
        }
    }

    @Override
    public Optional<String> remoteUrl(Path workTree, String remote) {
        return readRepository(workTree, r -> Optional.ofNullable(r.getConfig()
                .getString(ConfigConstants.CONFIG_REMOTE_SECTION, remote, ConfigConstants.CONFIG_KEY_URL)));
    }

    @Override
    public void setRemoteUrl(Path workTree, String remote, String url) {
        String trimmed = url == null ? "" : url.strip();
        if (trimmed.isEmpty() || trimmed.startsWith("-")) {
            throw new IllegalArgumentException("Not a remote URL: " + url);
        }
        boolean exists = readRepository(workTree, r -> r.getConfig()
                .getSubsections(ConfigConstants.CONFIG_REMOTE_SECTION).contains(remote));
        cli.run(workTree, exists ? List.of("remote", "set-url", remote, trimmed)
                : List.of("remote", "add", remote, trimmed));
    }

    @Override
    public void removeRemote(Path workTree, String remote) {
        cli.run(workTree, removeRemoteArgs(remote));
    }

    @Override
    public String removeRemoteCommand(String remote) {
        return CommandLog.display(removeRemoteArgs(remote));
    }

    private static List<String> removeRemoteArgs(String remote) {
        if (remote == null || remote.isEmpty() || remote.startsWith("-")) {
            throw new IllegalArgumentException("Not a remote: " + remote);
        }
        return List.of("remote", "remove", remote);
    }

    /**
     * {@code GIT_SSH_COMMAND} with the key chosen in WinGit's settings and, for {@code batch}, without any
     * prompt; nothing when the user configured SSH themselves ({@code core.sshCommand}, {@code GIT_SSH...}),
     * which then wins as in plain Git.
     */
    Map<String, String> sshEnvironment(boolean configured, boolean batch) {
        return sshKeyEnvironment(sshKey, configured, batch);
    }

    /**
     * {@link #sshEnvironment(boolean, boolean)} for the Git that runs in {@code dir}: the Linux {@code ssh} of
     * a WSL work tree gets the key as a Linux path (see {@link #wslKey}).
     */
    Map<String, String> sshEnvironment(Path dir, boolean configured, boolean batch) {
        Optional<WslPath> wsl = cli.wslLocation(dir);
        Path key = sshKey;
        return sshKeyEnvironment(wsl.isEmpty() || key == null ? key : wslKey(key, wsl.get().distro()).orElse(null),
                configured, batch);
    }

    private static Map<String, String> sshKeyEnvironment(Path key, boolean configured, boolean batch) {
        if (configured || (key == null && !batch)) {
            return Map.of();
        }
        return Map.of("GIT_SSH_COMMAND", SshCommand.forKey(key, batch));
    }

    /**
     * The SSH key {@code key} as a Linux path for {@code ssh} in {@code distro}, if it is a file of that
     * distribution. A key on a Windows drive is not used: WSL shows such files with mode 0777 by default, and
     * OpenSSH ignores a private key that others can read. Then the {@code ssh} settings of the distribution
     * apply ({@code ~/.ssh}, the agent).
     */
    static Optional<Path> wslKey(Path key, String distro) {
        if (WslPath.parse(key.toString()).isEmpty()) {
            return Optional.empty();
        }
        return WslPath.toLinux(key.toString(), distro).map(Path::of);
    }

    /** Whether {@code config} (or the environment) sets the SSH command Git runs. */
    static boolean sshConfigured(Config config) {
        return (config != null && config.getString(ConfigConstants.CONFIG_CORE_SECTION, null, "sshCommand") != null)
                || System.getenv("GIT_SSH_COMMAND") != null || System.getenv("GIT_SSH") != null;
    }

    /** {@link #sshConfigured} for the global and system configuration, when there is no repository yet. */
    private static boolean sshConfiguredOutsideRepositories() {
        try {
            return sshConfigured(SystemReader.getInstance().getUserConfig());
        } catch (IOException | ConfigInvalidException e) {
            return sshConfigured(null);
        }
    }

    @Override
    public boolean isWorkTree(Path dir) {
        return Repositories.isWorkTree(dir);
    }

    @Override
    public Optional<Path> findWorkTreeRoot(Path dir) {
        return Repositories.findWorkTreeRoot(dir);
    }

    @Override
    public Optional<String> currentBranch(Path workTree) {
        try (Git git = openGit(workTree)) {
            String branch = git.getRepository().getBranch();
            if (branch == null) {
                return Optional.empty();
            }
            if (ObjectId.isId(branch)) {
                return Optional.of(branch.substring(0, ABBREV_LENGTH));
            }
            return Optional.of(branch);
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    @Override
    public RepositoryStatus status(Path workTree) {
        try (Git git = openGit(workTree)) {
            ignoreFileModeInWsl(workTree, git.getRepository());
            Status status = git.status().call();
            return StatusMapper.from(status, StagedRenames.find(git.getRepository(), status),
                    WorkingTreeRenames.find(git.getRepository(), status));
        } catch (IOException | GitAPIException e) {
            throw new GitException("Cannot read status of " + workTree + ": " + e.getMessage(), e);
        }
    }

    /**
     * For a work tree inside WSL, JGit on Windows cannot see the execute bit of Linux files, so with
     * {@code core.filemode=true} (the Linux default) every executable file would look changed. Only the copy in
     * memory changes: the repository's configuration stays as it is.
     */
    static void ignoreFileModeInWsl(Path workTree, Repository repository) {
        if (WslPath.isWsl(workTree.toString())) {
            repository.getConfig().setBoolean(ConfigConstants.CONFIG_CORE_SECTION, null,
                    ConfigConstants.CONFIG_KEY_FILEMODE, false);
        }
    }

    @Override
    public FileDiff fileDiff(Path workTree, FileChange change) {
        try (Git git = openGit(workTree)) {
            return DiffReader.read(git.getRepository(), change);
        } catch (IOException e) {
            throw new GitException("Cannot read " + change.path() + ": " + e.getMessage(), e);
        }
    }

    @Override
    public RepositoryRefs refs(Path workTree) {
        try (Git git = openGit(workTree)) {
            return RefsReader.read(git);
        } catch (IOException | GitAPIException e) {
            throw new GitException("Cannot read branches of " + workTree + ": " + e.getMessage(), e);
        }
    }

    @Override
    public List<CommitInfo> recentCommits(Path workTree, int limit) {
        try (Git git = openGit(workTree)) {
            return LogReader.recent(git.getRepository(), limit);
        } catch (IOException e) {
            throw new GitException("Cannot read history of " + workTree + ": " + e.getMessage(), e);
        }
    }

    @Override
    public String historyVersion(Path workTree) {
        try (Git git = openGit(workTree)) {
            return HistoryVersion.of(git.getRepository());
        } catch (IOException e) {
            throw new GitException("Cannot read branches of " + workTree + ": " + e.getMessage(), e);
        }
    }

    @Override
    public HistoryReader openHistory(Path workTree, String revision) {
        Git git;
        try {
            git = openGit(workTree);
        } catch (IOException e) {
            throw new GitException("Cannot read history of " + workTree + ": " + e.getMessage(), e);
        }
        try {
            return HistoryReader.open(git.getRepository(), revision); // closes the repository on failure
        } catch (IOException e) {
            throw new GitException("Cannot read history of " + revision + ": " + e.getMessage(), e);
        }
    }

    @Override
    public Map<String, String> commitsChanging(Path workTree, String revision, String path) {
        String normalized = PathHistory.normalize(path)
                .orElseThrow(() -> new IllegalArgumentException("Not a path in the repository: " + path));
        try (Git git = openGit(workTree)) {
            return PathHistory.commitsChanging(git.getRepository(), revision, normalized);
        } catch (IOException e) {
            throw new GitException("Cannot read history of " + normalized + ": " + e.getMessage(), e);
        }
    }

    @Override
    public CommitDetails commitDetails(Path workTree, String id) {
        try (Git git = openGit(workTree)) {
            return CommitReader.read(git.getRepository(), id);
        } catch (IOException e) {
            throw new GitException("Cannot read commit " + id + ": " + e.getMessage(), e);
        }
    }

    @Override
    public FileDiff commitFileDiff(Path workTree, String id, CommitFile file) {
        try (Git git = openGit(workTree)) {
            return DiffReader.readCommit(git.getRepository(), id, file);
        } catch (IOException e) {
            throw new GitException("Cannot read " + file.path() + ": " + e.getMessage(), e);
        }
    }

    @Override
    public List<String> recentMessages(Path workTree, int limit) {
        try (Git git = openGit(workTree)) {
            return LogReader.recentMessages(git.getRepository(), limit);
        } catch (IOException e) {
            throw new GitException("Cannot read history of " + workTree + ": " + e.getMessage(), e);
        }
    }

    @Override
    public int unpushedCount(Path workTree, int max) {
        try (Git git = openGit(workTree)) {
            return LogReader.unpushedCount(git.getRepository(), max);
        } catch (IOException e) {
            throw new GitException("Cannot read history of " + workTree + ": " + e.getMessage(), e);
        }
    }

    @Override
    public int unpulledCount(Path workTree, int max) {
        try (Git git = openGit(workTree)) {
            return LogReader.unpulledCount(git.getRepository(), max);
        } catch (IOException e) {
            throw new GitException("Cannot read history of " + workTree + ": " + e.getMessage(), e);
        }
    }

    @Override
    public String gitVersion(Optional<Path> executable) {
        GitCli candidate = new GitCli(executable.map(Path::toString).orElse(DEFAULT_EXECUTABLE));
        String out = candidate.run(Path.of(System.getProperty("user.home")), List.of("--version")).stdout().strip();
        if (!out.startsWith("git version ")) {
            throw new GitException("Not Git: '" + candidate.executable() + " --version' printed " + out);
        }
        return parseGitVersion(out);
    }

    @Override
    public void setGitExecutable(Optional<Path> executable) {
        cli.setExecutable(executable.map(Path::toString).orElse(DEFAULT_EXECUTABLE));
    }

    @Override
    public void setWslGit(boolean enabled) {
        cli.setWslGit(enabled);
    }

    @Override
    public String wslGitVersion() {
        cli.wslDistributions(); // WSL itself first: wsl.exe exists also without any distribution
        String out = cli.runInWsl(null, List.of("--version")).stdout().strip();
        if (!out.startsWith("git version ")) {
            throw new GitException("Not Git: 'git --version' in WSL printed " + out);
        }
        return parseGitVersion(out);
    }

    @Override
    public String gitVersion() {
        // any existing folder will do: --version does not look at a repository
        String out = cli.run(Path.of(System.getProperty("user.home")), List.of("--version")).stdout().strip();
        return parseGitVersion(out);
    }

    @Override
    public GitIdentity globalIdentity() {
        return readGlobalIdentity(cli, Map.of());
    }

    @Override
    public GitIdentity globalIdentity(Path workTree) {
        // In a WSL work tree "git config --global" runs in WSL and reads the ~/.gitconfig of the distribution.
        return cli.wslLocation(workTree).isPresent() ? readGlobalIdentity(cli, workTree, Map.of()) : globalIdentity();
    }

    /** {@code environment} lets tests point {@code GIT_CONFIG_GLOBAL} at their own file. */
    static GitIdentity readGlobalIdentity(GitCli cli, Map<String, String> environment) {
        return readGlobalIdentity(cli, Path.of(System.getProperty("user.home")), environment);
    }

    /** The global identity of the Git that runs in {@code dir}. */
    private static GitIdentity readGlobalIdentity(GitCli cli, Path dir, Map<String, String> environment) {
        try {
            String out = cli.run(dir,
                    List.of("config", "--global", "--includes", "-z", "--get-regexp", "^user\\.(name|email)$"),
                    null, environment, null).stdout();
            return parseIdentity(out);
        } catch (GitCommandException e) {
            if (e.exitCode() == 1) {
                return GitIdentity.NONE; // no such key, or no global configuration file at all
            }
            throw e;
        }
    }

    /** {@code key<LF>value<NUL>} entries of {@code git config -z}; a later value wins, as in Git. */
    static GitIdentity parseIdentity(String output) {
        String name = "";
        String email = "";
        for (String entry : output.split("\0")) {
            int newline = entry.indexOf('\n');
            String key = (newline < 0 ? entry : entry.substring(0, newline)).strip().toLowerCase(Locale.ROOT);
            String value = newline < 0 ? "" : entry.substring(newline + 1).strip();
            if (key.equals("user.name")) {
                name = value;
            } else if (key.equals("user.email")) {
                email = value;
            }
        }
        return new GitIdentity(name, email);
    }

    @Override
    public RepositoryIdentity repositoryIdentity(Path workTree) {
        return readRepositoryIdentity(cli, workTree, Map.of());
    }

    /** {@code environment} lets tests point {@code GIT_CONFIG_GLOBAL} at their own file. */
    static RepositoryIdentity readRepositoryIdentity(GitCli cli, Path workTree, Map<String, String> environment) {
        try {
            // No scope option: all levels as Git uses them for a commit here (system, global, includeIf, local).
            String out = cli.run(workTree,
                    List.of("config", "-z", "--show-scope", "--get-regexp", "^user\\.(name|email)$"),
                    null, environment, null).stdout();
            return parseScopedIdentity(out);
        } catch (GitCommandException e) {
            if (e.exitCode() == 1) {
                return new RepositoryIdentity(GitIdentity.NONE, false, false);
            }
            throw e;
        }
    }

    /**
     * {@code scope<NUL>key<LF>value<NUL>} entries of {@code git config -z --show-scope}; a later value wins.
     * Values from the {@code local} or {@code worktree} scope belong to the repository itself.
     */
    static RepositoryIdentity parseScopedIdentity(String output) {
        String name = "";
        String email = "";
        boolean ownName = false;
        boolean ownEmail = false;
        String[] tokens = output.split("\0");
        for (int i = 0; i + 1 < tokens.length; i += 2) {
            String scope = tokens[i].strip().toLowerCase(Locale.ROOT);
            boolean own = scope.equals("local") || scope.equals("worktree");
            String entry = tokens[i + 1];
            int newline = entry.indexOf('\n');
            String key = (newline < 0 ? entry : entry.substring(0, newline)).strip().toLowerCase(Locale.ROOT);
            String value = newline < 0 ? "" : entry.substring(newline + 1).strip();
            if (key.equals("user.name")) {
                name = value;
                ownName = own;
            } else if (key.equals("user.email")) {
                email = value;
                ownEmail = own;
            }
        }
        return new RepositoryIdentity(new GitIdentity(name, email), ownName, ownEmail);
    }

    /** {@code git version 2.47.1.windows.1} -> {@code 2.47.1.windows.1}; other text is returned as is. */
    static String parseGitVersion(String output) {
        String prefix = "git version ";
        String line = output.lines().findFirst().orElse("").strip();
        return line.startsWith(prefix) ? line.substring(prefix.length()).strip() : line;
    }

    @Override
    public RepositoryWatch watch(Path workTree, Runnable onChange) {
        try {
            return RepositoryWatches.start(workTree, RepositoryWatcher.DEFAULT_DEBOUNCE, onChange);
        } catch (IOException e) {
            throw new GitException("Cannot watch " + workTree + ": " + e.getMessage(), e);
        }
    }

    private static List<String> mergeArgs(String ref, boolean noFastForward) {
        return List.of("merge", "--no-edit", noFastForward ? "--no-ff" : "--ff", ref);
    }

    @Override
    public String mergeCommand(String ref, boolean noFastForward) {
        return CommandLog.display(mergeArgs(ref, noFastForward));
    }

    @Override
    public MergeResult merge(Path workTree, String ref, boolean noFastForward) {
        if (ref.isEmpty() || ref.startsWith("-")) {
            throw new IllegalArgumentException("Not a branch: " + ref);
        }
        ObjectId before = readRepository(workTree, DefaultGitService::headId);
        List<String> busy;
        try {
            busy = LocalFailures.busyFiles(cli.run(workTree, mergeArgs(ref, noFastForward)).stderr());
        } catch (GitCommandException e) {
            if (!mergeInProgress(workTree)) {
                throw e;
            }
            List<String> conflicts = status(workTree).changes().stream()
                    .filter(c -> c.staged() == ChangeType.CONFLICTED || c.unstaged() == ChangeType.CONFLICTED)
                    .map(FileChange::path).toList();
            return new MergeResult(MergeResult.Outcome.CONFLICTS, conflicts, LocalFailures.busyFiles(e.stderr()));
        }
        return mergeOutcome(workTree, before).withBusyFiles(busy);
    }

    private MergeResult mergeOutcome(Path workTree, ObjectId before) {
        return readRepository(workTree, repository -> {
            ObjectId after = headId(repository);
            if (after == null || after.equals(before)) {
                return MergeResult.of(MergeResult.Outcome.UP_TO_DATE);
            }
            try (RevWalk walk = new RevWalk(repository)) {
                return MergeResult.of(walk.parseCommit(after).getParentCount() > 1
                        ? MergeResult.Outcome.MERGED : MergeResult.Outcome.FAST_FORWARD);
            } catch (IOException e) {
                throw new GitException("Cannot read the merge result: " + e.getMessage(), e);
            }
        });
    }

    @Override
    public StashedMerge mergeWithStash(Path workTree, String ref, boolean noFastForward, boolean includeUntracked) {
        if (ref.isEmpty() || ref.startsWith("-")) {
            throw new IllegalArgumentException("Not a branch: " + ref);
        }
        ObjectId before = readRepository(workTree, DefaultGitService::stashId);
        List<String> stashArgs = new ArrayList<>(List.of("stash", "push"));
        if (includeUntracked) {
            stashArgs.add("--include-untracked");
        }
        stashArgs.add("--message=" + StashedMerge.STASH_MESSAGE);
        cli.run(workTree, stashArgs);
        ObjectId created = readRepository(workTree, DefaultGitService::stashId);
        boolean stashed = created != null && !created.equals(before);
        MergeResult merged;
        try {
            merged = merge(workTree, ref, noFastForward);
        } catch (RuntimeException e) {
            if (stashed) {
                popAfterFailedPull(workTree, created); // nothing changed: the changes go back where they were
            }
            throw e;
        }
        if (merged.outcome() == MergeResult.Outcome.CONFLICTS) {
            return new StashedMerge(stashed ? StashedMerge.Outcome.MERGE_CONFLICTS : StashedMerge.Outcome.RESTORED,
                    merged, merged.conflicts());
        }
        if (!stashed) {
            return new StashedMerge(StashedMerge.Outcome.RESTORED, merged, List.of());
        }
        if (!created.equals(readRepository(workTree, DefaultGitService::stashId))) {
            return new StashedMerge(StashedMerge.Outcome.STASH_KEPT, merged, List.of()); // stashed meanwhile
        }
        try {
            cli.run(workTree, List.of("stash", "pop", "stash@{0}"));
            return new StashedMerge(StashedMerge.Outcome.RESTORED, merged, List.of());
        } catch (GitCommandException e) {
            List<String> conflicts = conflicts(workTree);
            return new StashedMerge(conflicts.isEmpty() ? StashedMerge.Outcome.STASH_KEPT
                    : StashedMerge.Outcome.RESTORE_CONFLICTS, merged, conflicts);
        }
    }

    @Override
    public List<String> restoreFiles(Path workTree, List<String> paths) {
        if (paths.isEmpty()) {
            return List.of();
        }
        try {
            return LocalFailures.busyFiles(cli.run(workTree, List.of("--literal-pathspecs", "checkout",
                    "--pathspec-from-file=-", "--pathspec-file-nul"), null, Map.of(), nulSeparated(paths)).stderr());
        } catch (GitCommandException e) {
            List<String> busy = LocalFailures.busyFiles(e.stderr());
            if (busy.isEmpty()) {
                throw e;
            }
            return busy;
        }
    }

    @Override
    public MergePreview mergePreview(Path workTree, String ref, int limit) {
        int localChanges = (int) status(workTree).changes().stream()
                .filter(c -> c.staged() != null || (c.unstaged() != null && c.unstaged() != ChangeType.UNTRACKED))
                .count();
        try (Git git = openGit(workTree)) {
            return MergePreviewReader.read(git.getRepository(), ref, limit, localChanges);
        } catch (IOException e) {
            throw new GitException("Cannot read history of " + workTree + ": " + e.getMessage(), e);
        }
    }

    @Override
    public MergeConflicts mergeConflicts(Path workTree, String ref) {
        if (ref.isEmpty() || ref.startsWith("-")) {
            throw new IllegalArgumentException("Not a branch: " + ref);
        }
        boolean hasHead = readRepository(workTree, DefaultGitService::headId) != null;
        if (!hasHead) {
            return new MergeConflicts(MergeConflicts.Certainty.EXACT, List.of()); // nothing to conflict with
        }
        if (!untrustedCommandSettings(workTree).isEmpty()) {
            return likelyConflicts(workTree, ref); // merge-tree would run the repository's own merge drivers
        }
        GitResult result;
        try {
            result = cli.runAllowing(workTree,
                    List.of("merge-tree", "--write-tree", "--name-only", "--no-messages", "-z", "HEAD", ref), 1);
        } catch (GitCommandException e) {
            // Git before 2.38 knows no --write-tree (usage error 129); also unrelated histories end here
            return likelyConflicts(workTree, ref);
        }
        return new MergeConflicts(MergeConflicts.Certainty.EXACT,
                result.exitCode() == 0 ? List.of() : parseMergeTreeConflicts(result.stdout()));
    }

    /** The files changed on both sides, read by JGit: runs no process. */
    private MergeConflicts likelyConflicts(Path workTree, String ref) {
        try (Git git = openGit(workTree)) {
            return new MergeConflicts(MergeConflicts.Certainty.LIKELY,
                    MergePreviewReader.changedOnBothSides(git.getRepository(), ref));
        } catch (IOException e) {
            throw new GitException("Cannot read history of " + workTree + ": " + e.getMessage(), e);
        }
    }

    /**
     * {@code <tree id>NUL<path>NUL<path>NUL...} of {@code git merge-tree --write-tree --name-only -z}:
     * the conflicting paths, each once, in Git's order.
     */
    static List<String> parseMergeTreeConflicts(String output) {
        String[] tokens = output.split("\0");
        Set<String> paths = new LinkedHashSet<>();
        for (int i = 1; i < tokens.length; i++) {
            if (!tokens[i].isEmpty()) {
                paths.add(tokens[i]);
            }
        }
        return List.copyOf(paths);
    }

    @Override
    public boolean mergeInProgress(Path workTree) {
        return readRepository(workTree, repository -> {
            RepositoryState state = repository.getRepositoryState();
            return state == RepositoryState.MERGING || state == RepositoryState.MERGING_RESOLVED;
        });
    }

    @Override
    public Optional<String> mergeMessage(Path workTree) {
        return readRepository(workTree, repository -> {
            try {
                String message = repository.readMergeCommitMsg();
                return message == null || message.isBlank() ? Optional.<String>empty()
                        : Optional.of(stripComments(message));
            } catch (IOException e) {
                return Optional.<String>empty();
            }
        });
    }

    /** Removes Git's "#" comment lines (e.g. the list of conflicts) from a prepared message. */
    static String stripComments(String message) {
        return message.lines().filter(line -> !line.startsWith("#"))
                .collect(Collectors.joining("\n")).strip();
    }

    @Override
    public void abortMerge(Path workTree) {
        cli.run(workTree, List.of("merge", "--abort"));
    }

    @Override
    public Optional<MergeState> mergeState(Path workTree) {
        return readRepository(workTree, repository -> {
            try {
                return MergeStateReader.read(repository);
            } catch (IOException e) {
                throw new GitException("Cannot read the state of " + workTree + ": " + e.getMessage(), e);
            }
        });
    }

    @Override
    public ConflictFile conflictFile(Path workTree, String path) {
        boolean[] sides = readRepository(workTree, repository -> conflictSides(repository, path));
        Path file = workTree.resolve(path);
        if (!Files.isRegularFile(file)) {
            return new ConflictFile(path, sides[0], sides[1], false, false, false, List.of());
        }
        try {
            if (Files.size(file) > DiffReader.MAX_BYTES) {
                return new ConflictFile(path, sides[0], sides[1], true, false, true, List.of());
            }
            byte[] bytes = Files.readAllBytes(file);
            if (RawText.isBinary(bytes)) {
                return new ConflictFile(path, sides[0], sides[1], true, true, false, List.of());
            }
            return new ConflictFile(path, sides[0], sides[1], true, false, false,
                    ConflictText.forDisplay(ConflictText.parse(ConflictText.fromBytes(bytes))));
        } catch (IOException e) {
            throw new GitException("Cannot read " + path + ": " + e.getMessage(), e);
        }
    }

    /** {target side has the file, source side has the file}, from the index stages 2 and 3. */
    private static boolean[] conflictSides(Repository repository, String path) {
        boolean[] sides = new boolean[2];
        try {
            DirCache index = repository.readDirCache();
            int first = index.findEntry(path);
            for (int i = Math.max(first, 0); first >= 0 && i < index.getEntryCount()
                    && index.getEntry(i).getPathString().equals(path); i++) {
                int stage = index.getEntry(i).getStage();
                if (stage == DirCacheEntry.STAGE_2) {
                    sides[0] = true;
                } else if (stage == DirCacheEntry.STAGE_3) {
                    sides[1] = true;
                }
            }
        } catch (IOException e) {
            throw new GitException("Cannot read the index: " + e.getMessage(), e);
        }
        return sides;
    }

    @Override
    public void resolveConflict(Path workTree, String path, int index, int expectedCount,
                                ConflictText.Choice choice) {
        Path file = workTree.resolve(path);
        try {
            String text = ConflictText.fromBytes(Files.readAllBytes(file));
            if (ConflictText.conflictCount(ConflictText.parse(text)) != expectedCount) {
                throw GitChangedMeanwhileException.file(path);
            }
            String resolved = ConflictText.resolve(text, index, choice);
            Files.write(file, ConflictText.toBytes(resolved));
            if (ConflictText.conflictCount(ConflictText.parse(resolved)) == 0) {
                markResolved(workTree, List.of(path));
            }
        } catch (IOException e) {
            throw new GitException("Cannot change " + path + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void takeConflictSide(Path workTree, String path, boolean target) {
        boolean[] sides = readRepository(workTree, repository -> conflictSides(repository, path));
        if (!(target ? sides[0] : sides[1])) {
            cli.run(workTree, List.of("--literal-pathspecs", "rm", "-q", "-f", "--", path));
            return;
        }
        cli.run(workTree, List.of("--literal-pathspecs", "checkout", target ? "--ours" : "--theirs", "--", path));
        markResolved(workTree, List.of(path));
    }

    @Override
    public void markResolved(Path workTree, List<String> paths) {
        if (paths.isEmpty()) {
            return;
        }
        cli.run(workTree, List.of("--literal-pathspecs", "add", "--all",
                "--pathspec-from-file=-", "--pathspec-file-nul"), null, Map.of(), nulSeparated(paths));
    }

    @Override
    public void continueOperation(Path workTree, MergeState.Kind kind) {
        if (kind == MergeState.Kind.MERGE) {
            throw new IllegalArgumentException("A merge is finished with a commit");
        }
        try {
            // GIT_EDITOR=true: keep the prepared message instead of opening an editor nobody sees
            cli.run(workTree, List.of(operationCommand(kind), "--continue"), null, Map.of("GIT_EDITOR", "true"),
                    null);
        } catch (GitCommandException e) {
            List<String> conflicts = conflicts(workTree);
            if (!conflicts.isEmpty()) {
                throw new GitMergeConflictException(conflicts, kind == MergeState.Kind.REBASE, e);
            }
            throw e;
        }
    }

    @Override
    public void abortOperation(Path workTree, MergeState.Kind kind) {
        cli.run(workTree, List.of(operationCommand(kind), "--abort"));
    }

    private static String operationCommand(MergeState.Kind kind) {
        switch (kind) {
            case REBASE:
                return "rebase";
            case CHERRY_PICK:
                return "cherry-pick";
            case REVERT:
                return "revert";
            default:
                return "merge";
        }
    }

    private static ObjectId headId(Repository repository) {
        try {
            return repository.resolve(Constants.HEAD);
        } catch (IOException e) {
            throw new GitException("Cannot read HEAD: " + e.getMessage(), e);
        }
    }

    @Override
    public CommandLog commandLog() {
        return cli.log();
    }

    @Override
    public List<LostWorkEvent> lostWork(Path workTree, int limit) {
        return readRepository(workTree, r -> {
            try {
                return LostWorkReader.read(r, limit);
            } catch (IOException e) {
                throw new GitException("Cannot read the reflog of " + workTree + ": " + e.getMessage(), e);
            }
        });
    }

    @Override
    public BranchMove branchMove(Path workTree, String commit) {
        requireCommitId(commit);
        return readRepository(workTree, r -> {
            try {
                String branch = localBranch(r);
                if (branch == null) {
                    return new BranchMove(null, BranchMove.State.DETACHED, 0, 0, false);
                }
                if (r.getRepositoryState() != RepositoryState.SAFE) {
                    return new BranchMove(branch, BranchMove.State.OPERATION_IN_PROGRESS, 0, 0, false);
                }
                ObjectId head = r.resolve(Constants.HEAD);
                ObjectId target = r.resolve(commit + "^{commit}");
                if (target == null) {
                    throw new GitException("No such commit: " + commit);
                }
                if (target.equals(head)) {
                    return new BranchMove(branch, BranchMove.State.ALREADY_THERE, 0, 0, false);
                }
                int leaving = head == null ? 0 : onlyIn(r, head, target);
                int coming = onlyIn(r, target, head);
                boolean pushed = head != null && LogReader.isOnRemoteBranch(r, head);
                return new BranchMove(branch, BranchMove.State.POSSIBLE, leaving, coming, pushed);
            } catch (IOException e) {
                throw new GitException("Cannot read history of " + workTree + ": " + e.getMessage(), e);
            }
        });
    }

    /** Commits reachable from {@code from} but not from {@code other} ({@code null}: none), counted up to a limit. */
    private static int onlyIn(Repository repository, ObjectId from, ObjectId other) throws IOException {
        try (RevWalk walk = new RevWalk(repository)) {
            walk.setRetainBody(false);
            walk.markStart(walk.parseCommit(from));
            if (other != null) {
                walk.markUninteresting(walk.parseCommit(other));
            }
            int count = 0;
            for (RevCommit ignored : walk) {
                if (++count >= LostWorkReader.MAX_COUNTED) {
                    break;
                }
            }
            return count;
        }
    }

    @Override
    public List<String> moveBranchTo(Path workTree, String commit) {
        requireCommitId(commit);
        return LocalFailures.busyFiles(cli.run(workTree, List.of("reset", "--keep", commit)).stderr());
    }

    @Override
    public List<String> reset(Path workTree, String commit, ResetMode mode) {
        requireCommitId(commit);
        return LocalFailures.busyFiles(cli.run(workTree, List.of("reset", "-q", mode.option(), commit)).stderr());
    }

    @Override
    public RevertCheck revertCheck(Path workTree, String commit) {
        requireCommitId(commit);
        return readRepository(workTree, r -> {
            try (RevWalk walk = new RevWalk(r)) {
                RevCommit target = walk.parseCommit(r.resolve(commit + "^{commit}"));
                boolean merge = target.getParentCount() > 1;
                if (r.getRepositoryState() != RepositoryState.SAFE) {
                    return new RevertCheck(RevertCheck.State.OPERATION_IN_PROGRESS, merge);
                }
                ObjectId head = r.resolve(Constants.HEAD);
                if (head == null || !walk.isMergedInto(target, walk.parseCommit(head))) {
                    return new RevertCheck(RevertCheck.State.NOT_IN_BRANCH, merge);
                }
                return new RevertCheck(RevertCheck.State.POSSIBLE, merge);
            } catch (IOException e) {
                throw new GitException("Cannot read commit " + commit + ": " + e.getMessage(), e);
            }
        });
    }

    @Override
    public RevertResult revert(Path workTree, String commit, boolean merge, boolean commitNow) {
        requireCommitId(commit);
        List<String> args = new ArrayList<>(List.of("revert", "--no-edit"));
        if (merge) {
            args.add("-m");
            args.add("1");
        }
        if (!commitNow) {
            args.add("--no-commit");
        }
        args.add(commit);
        try {
            return new RevertResult(List.of(), LocalFailures.busyFiles(cli.run(workTree, args).stderr()));
        } catch (GitCommandException e) {
            List<String> conflicts = conflicts(workTree);
            if (conflicts.isEmpty()) {
                throw e;
            }
            return new RevertResult(conflicts, LocalFailures.busyFiles(e.stderr()));
        }
    }

    @Override
    public CherryPickCheck cherryPickCheck(Path workTree, String commit) {
        requireCommitId(commit);
        String branch = currentBranch(workTree).orElse(null);
        CherryPickCheck.State state = readRepository(workTree, r -> {
            try (RevWalk walk = new RevWalk(r)) {
                if (r.getRepositoryState() != RepositoryState.SAFE) {
                    return CherryPickCheck.State.OPERATION_IN_PROGRESS;
                }
                RevCommit target = walk.parseCommit(r.resolve(commit + "^{commit}"));
                boolean merge = target.getParentCount() > 1;
                ObjectId head = r.resolve(Constants.HEAD);
                if (head != null && walk.isMergedInto(target, walk.parseCommit(head))) {
                    return CherryPickCheck.State.ALREADY_IN_BRANCH;
                }
                return merge ? CherryPickCheck.State.MERGE_COMMIT : CherryPickCheck.State.POSSIBLE;
            } catch (IOException e) {
                throw new GitException("Cannot read commit " + commit + ": " + e.getMessage(), e);
            }
        });
        if (state == CherryPickCheck.State.POSSIBLE && hasStagedChanges(workTree)) {
            state = CherryPickCheck.State.STAGED_CHANGES;
        }
        return new CherryPickCheck(state, branch);
    }

    @Override
    public CherryPickResult cherryPick(Path workTree, String commit, boolean commitNow) {
        // Checked again: what is staged or in progress now would be lost by the aborts below.
        CherryPickCheck check = cherryPickCheck(workTree, commit);
        if (check.state() != CherryPickCheck.State.POSSIBLE) {
            throw new GitException("Cannot cherry-pick " + commit + ": " + check.state());
        }
        List<String> args = cherryPickArgs(commit, commitNow);
        List<String> busyFiles;
        try {
            busyFiles = LocalFailures.busyFiles(cli.run(workTree, args).stderr());
        } catch (GitCommandException e) {
            List<String> conflicts = conflicts(workTree);
            if (!conflicts.isEmpty()) {
                if (!commitNow) {
                    markCherryPick(workTree, commit);
                }
                return new CherryPickResult(false, conflicts, LocalFailures.busyFiles(e.stderr()));
            }
            if (mergeState(workTree).filter(s -> s.kind() == MergeState.Kind.CHERRY_PICK).isEmpty()) {
                throw e; // refused before anything changed
            }
            // Applied but not committed: nothing to commit, or the commit failed (no Git user, a hook, ...)
            boolean nothing = !hasStagedChanges(workTree);
            abortOperation(workTree, MergeState.Kind.CHERRY_PICK);
            if (nothing) {
                return new CherryPickResult(true, List.of(), List.of());
            }
            throw e;
        }
        if (!commitNow) {
            markCherryPick(workTree, commit);
            if (!hasStagedChanges(workTree)) {
                abortOperation(workTree, MergeState.Kind.CHERRY_PICK); // also removes the prepared message
                return new CherryPickResult(true, List.of(), busyFiles);
            }
        }
        return new CherryPickResult(false, List.of(), busyFiles);
    }

    private static List<String> cherryPickArgs(String commit, boolean commitNow) {
        return commitNow ? List.of("cherry-pick", commit) : List.of("cherry-pick", "--no-commit", commit);
    }

    @Override
    public String cherryPickCommand(String commit, boolean commitNow) {
        return "git " + String.join(" ", cherryPickArgs(commit, commitNow));
    }

    @Override
    public CherryPickCandidates cherryPickCandidates(Path workTree, String ref, int limit) {
        if (ref == null || ref.isEmpty() || ref.startsWith("-")) {
            throw new IllegalArgumentException("Not a branch: " + ref);
        }
        List<CommitInfo> commits = new ArrayList<>();
        boolean[] more = {false};
        boolean hasHead = readRepository(workTree, r -> {
            try (RevWalk walk = new RevWalk(r)) {
                ObjectId source = r.resolve(ref + "^{commit}");
                if (source == null) {
                    throw new GitException("Not a branch or commit: " + ref);
                }
                ObjectId head = r.resolve(Constants.HEAD + "^{commit}");
                walk.sort(RevSort.COMMIT_TIME_DESC);
                walk.setRevFilter(RevFilter.NO_MERGES);
                walk.markStart(walk.parseCommit(source));
                if (head != null) {
                    walk.markUninteresting(walk.parseCommit(head));
                }
                for (RevCommit commit : walk) {
                    if (commits.size() == limit) {
                        more[0] = true;
                        break;
                    }
                    List<String> parents = new ArrayList<>(commit.getParentCount());
                    for (RevCommit parent : commit.getParents()) {
                        parents.add(parent.getName());
                    }
                    commits.add(new CommitInfo(commit.getName(), parents, commit.getShortMessage(),
                            commit.getAuthorIdent().getName(), commit.getAuthorIdent().getWhenAsInstant(),
                            List.of(), false));
                }
                return head != null;
            } catch (IOException e) {
                throw new GitException("Cannot read history of " + ref + ": " + e.getMessage(), e);
            }
        });
        Set<String> copied = new HashSet<>();
        if (hasHead && !commits.isEmpty()) {
            // "- <id>": a commit with the same changes is in HEAD already; such commits may also be left out
            Set<String> notCopied = new HashSet<>();
            for (String line : cli.run(workTree, List.of("cherry", "HEAD", ref)).stdout().split("\\R")) {
                if (line.startsWith("+ ")) {
                    notCopied.add(line.substring(2).strip());
                }
            }
            commits.stream().map(CommitInfo::id).filter(id -> !notCopied.contains(id)).forEach(copied::add);
        }
        return new CherryPickCandidates(commits, copied, more[0]);
    }

    /**
     * Git does not remember a {@code cherry-pick --no-commit} (unlike a revert). With this ref it is in progress
     * like one stopped by conflicts: it can be aborted, and continuing it keeps the author and the message.
     */
    private void markCherryPick(Path workTree, String commit) {
        cli.run(workTree, List.of("update-ref", "--no-deref", "CHERRY_PICK_HEAD", commit));
    }

    private boolean hasStagedChanges(Path workTree) {
        return status(workTree).changes().stream().anyMatch(c -> c.staged() != null);
    }

    private static void requireCommitId(String commit) {
        if (commit == null || !commit.matches("[0-9a-fA-F]{4,64}")) {
            throw new IllegalArgumentException("Not a commit id: " + commit);
        }
    }

    @Override
    public void createBranch(Path workTree, String name, String startCommit, boolean checkout) {
        if (!BranchNames.isValid(name)) {
            throw new IllegalArgumentException("Not a valid branch name: " + name);
        }
        if (startCommit != null && !startCommit.matches("[0-9a-fA-F]{4,64}")) {
            throw new IllegalArgumentException("Not a commit id: " + startCommit);
        }
        List<String> args = new ArrayList<>(checkout ? List.of("switch", "--create", name) : List.of("branch", name));
        if (startCommit != null) {
            args.add(startCommit);
        }
        cli.run(workTree, args);
    }

    @Override
    public void renameBranch(Path workTree, String name, String newName) {
        if (!BranchNames.isValid(newName)) {
            throw new IllegalArgumentException("Not a valid branch name: " + newName);
        }
        // -M only for a case change ("feature" -> "Feature"), which Windows sees as the same ref file.
        String option = name.equalsIgnoreCase(newName) && !name.equals(newName) ? "-M" : "-m";
        cli.run(workTree, List.of("branch", option, "--", name, newName));
    }

    @Override
    public void deleteBranch(Path workTree, String name, boolean force) {
        try {
            cli.run(workTree, List.of("branch", force ? "-D" : "-d", "--", name));
        } catch (GitCommandException e) {
            if (!force && e.stderr().contains("not fully merged")) {
                throw new GitBranchNotMergedException(name, e);
            }
            throw e;
        }
    }

    @Override
    public void createTag(Path workTree, String name, String commit, String message) {
        if (!TagNames.isValid(name)) {
            throw new IllegalArgumentException("Not a valid tag name: " + name);
        }
        if (commit != null && !commit.matches("[0-9a-fA-F]{4,64}")) {
            throw new IllegalArgumentException("Not a commit id: " + commit);
        }
        List<String> args = new ArrayList<>(List.of("tag", "--annotate", "--cleanup=whitespace", "--file=-", name));
        if (commit != null) {
            args.add(commit);
        }
        String text = message == null || message.isBlank() ? name : message.strip();
        cli.run(workTree, args, null, Map.of(), text + "\n");
    }

    @Override
    public void deleteTag(Path workTree, String name) {
        cli.run(workTree, List.of("tag", "--delete", name));
    }

    @Override
    public void renameTag(Path workTree, String name, String newName) {
        if (!TagNames.isValid(newName)) {
            throw new IllegalArgumentException("Not a valid tag name: " + newName);
        }
        TagCopy copy = readRepository(workTree, repository -> TagCopy.read(repository, name));
        if (name.equalsIgnoreCase(newName)) {
            // Windows keeps "v1" and "V1" in one ref file: delete first, restore the old tag if needed.
            cli.run(workTree, List.of("tag", "--delete", name));
            try {
                createCopy(workTree, copy, newName);
            } catch (RuntimeException e) {
                createCopy(workTree, copy, name);
                throw e;
            }
            return;
        }
        createCopy(workTree, copy, newName);
        cli.run(workTree, List.of("tag", "--delete", name));
    }

    /** What makes up a tag, so it can be recreated under another name. */
    private record TagCopy(String target, String message, PersonIdent tagger) {

        static TagCopy read(Repository repository, String name) {
            try (RevWalk walk = new RevWalk(repository)) {
                Ref ref = repository.exactRef(Constants.R_TAGS + name);
                if (ref == null) {
                    throw new GitException("Tag '" + name + "' does not exist.");
                }
                RevObject object = walk.parseAny(ref.getObjectId());
                if (object instanceof RevTag tag) {
                    return new TagCopy(tag.getObject().name(), tag.getFullMessage(), tag.getTaggerIdent());
                }
                return new TagCopy(object.name(), null, null); // lightweight
            } catch (IOException e) {
                throw new GitException("Cannot read tag '" + name + "': " + e.getMessage(), e);
            }
        }
    }

    private void createCopy(Path workTree, TagCopy copy, String name) {
        if (copy.message() == null) {
            cli.run(workTree, List.of("tag", name, copy.target()));
            return;
        }
        Map<String, String> environment = Map.of();
        if (copy.tagger() != null) {
            // Git takes the tagger from the committer identity.
            PersonIdent tagger = copy.tagger();
            environment = Map.of("GIT_COMMITTER_NAME", tagger.getName(),
                    "GIT_COMMITTER_EMAIL", tagger.getEmailAddress(),
                    "GIT_COMMITTER_DATE", gitDate(tagger.getWhenAsInstant(), tagger.getZoneId()));
        }
        cli.run(workTree, List.of("tag", "--annotate", "--cleanup=verbatim", "--file=-", name, copy.target()),
                null, environment, copy.message());
    }

    @Override
    public void renameRemoteTag(Path workTree, String remote, String name, String newName,
                                Credentials credentials, Consumer<String> progress) {
        String url = readRepository(workTree, repository -> RemoteTarget.pushUrl(repository, remote));
        String oldRef = Constants.R_TAGS + name;
        String newRef = Constants.R_TAGS + newName;
        boolean onServer = !runRemote(workTree, List.of("ls-remote", "--tags", remote, oldRef), url, credentials,
                progress).stdout().isBlank();
        List<String> args = new ArrayList<>(List.of("push", "--progress", "--atomic",
                // fails (nothing changes) if the new name is already taken on the server
                "--force-with-lease=" + newRef + ":", remote, newRef + ":" + newRef));
        if (onServer) {
            args.add(":" + oldRef);
        }
        runRemote(workTree, args, url, credentials, progress);
    }

    @Override
    public Optional<String> defaultRemote(Path workTree) {
        return readRepository(workTree, RemoteTarget::defaultRemote);
    }

    @Override
    public boolean hasRemote(Path workTree) {
        return readRepository(workTree,
                r -> !r.getConfig().getSubsections(ConfigConstants.CONFIG_REMOTE_SECTION).isEmpty());
    }

    @Override
    public boolean pushTag(Path workTree, String remote, String name, Credentials credentials,
                           Consumer<String> progress) {
        String url = readRepository(workTree, repository -> RemoteTarget.pushUrl(repository, remote));
        String ref = Constants.R_TAGS + name;
        return !pushedNothing(runRemote(workTree, List.of("push", "--progress", remote, ref + ":" + ref), url,
                credentials, progress).stderr());
    }

    @Override
    public void deleteRemoteTag(Path workTree, String remote, String name, Credentials credentials,
                                Consumer<String> progress) {
        String url = readRepository(workTree, repository -> RemoteTarget.pushUrl(repository, remote));
        runRemote(workTree, List.of("push", "--progress", remote, "--delete", Constants.R_TAGS + name),
                url, credentials, progress);
    }

    @Override
    public boolean stash(Path workTree, String message, boolean includeUntracked) {
        ObjectId before = readRepository(workTree, DefaultGitService::stashId);
        List<String> args = new ArrayList<>(List.of("stash", "push"));
        if (includeUntracked) {
            args.add("--include-untracked");
        }
        addStashMessage(args, message);
        cli.run(workTree, args);
        ObjectId after = readRepository(workTree, DefaultGitService::stashId);
        return after != null && !after.equals(before);
    }

    private static void addStashMessage(List<String> args, String message) {
        String text = message == null ? "" : message.strip().replaceAll("\\s*\\R\\s*", " ");
        if (!text.isEmpty()) {
            args.add("--message=" + text);
        }
    }

    @Override
    public List<CommitFile> stashContents(Path workTree, Stash stash) {
        try (Git git = openGit(workTree)) {
            return StashReader.files(git.getRepository(), ObjectId.fromString(stash.id()));
        } catch (IOException e) {
            throw new GitException("Cannot read " + stash.ref() + ": " + e.getMessage(), e);
        }
    }

    @Override
    public FileDiff stashFileDiff(Path workTree, Stash stash, CommitFile file) {
        try (Git git = openGit(workTree)) {
            return DiffReader.readStash(git.getRepository(), ObjectId.fromString(stash.id()), file);
        } catch (IOException e) {
            throw new GitException("Cannot read " + file.path() + ": " + e.getMessage(), e);
        }
    }

    @Override
    public boolean stashFiles(Path workTree, List<FileChange> changes, String message) {
        if (changes.isEmpty()) {
            return false; // without paths Git would stash everything
        }
        // Git stashes a path that is no longer in the index, but then fails to restore it: unstage it first
        List<FileChange> goneFromIndex = changes.stream()
                .filter(c -> c.staged() == ChangeType.DELETED || c.staged() == ChangeType.RENAMED).toList();
        if (!goneFromIndex.isEmpty()) {
            unstage(workTree, goneFromIndex);
        }
        ObjectId before = readRepository(workTree, DefaultGitService::stashId);
        List<String> args = new ArrayList<>(List.of("--literal-pathspecs", "stash", "push", "--include-untracked"));
        addStashMessage(args, message);
        args.addAll(List.of("--pathspec-from-file=-", "--pathspec-file-nul"));
        cli.run(workTree, args, null, Map.of(),
                nulSeparated(changes.stream().flatMap(c -> c.paths().stream()).toList()));
        ObjectId after = readRepository(workTree, DefaultGitService::stashId);
        return after != null && !after.equals(before);
    }

    @Override
    public List<String> applyStash(Path workTree, Stash stash, boolean drop) {
        checkStash(workTree, stash);
        try {
            cli.run(workTree, List.of("stash", drop ? "pop" : "apply", stash.ref()));
            return List.of();
        } catch (GitCommandException e) {
            List<String> conflicts = conflicts(workTree);
            if (conflicts.isEmpty()) {
                throw e;
            }
            return conflicts;
        }
    }

    @Override
    public void dropStash(Path workTree, Stash stash) {
        checkStash(workTree, stash);
        cli.run(workTree, List.of("stash", "drop", stash.ref()));
    }

    /** Fails unless {@code stash} is still at its index, so a changed list never hits another stash. */
    private void checkStash(Path workTree, Stash stash) {
        boolean same;
        try (Git git = openGit(workTree)) {
            List<String> ids = new ArrayList<>();
            git.stashList().call().forEach(commit -> ids.add(commit.name()));
            same = stash.index() >= 0 && stash.index() < ids.size() && ids.get(stash.index()).equals(stash.id());
        } catch (IOException | GitAPIException e) {
            throw new GitException("Cannot read the stashes of " + workTree + ": " + e.getMessage(), e);
        }
        if (!same) {
            throw GitChangedMeanwhileException.stashes();
        }
    }

    private static ObjectId stashId(Repository repository) {
        try {
            Ref ref = repository.exactRef(Constants.R_STASH);
            return ref == null ? null : ref.getObjectId();
        } catch (IOException e) {
            throw new GitException("Cannot read the stashes: " + e.getMessage(), e);
        }
    }

    @Override
    public List<String> switchBranch(Path workTree, String branch) {
        return LocalFailures.busyFiles(cli.run(workTree, switchArgs(branch, null)).stderr());
    }

    @Override
    public List<String> switchToNewTrackingBranch(Path workTree, String remote, String branch) {
        checkRemoteBranch(workTree, remote, branch);
        return LocalFailures.busyFiles(cli.run(workTree, switchArgs(branch, remote)).stderr());
    }

    /**
     * Fails unless {@code remote} is a configured remote with the remote-tracking branch {@code branch}.
     * {@code git switch --create b --track r/b} updates the index and the working tree before it sets up the
     * tracking, so with a ref of no remote (e.g. {@code refs/remotes/pr/7}) it would leave the files of that
     * ref behind as changes on the current branch and fail.
     */
    private void checkRemoteBranch(Path workTree, String remote, String branch) {
        boolean known = readRepository(workTree, repository -> repository.getRemoteNames().contains(remote)
                && resolve(repository, Constants.R_REMOTES + remote + "/" + branch + "^{commit}") != null);
        if (!known) {
            throw new GitException("Not a branch of a configured remote: " + remote + "/" + branch);
        }
    }

    private static List<String> switchArgs(String branch, String remote) {
        return remote == null ? List.of("switch", "--no-guess", branch)
                : List.of("switch", "--create", branch, "--track", remote + "/" + branch);
    }

    @Override
    public StashedSwitch switchBranchWithStash(Path workTree, String branch, String remote, boolean includeUntracked,
                                               boolean restore) {
        if (branch.isEmpty() || branch.startsWith("-")) {
            throw new IllegalArgumentException("Not a branch: " + branch);
        }
        if (remote != null) {
            checkRemoteBranch(workTree, remote, branch);
        }
        List<LoggedCommand> log = new ArrayList<>();
        String previous = readRepository(workTree, DefaultGitService::localBranch);
        ObjectId before = readRepository(workTree, DefaultGitService::stashId);
        List<String> stashArgs = new ArrayList<>(List.of("stash", "push"));
        if (includeUntracked) {
            stashArgs.add("--include-untracked");
        }
        stashArgs.add("--message=WinGit: automatic stash before switching to " + branch);
        if (!cli.runLogged(workTree, stashArgs, log).succeeded()) {
            return new StashedSwitch(StashedSwitch.Outcome.NOT_STASHED, List.of(), log);
        }
        ObjectId created = readRepository(workTree, DefaultGitService::stashId);
        boolean stashed = created != null && !created.equals(before);
        boolean switched = cli.runLogged(workTree, switchArgs(branch, remote), log).succeeded();
        if (!stashed) {
            return new StashedSwitch(switched ? StashedSwitch.Outcome.RESTORED : StashedSwitch.Outcome.NOT_SWITCHED,
                    List.of(), log);
        }
        if (switched && !restore) {
            return new StashedSwitch(StashedSwitch.Outcome.STASHED, List.of(), log, previous, created.name());
        }
        return popOwnStash(workTree, created, switched, previous, log);
    }

    @Override
    public Optional<List<SwitchClash>> predictSwitchClashes(Path workTree, String branch, String remote) {
        String target = (remote == null ? Constants.R_HEADS + branch : Constants.R_REMOTES + remote + "/" + branch)
                + "^{commit}";
        ObjectId head = readRepository(workTree, repository -> resolve(repository, Constants.HEAD + "^{commit}"));
        ObjectId other = readRepository(workTree, repository -> resolve(repository, target));
        if (head == null || other == null) {
            return Optional.empty();
        }
        if (!untrustedCommandSettings(workTree).isEmpty()) {
            return Optional.empty(); // the trial would run the repository's own filters and merge drivers
        }
        Set<String> clashing = new LinkedHashSet<>();
        try {
            // A commit of the tracked changes, as a stash would hold them; stored nowhere.
            String changes = cli.run(workTree, List.of("stash", "create")).stdout().strip();
            if (!changes.isEmpty()) {
                GitResult merge = cli.runAllowing(workTree, List.of("merge-tree", "--write-tree", "--name-only",
                        "--no-messages", "-z", "--merge-base=" + head.name(), other.name(), changes), 1);
                if (merge.exitCode() == 1) {
                    String[] fields = merge.stdout().split("\0");
                    for (int i = 1; i < fields.length; i++) { // fields[0] is the merged tree
                        if (!fields[i].isEmpty()) {
                            clashing.add(fields[i]);
                        }
                    }
                }
            }
        } catch (GitCommandException e) {
            return Optional.empty(); // e.g. merge-tree without --write-tree or --merge-base (Git < 2.40)
        }
        List<String> untracked = status(workTree).changes().stream()
                .filter(FileChange::untrackedFile).map(FileChange::path).toList();
        List<String> asked = new ArrayList<>(clashing);
        asked.addAll(untracked);
        Set<String> there = readRepository(workTree, repository -> existingIn(repository, other, asked));
        List<SwitchClash> result = new ArrayList<>();
        for (String path : clashing) {
            result.add(new SwitchClash(path, there.contains(path)
                    ? SwitchClash.Reason.CHANGED_THERE : SwitchClash.Reason.MISSING_THERE));
        }
        for (String path : untracked) {
            if (there.contains(path) && !clashing.contains(path)) {
                result.add(new SwitchClash(path, SwitchClash.Reason.EXISTS_THERE));
            }
        }
        return Optional.of(result);
    }

    private static ObjectId resolve(Repository repository, String revision) {
        try {
            return repository.resolve(revision);
        } catch (IOException e) {
            throw new GitException("Cannot read " + revision + ": " + e.getMessage(), e);
        }
    }

    /** Those of {@code paths} that are files in the tree of {@code commit}. */
    private static Set<String> existingIn(Repository repository, ObjectId commit, List<String> paths) {
        Set<String> existing = new LinkedHashSet<>();
        try (RevWalk walk = new RevWalk(repository)) {
            RevCommit parsed = walk.parseCommit(commit);
            for (String path : paths) {
                try (TreeWalk tree = TreeWalk.forPath(repository, path, parsed.getTree())) {
                    if (tree != null) {
                        existing.add(path);
                    }
                }
            }
        } catch (IOException e) {
            throw new GitException("Cannot read the branch: " + e.getMessage(), e);
        }
        return existing;
    }

    /** Applies and drops the stash just created, if it is still the newest one. */
    private StashedSwitch popOwnStash(Path workTree, ObjectId created, boolean switched, String previous,
                                      List<LoggedCommand> log) {
        StashedSwitch.Outcome kept = switched ? StashedSwitch.Outcome.STASH_KEPT
                : StashedSwitch.Outcome.NOT_SWITCHED_STASH_KEPT;
        if (!created.equals(readRepository(workTree, DefaultGitService::stashId))) {
            return new StashedSwitch(kept, List.of(), log); // someone else stashed meanwhile: do not guess
        }
        if (cli.runLogged(workTree, List.of("stash", "pop", "stash@{0}"), log).succeeded()) {
            return new StashedSwitch(switched ? StashedSwitch.Outcome.RESTORED : StashedSwitch.Outcome.NOT_SWITCHED,
                    List.of(), log);
        }
        List<String> conflicts = conflicts(workTree);
        return new StashedSwitch(switched && !conflicts.isEmpty() ? StashedSwitch.Outcome.CONFLICTS : kept,
                conflicts, log, previous, created.name());
    }

    @Override
    public StashedSwitch goBackFromStashedSwitch(Path workTree, StashedSwitch conflicted) {
        if (!conflicted.canGoBack()) {
            throw new IllegalArgumentException("This switch cannot be taken back: " + conflicted.outcome());
        }
        ObjectId stash = ObjectId.fromString(conflicted.stash());
        if (!stash.equals(readRepository(workTree, DefaultGitService::stashId))) {
            throw new GitException("The stash with the changes is no longer the newest one; nothing was changed.");
        }
        List<String> newFiles = unchangedNewFilesOf(workTree, stash);
        List<LoggedCommand> log = new ArrayList<>();
        List<List<String>> steps = new ArrayList<>();
        steps.add(List.of("reset", "--hard", "HEAD"));
        if (!newFiles.isEmpty()) {
            List<String> clean = new ArrayList<>(List.of("--literal-pathspecs", "clean", "--force", "--"));
            clean.addAll(newFiles);
            steps.add(clean);
        }
        steps.add(switchArgs(conflicted.previousBranch(), null));
        for (List<String> step : steps) {
            if (!cli.runLogged(workTree, step, log).succeeded()) {
                return new StashedSwitch(StashedSwitch.Outcome.NOT_SWITCHED_STASH_KEPT, List.of(), log);
            }
        }
        if (!stash.equals(readRepository(workTree, DefaultGitService::stashId))
                || !cli.runLogged(workTree, List.of("stash", "pop", "stash@{0}"), log).succeeded()) {
            return new StashedSwitch(StashedSwitch.Outcome.NOT_SWITCHED_STASH_KEPT, conflicts(workTree), log);
        }
        return new StashedSwitch(StashedSwitch.Outcome.NOT_SWITCHED, List.of(), log);
    }

    /**
     * The new (untracked) files saved in {@code stash} that are on disk with the same content, so they can
     * be removed; fails if one of them was changed since.
     */
    private List<String> unchangedNewFilesOf(Path workTree, ObjectId stash) {
        Map<String, String> saved = readRepository(workTree, repository -> untrackedOf(repository, stash));
        List<String> present = saved.keySet().stream().filter(p -> Files.exists(workTree.resolve(p))).toList();
        if (present.isEmpty()) {
            return present;
        }
        List<String> args = new ArrayList<>(List.of("hash-object", "--"));
        args.addAll(present);
        List<String> hashes = cli.run(workTree, args).stdout().lines().map(String::strip).toList();
        for (int i = 0; i < present.size(); i++) {
            if (i >= hashes.size() || !hashes.get(i).equals(saved.get(present.get(i)))) {
                throw new GitException("The new file " + present.get(i) + " was changed after the switch;"
                        + " nothing was changed.");
            }
        }
        return present;
    }

    /** Path → blob id of the untracked files a stash saved (its third parent), empty if none. */
    private static Map<String, String> untrackedOf(Repository repository, ObjectId stash) {
        Map<String, String> files = new LinkedHashMap<>();
        try (RevWalk walk = new RevWalk(repository)) {
            RevCommit commit = walk.parseCommit(stash);
            if (commit.getParentCount() < 3) {
                return files;
            }
            RevCommit untracked = walk.parseCommit(commit.getParent(2));
            try (TreeWalk tree = new TreeWalk(repository)) {
                tree.addTree(untracked.getTree());
                tree.setRecursive(true);
                while (tree.next()) {
                    files.put(tree.getPathString(), tree.getObjectId(0).name());
                }
            }
        } catch (IOException e) {
            throw new GitException("Cannot read the stash: " + e.getMessage(), e);
        }
        return files;
    }

    /** The checked-out local branch, {@code null} if HEAD is detached. */
    private static String localBranch(Repository repository) {
        try {
            String full = repository.getFullBranch();
            return full != null && full.startsWith(Constants.R_HEADS) ? Repository.shortenRefName(full) : null;
        } catch (IOException e) {
            throw new GitException("Cannot read the current branch: " + e.getMessage(), e);
        }
    }

    private List<String> conflicts(Path workTree) {
        return status(workTree).changes().stream()
                .filter(c -> c.staged() == ChangeType.CONFLICTED || c.unstaged() == ChangeType.CONFLICTED)
                .map(FileChange::path).toList();
    }

    @Override
    public void init(Path dir) {
        cli.run(dir, List.of("init"));
    }

    @Override
    public void clone(String url, Path target, Consumer<String> progress) {
        Path absolute = target.toAbsolutePath().normalize();
        Path parent = absolute.getParent();
        if (parent == null) {
            throw new IllegalArgumentException("Cannot clone into a filesystem root: " + absolute);
        }
        boolean existed = Files.exists(absolute);
        try {
            Files.createDirectories(parent);
        } catch (IOException e) {
            throw new GitException("Cannot create folder " + parent + ": " + e.getMessage(), e);
        }
        try {
            // The target relative to the parent folder: Git in WSL cannot use a Windows path.
            Optional<WslPath> wsl = cli.wslLocation(parent);
            String source = wsl.isPresent() ? wslCloneSource(url, wsl.get().distro()) : url;
            cli.run(parent, List.of("clone", "--progress", "--", source, absolute.getFileName().toString()), progress,
                    sshEnvironment(parent, sshConfiguredOutsideRepositories(), false), null);
        } catch (GitException e) {
            if (!existed) {
                deleteQuietly(absolute);
            }
            throw e;
        }
    }

    /**
     * The clone source {@code url} for Git in {@code distro}: a local Windows path ({@code C:\repo},
     * {@code \\wsl.localhost\<distro>\...}) becomes the Linux path, other URLs stay as they are.
     *
     * @throws GitException for a local path that Git in {@code distro} cannot open (a network share, another
     *                      distribution)
     */
    static String wslCloneSource(String url, String distro) {
        String path = url.strip();
        if (path.regionMatches(true, 0, "file:///", 0, 8) && isDrivePath(path.substring(8))) {
            path = path.substring(8);
        }
        if (!isDrivePath(path) && !path.startsWith("\\\\") && !path.startsWith("//")) {
            return url;
        }
        return WslPath.toLinux(path, distro).orElseThrow(() -> new GitException(
                "Git in WSL (" + distro + ") cannot open " + url + ". Use a URL, or clone outside WSL."));
    }

    /** {@code C:\...} or {@code C:/...}. */
    private static boolean isDrivePath(String text) {
        return text.length() >= 3 && Character.isLetter(text.charAt(0)) && text.charAt(1) == ':'
                && (text.charAt(2) == '\\' || text.charAt(2) == '/');
    }

    @Override
    public void stage(Path workTree, List<FileChange> changes) {
        addToIndex(workTree, changes.stream().filter(c -> c.unstaged() != null).toList());
    }

    /**
     * Puts the working tree state of {@code changes} into the index ({@code git add --all}). A rename in the
     * working tree first takes its original out of the index: when the two names differ only in letter case,
     * {@code git add} alone would keep the old name (on Windows both are the same file).
     */
    private void addToIndex(Path workTree, List<FileChange> changes) {
        List<String> originals = changes.stream().filter(c -> c.unstaged() == ChangeType.RENAMED)
                .map(FileChange::originalPath).toList();
        if (!originals.isEmpty()) {
            cli.run(workTree, List.of("--literal-pathspecs", "rm", "--cached", "-q",
                    "--pathspec-from-file=-", "--pathspec-file-nul"), null, Map.of(), nulSeparated(originals));
        }
        List<String> paths = changes.stream().map(FileChange::path).toList();
        if (!paths.isEmpty()) {
            cli.run(workTree, List.of("--literal-pathspecs", "add", "--all",
                    "--pathspec-from-file=-", "--pathspec-file-nul"), null, Map.of(), nulSeparated(paths));
        }
    }

    @Override
    public void unstage(Path workTree, List<FileChange> changes) {
        // A rename is undone in the index only together with its original path.
        List<String> paths = changes.stream().filter(c -> c.staged() != null)
                .flatMap(c -> c.paths().stream()).toList();
        if (!paths.isEmpty()) {
            // 'reset' (unlike 'restore --staged') also works before the first commit.
            cli.run(workTree, List.of("--literal-pathspecs", "reset", "-q",
                    "--pathspec-from-file=-", "--pathspec-file-nul"), null, Map.of(), nulSeparated(paths));
        }
    }

    @Override
    public void discard(Path workTree, List<FileChange> changes) {
        for (DiscardStep step : discardSteps(changes)) {
            List<String> args = new ArrayList<>(List.of("--literal-pathspecs"));
            args.addAll(step.args());
            if (step.inline()) {
                args.add("--");
                args.addAll(step.paths());
                cli.run(workTree, args);
            } else {
                args.addAll(List.of("--pathspec-from-file=-", "--pathspec-file-nul"));
                cli.run(workTree, args, null, Map.of(), nulSeparated(step.paths()));
            }
        }
    }

    /** Paths given on the command line at most; more are passed on stdin. */
    static final int INLINE_PATHS = 20;
    /** Paths shown in {@link #discardCommands}; the rest are counted. */
    static final int SHOWN_PATHS = 3;

    /**
     * One Git command of a discard: {@code args} (without options and paths), then {@code paths}.
     *
     * @param pathFile whether the command can read its paths from stdin ({@code --pathspec-from-file})
     */
    record DiscardStep(List<String> args, List<String> paths, boolean pathFile) {
        /** Paths on the command line (few of them, or no other way), or on stdin. */
        boolean inline() {
            return !pathFile || paths.size() <= INLINE_PATHS;
        }
    }

    @Override
    public List<String> discardCommands(List<FileChange> changes) {
        List<String> commands = new ArrayList<>();
        for (DiscardStep step : discardSteps(changes)) {
            List<String> args = new ArrayList<>(step.args());
            args.add("--");
            int shown = step.paths().size() <= SHOWN_PATHS + 1 ? step.paths().size() : SHOWN_PATHS;
            args.addAll(step.paths().subList(0, shown));
            String command = CommandLog.display(args);
            int more = step.paths().size() - shown;
            commands.add(more == 0 ? command : command + " … (+" + more + ")");
        }
        return commands;
    }

    /**
     * What {@link #discard} runs: undo renames, restore the other files from HEAD. A rename in the working tree
     * is staged first, so that it is undone like a staged one also when the names differ only in letter case
     * (there Git cannot bring back the original while the renamed file is in its place). New files
     * ({@link GitService#isNew}) are refused: discarding them would mean deleting them.
     */
    static List<DiscardStep> discardSteps(List<FileChange> changes) {
        List<String> unstagedOriginals = new ArrayList<>();
        List<String> unstagedMovedTo = new ArrayList<>();
        List<String> movedTo = new ArrayList<>();
        List<String> tracked = new ArrayList<>();
        for (FileChange change : changes) {
            if (GitService.isNew(change)) {
                throw new IllegalArgumentException("A new file has no version to go back to: " + change.path());
            }
            if (change.unstaged() == ChangeType.RENAMED) {
                unstagedOriginals.add(change.originalPath());
                unstagedMovedTo.add(change.path());
            }
            if (change.staged() == ChangeType.RENAMED || change.unstaged() == ChangeType.RENAMED) {
                // Undo the move: drop the new path, bring the original back from HEAD (which has the content).
                movedTo.add(change.path());
                tracked.add(change.originalPath());
            } else {
                tracked.add(change.path());
            }
        }
        List<DiscardStep> steps = new ArrayList<>();
        if (!unstagedOriginals.isEmpty()) {
            steps.add(new DiscardStep(List.of("rm", "--cached", "-q"), unstagedOriginals, true));
            steps.add(new DiscardStep(List.of("add", "--all"), unstagedMovedTo, true));
        }
        if (!movedTo.isEmpty()) {
            steps.add(new DiscardStep(List.of("rm", "-f", "-q"), movedTo, true));
        }
        if (!tracked.isEmpty()) {
            steps.add(new DiscardStep(List.of("restore", "--source=HEAD", "--staged", "--worktree"), tracked, true));
        }
        return steps;
    }

    @Override
    public void commit(Path workTree, List<FileChange> changes, String message, Instant date, boolean amend) {
        if (changes.isEmpty() && !amend) {
            throw new IllegalArgumentException("Nothing selected to commit");
        }
        if (message.isBlank()) {
            throw new IllegalArgumentException("Commit message is empty");
        }
        // Files whose change is only in the index (e.g. a staged deletion) are not in the working
        // tree any more and would make 'git add' fail; they are committed as staged.
        List<FileChange> toAdd = new ArrayList<>();
        Set<String> uniquePaths = new LinkedHashSet<>();
        boolean originalOnDisk = false;
        for (FileChange change : changes) {
            uniquePaths.addAll(change.paths()); // a rename is committed together with the deletion of its original
            if (change.unstaged() != null) {
                toAdd.add(change);
            }
            if (change.originalPath() != null && Files.exists(workTree.resolve(change.originalPath()))) {
                originalOnDisk = true;
            }
        }
        List<String> paths = new ArrayList<>(uniquePaths);
        addToIndex(workTree, toAdd);
        Map<String, String> environment = date == null ? Map.of() : Map.of(
                "GIT_AUTHOR_DATE", gitDate(date, ZoneId.systemDefault()),
                "GIT_COMMITTER_DATE", gitDate(date, ZoneId.systemDefault()));
        // An amend takes the author (with its date) from the old commit; only --date replaces that date.
        List<String> amendArgs = new ArrayList<>();
        if (amend) {
            amendArgs.add("--amend");
            if (date != null) {
                amendArgs.add("--date=" + gitDate(date, ZoneId.systemDefault()));
            }
        }
        if (readRepository(workTree, r -> r.getRepositoryState() != RepositoryState.SAFE)) {
            if (amend) {
                throw new IllegalStateException("Cannot amend while a merge or similar operation is in progress");
            }
            cli.run(workTree, List.of("commit", "--file=-"), null, environment, message);
            return;
        }
        if (paths.isEmpty()) {
            // only the message of the last commit: --only without paths leaves other staged changes out
            List<String> args = new ArrayList<>(List.of("commit", "--only", "--file=-"));
            args.addAll(amendArgs);
            cli.run(workTree, args, null, environment, message);
            return;
        }
        if (originalOnDisk) {
            commitFromOwnIndex(workTree, paths, message, environment, amendArgs);
            return;
        }
        Path pathspecFile = null;
        try {
            // Git in WSL cannot read the Windows temp folder by its Windows path: there the file goes to the
            // repository's own Git folder, which has a Linux path in the same distribution.
            Optional<WslPath> wsl = cli.wslLocation(workTree);
            pathspecFile = wsl.isEmpty() ? Files.createTempFile("wingit-commit-", ".paths")
                    : Files.createTempFile(readRepository(workTree, r -> r.getDirectory().toPath()),
                            "wingit-commit-", ".paths");
            Files.writeString(pathspecFile, nulSeparated(paths), StandardCharsets.UTF_8);
            String pathspecArg = wsl.isEmpty() ? pathspecFile.toString()
                    : WslPath.toLinux(pathspecFile.toAbsolutePath().toString(), wsl.get().distro())
                            .orElseThrow(() -> new GitException("Git folder of " + workTree + " is not in WSL"));
            List<String> args = new ArrayList<>(List.of("--literal-pathspecs", "commit", "--file=-",
                    "--pathspec-from-file=" + pathspecArg, "--pathspec-file-nul"));
            args.addAll(amendArgs);
            cli.run(workTree, args, null, environment, message);
        } catch (IOException e) {
            throw new GitException("Cannot prepare the commit: " + e.getMessage(), e);
        } finally {
            if (pathspecFile != null) {
                try {
                    Files.deleteIfExists(pathspecFile);
                } catch (IOException ignored) {
                    // temp file, removed by the OS eventually
                }
            }
        }
    }

    /**
     * Commits {@code paths} as they are in the index, and nothing else staged, through an index of its own (HEAD
     * plus those paths). {@code git commit <paths>} cannot do it when the original path of a rename still names a
     * file on disk: it reads every given path from the working tree, so with names that differ only in letter
     * case (on Windows one file) the commit would get the file under both names, or fail.
     */
    private void commitFromOwnIndex(Path workTree, List<String> paths, String message,
                                    Map<String, String> environment, List<String> amendArgs) {
        Path gitDir = readRepository(workTree, r -> r.getDirectory().toPath());
        Path index = gitDir.resolve("wingit-commit.index");
        try {
            Files.deleteIfExists(index);
            Optional<WslPath> wsl = cli.wslLocation(workTree);
            String indexArg = wsl.isEmpty() ? index.toAbsolutePath().toString()
                    : WslPath.toLinux(index.toAbsolutePath().toString(), wsl.get().distro())
                            .orElseThrow(() -> new GitException("Git folder of " + workTree + " is not in WSL"));
            Map<String, String> ownIndex = new HashMap<>(environment);
            ownIndex.put("GIT_INDEX_FILE", indexArg);
            String entries = readRepository(workTree, r -> {
                try {
                    return indexInfo(r.readDirCache(), paths);
                } catch (IOException e) {
                    throw new GitException("Cannot read the index of " + workTree + ": " + e.getMessage(), e);
                }
            });
            cli.run(workTree, List.of("read-tree", "HEAD"), null, ownIndex, null);
            cli.run(workTree, List.of("update-index", "-z", "--index-info"), null, ownIndex, entries);
            List<String> args = new ArrayList<>(List.of("commit", "--file=-"));
            args.addAll(amendArgs);
            cli.run(workTree, args, null, ownIndex, message);
        } catch (IOException e) {
            throw new GitException("Cannot prepare the commit: " + e.getMessage(), e);
        } finally {
            try {
                Files.deleteIfExists(index);
                Files.deleteIfExists(gitDir.resolve("wingit-commit.index.lock"));
            } catch (IOException ignored) {
                // left in the Git folder; the next such commit replaces it
            }
        }
    }

    /**
     * Input of {@code git update-index -z --index-info}: each path as {@code index} has it, or its removal (mode 0)
     * when the index does not have it.
     */
    static String indexInfo(DirCache index, List<String> paths) {
        StringBuilder info = new StringBuilder();
        for (String path : paths) {
            DirCacheEntry entry = index.getEntry(path);
            if (entry == null) {
                info.append("0 ").append(ObjectId.zeroId().name());
            } else {
                info.append(Integer.toOctalString(entry.getRawMode())).append(' ').append(entry.getObjectId().name());
            }
            info.append('\t').append(path).append('\0');
        }
        return info.toString();
    }

    /** Local config key ({@code wingit.commitDate}) of the remembered commit date, an ISO-8601 instant. */
    private static final String WINGIT_SECTION = "wingit";
    private static final String COMMIT_DATE_KEY = "commitDate";

    @Override
    public Optional<Instant> savedCommitDate(Path workTree) {
        String value;
        try {
            value = readRepository(workTree,
                    r -> r.getConfig().getString(WINGIT_SECTION, null, COMMIT_DATE_KEY));
        } catch (GitException e) {
            return Optional.empty();
        }
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Instant.parse(value.strip()));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    @Override
    public void setSavedCommitDate(Path workTree, Instant date) {
        String key = WINGIT_SECTION + "." + COMMIT_DATE_KEY;
        if (date != null) {
            cli.run(workTree, List.of("config", "--local", key, date.toString()));
        } else if (readRepository(workTree,
                r -> r.getConfig().getString(WINGIT_SECTION, null, COMMIT_DATE_KEY) != null)) {
            // 'git config --unset' fails when the key is missing, hence the check
            cli.run(workTree, List.of("config", "--local", "--unset-all", key));
        }
    }

    @Override
    public AmendCheck amendCheck(Path workTree) {
        return readRepository(workTree, r -> {
            try {
                ObjectId head = r.resolve(Constants.HEAD);
                if (head == null) {
                    return AmendCheck.notPossible(AmendCheck.State.NO_COMMIT);
                }
                if (r.getRepositoryState() != RepositoryState.SAFE) {
                    return AmendCheck.notPossible(AmendCheck.State.OPERATION_IN_PROGRESS);
                }
                AmendCheck.State state = LogReader.isOnRemoteBranch(r, head)
                        ? AmendCheck.State.PUSHED : AmendCheck.State.POSSIBLE;
                try (RevWalk walk = new RevWalk(r)) {
                    return new AmendCheck(state, walk.parseCommit(head).getFullMessage());
                }
            } catch (IOException e) {
                throw new GitException("Cannot read history of " + workTree + ": " + e.getMessage(), e);
            }
        });
    }

    /** File in the Git directory with the message of a commit not made yet. */
    static final String COMMIT_DRAFT_FILE = "WINGIT_COMMIT_MSG";

    @Override
    public Optional<String> commitDraft(Path workTree) {
        try {
            Path file = readRepository(workTree, r -> r.getDirectory().toPath()).resolve(COMMIT_DRAFT_FILE);
            if (!Files.isRegularFile(file)) {
                return Optional.empty();
            }
            String text = Files.readString(file, StandardCharsets.UTF_8);
            return text.isBlank() ? Optional.empty() : Optional.of(text);
        } catch (GitException | IOException e) {
            return Optional.empty();
        }
    }

    @Override
    public void setCommitDraft(Path workTree, String message) {
        Path file = readRepository(workTree, r -> r.getDirectory().toPath()).resolve(COMMIT_DRAFT_FILE);
        try {
            if (message == null || message.isBlank()) {
                Files.deleteIfExists(file);
            } else {
                Files.writeString(file, message, StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            throw new GitException("Cannot save the commit message draft: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean push(Path workTree, Credentials credentials, Consumer<String> progress) {
        return push(workTree, credentials, progress, false);
    }

    @Override
    public boolean forcePush(Path workTree, Credentials credentials, Consumer<String> progress) {
        return push(workTree, credentials, progress, true);
    }

    @Override
    public boolean pushBranch(Path workTree, String branch, Credentials credentials, Consumer<String> progress) {
        return push(workTree, readRepository(workTree, r -> RemoteTarget.forPush(r, branch)), credentials, progress,
                false);
    }

    private boolean push(Path workTree, Credentials credentials, Consumer<String> progress, boolean force) {
        return push(workTree, readRepository(workTree, RemoteTarget::forPush), credentials, progress, force);
    }

    private boolean push(Path workTree, RemoteTarget target, Credentials credentials, Consumer<String> progress,
                         boolean force) {
        GitResult result = runRemote(workTree, pushArgs(target, force), target.url(), credentials, progress);
        return !pushedNothing(result.stderr());
    }

    @Override
    public String forcePushCommand(Path workTree) {
        return CommandLog.display(pushArgs(readRepository(workTree, RemoteTarget::forPush), true));
    }

    private static List<String> pushArgs(RemoteTarget target, boolean force) {
        String source = "refs/heads/" + target.branch();
        List<String> args = new ArrayList<>(List.of("push", "--progress", "--follow-tags"));
        if (force) {
            // expects the server branch where our remote-tracking branch says (the last fetch)
            args.add("--force-with-lease");
        }
        if (target.hasUpstream()) {
            args.addAll(List.of(target.remote(), source + ":" + target.remoteRef()));
        } else {
            args.addAll(List.of("--set-upstream", target.remote(), source + ":" + source));
        }
        return args;
    }

    /** Git's answer when the server already has everything: {@code Everything up-to-date}. */
    static boolean pushedNothing(String stderr) {
        return stderr.lines().map(String::strip).anyMatch(line -> line.equals("Everything up-to-date"));
    }

    /**
     * Git's answer when there is nothing new to pull: {@code Already up to date.} (older: up-to-date) for a
     * merge, {@code Current branch main is up to date.} for a rebase.
     */
    static boolean pulledNothing(String stdout) {
        return stdout.lines().map(String::strip)
                .anyMatch(line -> line.startsWith("Already up to date") || line.startsWith("Already up-to-date")
                        || line.startsWith("Current branch ") && line.endsWith(" is up to date."));
    }

    @Override
    public void fetch(Path workTree, Credentials credentials, Consumer<String> progress) {
        FetchSource source = readRepository(workTree, FetchSource::read);
        if (source == null) {
            throw new GitRemoteSetupException(GitRemoteSetupException.Problem.NO_REMOTE, null, null,
                    "The repository has no remote to fetch from.");
        }
        runRemote(workTree, source.args(true), source.url(), credentials, progress);
    }

    @Override
    public List<String> untrustedCommandSettings(Path workTree) {
        if (trusted.isTrusted(workTree)) {
            return List.of();
        }
        return readRepository(workTree, CommandSettings::find);
    }

    @Override
    public void trustRepository(Path workTree) {
        try {
            trusted.trust(workTree);
        } catch (UncheckedIOException e) {
            throw new GitException(e.getMessage(), e);
        }
    }

    @Override
    public boolean isTrustedRepository(Path workTree) {
        return trusted.isTrusted(workTree);
    }

    @Override
    public void forgetTrust(Path workTree) {
        try {
            trusted.forget(workTree);
        } catch (UncheckedIOException e) {
            throw new GitException(e.getMessage(), e);
        }
    }

    @Override
    public boolean fetchInBackground(Path workTree) {
        boolean trustedRepository = trusted.isTrusted(workTree);
        FetchSource source = readRepository(workTree,
                repository -> trustedRepository || CommandSettings.find(repository).isEmpty()
                        ? FetchSource.read(repository) : null);
        if (source == null) {
            // no remote, or the repository's own settings would make Git run a program: a downloaded
            // repository could bring them along, so unless the user trusts it, only a Fetch the user clicks
            // runs Git there
            return false;
        }
        Map<String, String> environment = new HashMap<>(AskPass.storedOnlyEnvironment());
        // OpenSSH would wait for a passphrase or a host key answer nobody sees; fail instead.
        environment.putAll(sshEnvironment(workTree, !source.defaultSsh(), true));
        List<String> args = new ArrayList<>(source.args(false));
        if (!trustedRepository) {
            // submodules have a configuration of their own, which was not checked
            args.add(1, "--no-recurse-submodules");
        }
        // Git reports updated refs on stderr; nothing there means nothing changed.
        return CommandLog.automatic(() -> !cli.run(workTree, args, null, environment, null)
                .stderr().isBlank());
    }

    /**
     * What {@code git fetch} is run with.
     *
     * @param remote     the remote to fetch, {@code null} for all remotes
     * @param url        its URL (of some remote for all), for sign-in
     * @param defaultSsh SSH is not configured by the user ({@code core.sshCommand}, {@code GIT_SSH...}),
     *                   so Git uses plain {@code ssh}
     */
    private record FetchSource(String remote, String url, boolean defaultSsh) {

        FetchSource {
            RemoteTarget.checkName(remote);
        }

        /** {@code null} for a repository without remotes. */
        static FetchSource read(Repository repository) {
            StoredConfig config = repository.getConfig();
            Set<String> remotes = config.getSubsections(ConfigConstants.CONFIG_REMOTE_SECTION);
            if (remotes.isEmpty()) {
                return null;
            }
            String remote = RemoteTarget.defaultRemote(repository).orElse(null);
            String url = config.getString(ConfigConstants.CONFIG_REMOTE_SECTION,
                    remote != null ? remote : remotes.iterator().next(), ConfigConstants.CONFIG_KEY_URL);
            boolean defaultSsh = !sshConfigured(config);
            return new FetchSource(remote, url != null ? url : remote, defaultSsh);
        }

        List<String> args(boolean progress) {
            List<String> args = new ArrayList<>(List.of("fetch", "--prune"));
            if (progress) {
                args.add("--progress");
            }
            args.add(remote != null ? remote : "--all");
            return args;
        }
    }

    @Override
    public boolean pull(Path workTree, Credentials credentials, Consumer<String> progress, Boolean rebase,
                        boolean allowUnrelated) {
        boolean[] rebaseConfigured = new boolean[1];
        boolean[] configuredRebases = new boolean[1];
        boolean wsl = cli.wslLocation(workTree).isPresent();
        RemoteTarget target = readRepository(workTree, repository -> {
            RemoteTarget t = RemoteTarget.forPull(repository);
            if (!wsl) {
                StoredConfig config = repository.getConfig();
                PullConfig pull = new PullConfig(
                        config.getString(ConfigConstants.CONFIG_BRANCH_SECTION, t.branch(), "rebase"),
                        config.getString("pull", null, "rebase"));
                rebaseConfigured[0] = pull.configured();
                configuredRebases[0] = pull.rebases();
            }
            return t;
        });
        if (wsl) {
            // JGit reads the global configuration of Windows; Git in WSL reads ~/.gitconfig of the distribution.
            PullConfig pull = wslPullConfig(workTree, target.branch());
            rebaseConfigured[0] = pull.configured();
            configuredRebases[0] = pull.rebases();
        }
        List<String> args = new ArrayList<>(List.of("pull", "--progress", "--no-edit"));
        if (rebase != null) {
            args.add(rebase ? "--rebase" : "--no-rebase");
        } else if (!rebaseConfigured[0]) {
            // Without pull.rebase Git refuses to reconcile diverged branches; merge like Git used to.
            args.add("--no-rebase");
        }
        if (rebase != null ? rebase : configuredRebases[0]) {
            // A rebase refuses any uncommitted change, even with nothing to pull; Git puts them aside
            // and brings them back itself (a merge only stops when the pulled files clash with them).
            args.add("--autostash");
        }
        if (allowUnrelated) {
            args.add("--allow-unrelated-histories");
        }
        try {
            return !pulledNothing(runRemote(workTree, args, target.url(), credentials, progress).stdout());
        } catch (GitCommandException e) {
            boolean refused = RemoteFailures.find(e.stderr()).isPresent(); // refused before changing anything
            List<String> conflicts = refused ? List.of() : conflicts(workTree);
            if (!conflicts.isEmpty()) {
                boolean rebasing = readRepository(workTree, r -> r.getRepositoryState().isRebasing());
                throw new GitMergeConflictException(conflicts, rebasing, e);
            }
            throw e;
        }
    }

    @Override
    public StashedPull pullWithStash(Path workTree, Credentials credentials, Consumer<String> progress,
                                     boolean includeUntracked, Boolean rebase) {
        ObjectId before = readRepository(workTree, DefaultGitService::stashId);
        List<String> stashArgs = new ArrayList<>(List.of("stash", "push"));
        if (includeUntracked) {
            stashArgs.add("--include-untracked");
        }
        stashArgs.add("--message=" + StashedPull.STASH_MESSAGE);
        cli.run(workTree, stashArgs);
        ObjectId created = readRepository(workTree, DefaultGitService::stashId);
        boolean stashed = created != null && !created.equals(before);
        try {
            pull(workTree, credentials, progress, rebase);
        } catch (GitMergeConflictException e) {
            if (!stashed) {
                throw e;
            }
            return new StashedPull(StashedPull.Outcome.PULL_CONFLICTS, e.conflicts(), e.rebase());
        } catch (RuntimeException e) {
            if (stashed) {
                popAfterFailedPull(workTree, created);
            }
            throw e;
        }
        if (!stashed) {
            return new StashedPull(StashedPull.Outcome.RESTORED, List.of());
        }
        if (!created.equals(readRepository(workTree, DefaultGitService::stashId))) {
            return new StashedPull(StashedPull.Outcome.STASH_KEPT, List.of()); // someone stashed meanwhile
        }
        try {
            cli.run(workTree, List.of("stash", "pop", "stash@{0}"));
            return new StashedPull(StashedPull.Outcome.RESTORED, List.of());
        } catch (GitCommandException e) {
            List<String> conflicts = conflicts(workTree);
            return new StashedPull(conflicts.isEmpty() ? StashedPull.Outcome.STASH_KEPT
                    : StashedPull.Outcome.RESTORE_CONFLICTS, conflicts);
        }
    }

    /**
     * The pull failed (or was cancelled) before changing anything: brings the stashed changes back; if that
     * fails they stay in the stash. Runs even when the thread was interrupted.
     */
    private void popAfterFailedPull(Path workTree, ObjectId created) {
        boolean interrupted = Thread.interrupted();
        try {
            if (created.equals(readRepository(workTree, DefaultGitService::stashId))) {
                cli.run(workTree, List.of("stash", "pop", "--index", "stash@{0}"));
            }
        } catch (RuntimeException e) {
            // the changes stay in the stash; the pull error is what the user sees
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public void deleteRemoteBranch(Path workTree, String remote, String branch, Credentials credentials,
                                   Consumer<String> progress) {
        String url = readRepository(workTree, repository -> RemoteTarget.pushUrl(repository, remote));
        runRemote(workTree, List.of("push", "--progress", remote, "--delete", "refs/heads/" + branch),
                url, credentials, progress);
    }

    @Override
    public void renameRemoteBranch(Path workTree, String remote, String name, String newName,
                                   Credentials credentials, Consumer<String> progress) {
        if (!BranchNames.isValid(newName)) {
            throw new IllegalArgumentException("Not a valid branch name: " + newName);
        }
        String[] urlAndId = readRepository(workTree, repository -> {
            try {
                ObjectId id = repository.resolve(Constants.R_REMOTES + remote + "/" + name);
                if (id == null) {
                    throw new GitException("Remote branch '" + remote + "/" + name + "' is not known; fetch first.");
                }
                return new String[] {RemoteTarget.pushUrl(repository, remote), id.name()};
            } catch (IOException e) {
                throw new GitException("Cannot read " + remote + "/" + name + ": " + e.getMessage(), e);
            }
        });
        String oldRef = Constants.R_HEADS + name;
        String newRef = Constants.R_HEADS + newName;
        // The leases make the push fail (atomically, nothing changes) if the old branch moved on the
        // server since the last fetch or the new name is already taken there.
        runRemote(workTree, List.of("push", "--progress", "--atomic",
                "--force-with-lease=" + oldRef + ":" + urlAndId[1],
                "--force-with-lease=" + newRef + ":",
                remote, urlAndId[1] + ":" + newRef, ":" + oldRef), urlAndId[0], credentials, progress);
        retrack(workTree, remote, oldRef, newRef);
    }

    /** Points local branches tracking {@code remote}/{@code oldRef} at {@code newRef}. */
    private void retrack(Path workTree, String remote, String oldRef, String newRef) {
        List<String> tracking = readRepository(workTree, repository -> {
            StoredConfig config = repository.getConfig();
            List<String> result = new ArrayList<>();
            for (String branch : config.getSubsections(ConfigConstants.CONFIG_BRANCH_SECTION)) {
                if (remote.equals(config.getString(ConfigConstants.CONFIG_BRANCH_SECTION, branch,
                        ConfigConstants.CONFIG_KEY_REMOTE))
                        && oldRef.equals(config.getString(ConfigConstants.CONFIG_BRANCH_SECTION, branch,
                        ConfigConstants.CONFIG_KEY_MERGE))) {
                    result.add(branch);
                }
            }
            return result;
        });
        for (String branch : tracking) {
            cli.run(workTree, List.of("config", "--local", "branch." + branch + ".merge", newRef));
        }
    }

    @Override
    public void storeCredentials(Path workTree, String url, Credentials credentials) {
        String input = "url=" + singleLine(url) + "\n"
                + "username=" + singleLine(credentials.username()) + "\n"
                + "password=" + singleLine(credentials.password()) + "\n\n";
        // The user name first: it also helps when the helper already holds the password but has
        // several accounts for this host and cannot choose one without asking.
        String origin = credentialOrigin(url);
        if (origin != null) {
            cli.run(workTree, List.of("config", "--local", "credential." + origin + ".username",
                    credentials.username()));
        }
        cli.run(workTree, List.of("credential", "approve"), null, Map.of(), input);
    }

    @Override
    public Optional<Credentials> storedCredentials(Path workTree, String url) {
        checkHelperTrusted(workTree);
        GitResult result;
        try {
            result = cli.run(workTree, List.of("credential", "fill"), null, noPromptEnvironment(),
                    "url=" + singleLine(url) + "\n\n");
        } catch (GitCommandException e) {
            return Optional.empty(); // nothing stored: Git wanted to ask, which is switched off
        }
        String username = null;
        String password = null;
        for (String line : result.stdout().split("\n")) {
            if (line.startsWith("username=")) {
                username = line.substring("username=".length()).strip();
            } else if (line.startsWith("password=")) {
                password = line.substring("password=".length()).replace("\r", "");
            }
        }
        return password == null || password.isEmpty() ? Optional.empty()
                : Optional.of(new Credentials(username == null ? "" : username, password));
    }

    @Override
    public void forgetCredentials(Path workTree, String url, Credentials stored) {
        checkHelperTrusted(workTree);
        String input = "url=" + singleLine(url) + "\n"
                + (stored.username().isEmpty() ? "" : "username=" + singleLine(stored.username()) + "\n")
                + "password=" + singleLine(stored.password()) + "\n\n";
        cli.run(workTree, List.of("credential", "reject"), null, noPromptEnvironment(), input);
    }

    /**
     * For reading saved credentials only: Git Credential Manager shows no window, and Git runs no askpass
     * program (an empty {@code GIT_ASKPASS} also hides {@code core.askPass} and {@code SSH_ASKPASS}); the
     * terminal prompt is off anyway.
     */
    private static Map<String, String> noPromptEnvironment() {
        Map<String, String> environment = new HashMap<>(AskPass.storedOnlyEnvironment());
        environment.put("GIT_ASKPASS", "");
        return environment;
    }

    /** A credential helper named by the repository's own settings runs only in a trusted repository. */
    private void checkHelperTrusted(Path workTree) {
        if (!trusted.isTrusted(workTree) && !readRepository(workTree, CommandSettings::find).isEmpty()) {
            throw new GitException("The repository's own settings name programs; trust it first");
        }
    }

    /** {@code https://host[:port]} of an HTTP(S) URL (without user and path), or {@code null}. */
    static String credentialOrigin(String url) {
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme();
            if (uri.getHost() == null || scheme == null
                    || !(scheme.equalsIgnoreCase("https") || scheme.equalsIgnoreCase("http"))) {
                return null;
            }
            return scheme.toLowerCase(Locale.ROOT) + "://" + uri.getHost()
                    + (uri.getPort() >= 0 ? ":" + uri.getPort() : "");
        } catch (URISyntaxException e) {
            return null;
        }
    }

    private GitResult runRemote(Path workTree, List<String> args, String url, Credentials credentials,
                                Consumer<String> progress) {
        List<String> command = credentials == null ? args : AskPass.withOptions(credentials, args);
        boolean wsl = cli.wslLocation(workTree).isPresent();
        Map<String, String> environment = new HashMap<>(credentials == null ? AskPass.storedOnlyEnvironment()
                : wsl ? AskPass.environment(credentials, true) : AskPass.environment(credentials));
        environment.putAll(sshEnvironment(workTree, readRepository(workTree, r -> sshConfigured(r.getConfig())),
                false));
        try {
            return cli.run(workTree, command, progress, environment, null);
        } catch (GitCommandException e) {
            if (AuthFailures.isAuthenticationFailure(e.stderr())) {
                throw new GitAuthenticationException(url, e.stderr(), e);
            }
            throw e;
        }
    }

    /**
     * Opens {@code workTree} for JGit. Unless the user trusts the repository, the {@code filter.*} commands
     * of its own configuration are ignored: JGit would run them while reading the status or a diff, and a
     * downloaded repository could bring any command along.
     */
    private Git openGit(Path workTree) throws IOException {
        Git git = Git.open(workTree.toFile());
        if (!trusted.isTrusted(workTree)) {
            CommandSettings.ignoreOwnFilters(git.getRepository());
        }
        return git;
    }

    private <T> T readRepository(Path workTree, Function<Repository, T> reader) {
        try (Git git = openGit(workTree)) {
            return reader.apply(git.getRepository());
        } catch (IOException e) {
            throw new GitException("Cannot open repository " + workTree + ": " + e.getMessage(), e);
        }
    }

    /** Git's internal date format, e.g. {@code 1700000000 +0100}; unambiguous for any locale. */
    static String gitDate(Instant date, ZoneId zone) {
        ZoneOffset offset = zone.getRules().getOffset(date);
        int minutes = Math.abs(offset.getTotalSeconds()) / 60;
        return String.format("%d %s%02d%02d", date.getEpochSecond(),
                offset.getTotalSeconds() < 0 ? "-" : "+", minutes / 60, minutes % 60);
    }

    private static String nulSeparated(List<String> paths) {
        return String.join("\0", paths);
    }

    /** Git's credential protocol is line based; a line break would inject extra attributes. */
    private static String singleLine(String value) {
        if (value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0 || value.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("Credentials must not contain line breaks");
        }
        return value;
    }

    /** Removes a partially cloned directory; Git marks pack files read-only on Windows. */
    private static void deleteQuietly(Path dir) {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    path.toFile().setWritable(true);
                    Files.deleteIfExists(path);
                } catch (IOException e) {
                    // best effort; leftovers are reported by the next clone attempt
                }
            });
        } catch (IOException e) {
            // best effort
        }
    }
}
