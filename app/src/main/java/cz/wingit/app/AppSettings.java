package cz.wingit.app;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

import cz.wingit.ui.EditorFont;
import cz.wingit.ui.Language;
import cz.wingit.ui.Theme;
import cz.wingit.ui.common.WindowLayout;
import cz.wingit.ui.history.AuthorDisplay;
import cz.wingit.ui.settings.Appearance;
import cz.wingit.ui.settings.FetchInterval;
import cz.wingit.ui.settings.Preferences;

/**
 * Small persistent user settings, stored as a UTF-8 properties file. Each change is saved at once.
 */
final class AppSettings {

    private static final String LAST_OPENED_REPOSITORY = "lastOpenedRepository";
    private static final String LAST_SELECTED_FILE = "lastSelectedFile";
    /** Key prefixes of the saved window layouts: {@code <prefix>x}, {@code <prefix>divider.<name>}, ... */
    private static final String MAIN_WINDOW = "window.";
    private static final String LOG_WINDOW = "logWindow.";
    private static final String LANGUAGE = "ui.language";
    private static final String THEME = "ui.theme";
    private static final String FETCH_ENABLED = "fetch.auto";
    private static final String FETCH_MINUTES = "fetch.intervalMinutes";
    private static final String SSH_KEY = "ssh.key";
    private static final String GIT_EXECUTABLE = "git.executable";
    private static final String DIFF_FONT_FAMILY = "diff.font.family";
    private static final String DIFF_FONT_SIZE = "diff.font.size";
    private static final String CHECK_UPDATES = "update.checkAtStart";
    private static final String WSL_GIT = "git.wsl";
    private static final String TEXT_EDITOR = "editor.program";
    private static final String AUTHOR_DISPLAY = "history.authors";

    private final Path file;
    private final Properties properties = new Properties();

    private AppSettings(Path file) {
        this.file = file;
    }

    /** Loads settings; a missing or unreadable file gives defaults (settings are not critical). */
    static AppSettings load(Path file) {
        AppSettings settings = new AppSettings(file);
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                settings.properties.load(reader);
            } catch (IOException | IllegalArgumentException e) {
                settings.properties.clear();
            }
        }
        return settings;
    }

    Optional<Path> lastOpenedRepository() {
        String value = properties.getProperty(LAST_OPENED_REPOSITORY);
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Path.of(value));
        } catch (InvalidPathException e) {
            return Optional.empty();
        }
    }

    /**
     * Remembers the opened repository ({@code empty} = none) and saves.
     *
     * @throws UncheckedIOException if the file cannot be written
     */
    void setLastOpenedRepository(Optional<Path> repository) {
        String old = properties.getProperty(LAST_OPENED_REPOSITORY);
        String value = repository.map(Path::toString).orElse(null);
        if (value == null ? old == null : value.equals(old)) {
            return;
        }
        if (value == null) {
            properties.remove(LAST_OPENED_REPOSITORY);
        } else {
            properties.setProperty(LAST_OPENED_REPOSITORY, value);
        }
        save();
    }

    /** File selected in the file list of the last opened repository (repository-relative), if any. */
    Optional<String> lastSelectedFile() {
        String value = properties.getProperty(LAST_SELECTED_FILE);
        return value == null || value.isBlank() ? Optional.empty() : Optional.of(value);
    }

    /**
     * Remembers the selected file ({@code empty} = none) and saves.
     *
     * @throws UncheckedIOException if the file cannot be written
     */
    void setLastSelectedFile(Optional<String> file) {
        String old = properties.getProperty(LAST_SELECTED_FILE);
        String value = file.orElse(null);
        if (value == null ? old == null : value.equals(old)) {
            return;
        }
        if (value == null) {
            properties.remove(LAST_SELECTED_FILE);
        } else {
            properties.setProperty(LAST_SELECTED_FILE, value);
        }
        save();
    }

    /** The saved main-window geometry, or empty if none was saved or it is incomplete. */
    Optional<WindowLayout> windowLayout() {
        return layout(MAIN_WINDOW);
    }

    /**
     * Remembers the main-window geometry and saves.
     *
     * @throws UncheckedIOException if the file cannot be written
     */
    void setWindowLayout(WindowLayout layout) {
        setLayout(MAIN_WINDOW, layout);
    }

    /** The saved geometry of the log window, or empty if none was saved or it is incomplete. */
    Optional<WindowLayout> logWindowLayout() {
        return layout(LOG_WINDOW);
    }

    /**
     * Remembers the log-window geometry and saves.
     *
     * @throws UncheckedIOException if the file cannot be written
     */
    void setLogWindowLayout(WindowLayout layout) {
        setLayout(LOG_WINDOW, layout);
    }

    private Optional<WindowLayout> layout(String prefix) {
        try {
            String x = properties.getProperty(prefix + "x");
            String y = properties.getProperty(prefix + "y");
            String width = properties.getProperty(prefix + "width");
            String height = properties.getProperty(prefix + "height");
            if (x == null || y == null || width == null || height == null) {
                return Optional.empty();
            }
            String dividerPrefix = prefix + "divider.";
            Map<String, WindowLayout.Divider> dividers = new LinkedHashMap<>();
            for (String key : properties.stringPropertyNames()) {
                if (key.startsWith(dividerPrefix)) {
                    dividers.put(key.substring(dividerPrefix.length()), parseDivider(properties.getProperty(key)));
                }
            }
            return Optional.of(new WindowLayout(Integer.parseInt(x.trim()), Integer.parseInt(y.trim()),
                    Integer.parseInt(width.trim()), Integer.parseInt(height.trim()),
                    Boolean.parseBoolean(properties.getProperty(prefix + "maximized", "false").trim()), dividers));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private void setLayout(String prefix, WindowLayout layout) {
        String dividerPrefix = prefix + "divider.";
        properties.stringPropertyNames().stream()
                .filter(key -> key.startsWith(dividerPrefix))
                .forEach(properties::remove);
        properties.setProperty(prefix + "x", Integer.toString(layout.x()));
        properties.setProperty(prefix + "y", Integer.toString(layout.y()));
        properties.setProperty(prefix + "width", Integer.toString(layout.width()));
        properties.setProperty(prefix + "height", Integer.toString(layout.height()));
        properties.setProperty(prefix + "maximized", Boolean.toString(layout.maximized()));
        layout.dividers().forEach((name, divider) ->
                properties.setProperty(dividerPrefix + name, divider.location() + "/" + divider.splitSize()));
        save();
    }

    /** Language and theme chosen in the Settings dialog (applied at startup). */
    Appearance appearance() {
        return new Appearance(Language.fromCode(properties.getProperty(LANGUAGE)),
                Theme.Mode.fromCode(properties.getProperty(THEME)));
    }

    /**
     * Remembers the language and theme and saves.
     *
     * @throws UncheckedIOException if the file cannot be written
     */
    void setAppearance(Appearance appearance) {
        properties.setProperty(LANGUAGE, appearance.language().code());
        properties.setProperty(THEME, appearance.theme().code());
        save();
    }

    /** Automatic fetch interval chosen in the Settings dialog; defaults for missing or broken values. */
    FetchInterval fetchInterval() {
        String enabled = properties.getProperty(FETCH_ENABLED);
        int minutes = FetchInterval.DEFAULT.minutes();
        try {
            String stored = properties.getProperty(FETCH_MINUTES);
            if (stored != null) {
                minutes = FetchInterval.clamp(Integer.parseInt(stored.trim()));
            }
        } catch (NumberFormatException e) {
            // keep the default
        }
        return new FetchInterval(enabled == null ? FetchInterval.DEFAULT.enabled() : Boolean.parseBoolean(enabled.trim()),
                minutes);
    }

    /** Private key for SSH remotes chosen in the Settings dialog; empty if none (or not a path). */
    Optional<Path> sshKey() {
        return path(SSH_KEY);
    }

    /** Git executable chosen in the Settings dialog; empty for {@code git} from {@code PATH}. */
    Optional<Path> gitExecutable() {
        return path(GIT_EXECUTABLE);
    }

    private Optional<Path> path(String key) {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Path.of(value.strip()));
        } catch (InvalidPathException e) {
            return Optional.empty();
        }
    }

    /** Font of the diff chosen in the Settings dialog; the default for missing or broken values. */
    EditorFont editorFont() {
        String family = properties.getProperty(DIFF_FONT_FAMILY, "");
        int size = 0;
        try {
            String stored = properties.getProperty(DIFF_FONT_SIZE);
            if (stored != null) {
                size = EditorFont.clamp(Integer.parseInt(stored.trim()));
            }
        } catch (NumberFormatException e) {
            // keep the default
        }
        return new EditorFont(family, size);
    }

    /** Everything the Settings dialog edits. */
    Preferences preferences() {
        return new Preferences(appearance(), fetchInterval(), sshKey(), gitExecutable(), editorFont(),
                Boolean.parseBoolean(properties.getProperty(CHECK_UPDATES, "false").trim()), wslGit(),
                textEditor(), authorDisplay());
    }

    /** What stands before the name of a commit author in the history. */
    AuthorDisplay authorDisplay() {
        return AuthorDisplay.fromCode(properties.getProperty(AUTHOR_DISPLAY));
    }

    /** The program text files open in; empty for WinGit's own editor. */
    Optional<Path> textEditor() {
        return path(TEXT_EDITOR);
    }

    /** Whether the Linux git of WSL runs in repositories inside WSL; off if not set. */
    boolean wslGit() {
        return Boolean.parseBoolean(properties.getProperty(WSL_GIT, "false").trim());
    }

    /**
     * Remembers what the Settings dialog edits and saves.
     *
     * @throws UncheckedIOException if the file cannot be written
     */
    void setPreferences(Preferences preferences) {
        properties.setProperty(LANGUAGE, preferences.appearance().language().code());
        properties.setProperty(THEME, preferences.appearance().theme().code());
        properties.setProperty(FETCH_ENABLED, Boolean.toString(preferences.fetch().enabled()));
        properties.setProperty(FETCH_MINUTES, Integer.toString(preferences.fetch().minutes()));
        preferences.sshKey().ifPresentOrElse(key -> properties.setProperty(SSH_KEY, key.toString()),
                () -> properties.remove(SSH_KEY));
        preferences.gitExecutable().ifPresentOrElse(git -> properties.setProperty(GIT_EXECUTABLE, git.toString()),
                () -> properties.remove(GIT_EXECUTABLE));
        EditorFont font = preferences.editorFont();
        if (font.family().isEmpty()) {
            properties.remove(DIFF_FONT_FAMILY);
        } else {
            properties.setProperty(DIFF_FONT_FAMILY, font.family());
        }
        if (font.size() == 0) {
            properties.remove(DIFF_FONT_SIZE);
        } else {
            properties.setProperty(DIFF_FONT_SIZE, Integer.toString(font.size()));
        }
        properties.setProperty(CHECK_UPDATES, Boolean.toString(preferences.checkForUpdates()));
        properties.setProperty(WSL_GIT, Boolean.toString(preferences.wslGit()));
        properties.setProperty(AUTHOR_DISPLAY, preferences.authorDisplay().code());
        preferences.textEditor().ifPresentOrElse(editor -> properties.setProperty(TEXT_EDITOR, editor.toString()),
                () -> properties.remove(TEXT_EDITOR));
        save();
    }

    /** {@code location/splitSize}, or just {@code location} (split size unknown). */
    private static WindowLayout.Divider parseDivider(String value) {
        String[] parts = value.trim().split("/", 2);
        int splitSize = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : 0;
        return new WindowLayout.Divider(Integer.parseInt(parts[0].trim()), splitSize);
    }

    private void save() {
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                properties.store(writer, "WinGit settings");
            }
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot save " + file, e);
        }
    }
}
