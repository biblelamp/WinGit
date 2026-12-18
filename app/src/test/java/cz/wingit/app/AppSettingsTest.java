package cz.wingit.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cz.wingit.ui.EditorFont;
import cz.wingit.ui.Language;
import cz.wingit.ui.Theme;
import cz.wingit.ui.common.WindowLayout;
import cz.wingit.ui.history.AuthorDisplay;
import cz.wingit.ui.settings.Appearance;
import cz.wingit.ui.settings.FetchInterval;
import cz.wingit.ui.settings.Preferences;

class AppSettingsTest {

    @TempDir
    Path tempDir;

    @Test
    void missingFileGivesNoLastRepository() {
        assertThat(AppSettings.load(tempDir.resolve("settings.properties")).lastOpenedRepository()).isEmpty();
    }

    @Test
    void lastOpenedRepositoryIsPersisted() {
        Path file = tempDir.resolve("data/settings.properties");
        Path repo = tempDir.resolve("Projekty/čeština repo");

        AppSettings.load(file).setLastOpenedRepository(Optional.of(repo));
        assertThat(AppSettings.load(file).lastOpenedRepository()).contains(repo);

        AppSettings.load(file).setLastOpenedRepository(Optional.empty());
        assertThat(AppSettings.load(file).lastOpenedRepository()).isEmpty();
    }

    @Test
    void lastSelectedFileIsPersisted() {
        Path file = tempDir.resolve("settings.properties");
        assertThat(AppSettings.load(file).lastSelectedFile()).isEmpty();

        AppSettings.load(file).setLastSelectedFile(Optional.of("ui/src/čeština [1].java"));
        assertThat(AppSettings.load(file).lastSelectedFile()).contains("ui/src/čeština [1].java");

        AppSettings.load(file).setLastSelectedFile(Optional.empty());
        assertThat(AppSettings.load(file).lastSelectedFile()).isEmpty();
    }

    @Test
    void windowLayoutIsPersisted() {
        Path file = tempDir.resolve("settings.properties");
        assertThat(AppSettings.load(file).windowLayout()).isEmpty();

        WindowLayout maximized = new WindowLayout(-1500, 20, 1200, 800, true,
                Map.of("main", new WindowLayout.Divider(300, 1180), "left", new WindowLayout.Divider(410, 690)));
        AppSettings.load(file).setWindowLayout(maximized);
        assertThat(AppSettings.load(file).windowLayout()).contains(maximized);

        // A later save replaces the dividers instead of merging stale ones.
        WindowLayout normal = new WindowLayout(10, 20, 900, 700, false,
                Map.of("main", new WindowLayout.Divider(250, 880)));
        AppSettings.load(file).setWindowLayout(normal);
        assertThat(AppSettings.load(file).windowLayout()).contains(normal);
    }

    @Test
    void logWindowLayoutIsPersistedApartFromTheMainWindow() {
        Path file = tempDir.resolve("settings.properties");
        assertThat(AppSettings.load(file).logWindowLayout()).isEmpty();

        WindowLayout main = new WindowLayout(10, 20, 900, 700, false,
                Map.of("main", new WindowLayout.Divider(250, 880)));
        WindowLayout log = new WindowLayout(50, 60, 1300, 850, true,
                Map.of("main", new WindowLayout.Divider(420, 830), "commit", new WindowLayout.Divider(150, 400)));
        AppSettings.load(file).setWindowLayout(main);
        AppSettings.load(file).setLogWindowLayout(log);
        assertThat(AppSettings.load(file).windowLayout()).contains(main);
        assertThat(AppSettings.load(file).logWindowLayout()).contains(log);

        // saving one window's dividers leaves the other's alone
        WindowLayout mainAgain = new WindowLayout(10, 20, 900, 700, false,
                Map.of("left", new WindowLayout.Divider(300, 690)));
        AppSettings.load(file).setWindowLayout(mainAgain);
        assertThat(AppSettings.load(file).logWindowLayout()).contains(log);
        assertThat(AppSettings.load(file).windowLayout()).contains(mainAgain);
    }

    @Test
    void appearanceIsPersisted() {
        Path file = tempDir.resolve("settings.properties");
        assertThat(AppSettings.load(file).appearance()).isEqualTo(Appearance.DEFAULT);

        Appearance chosen = new Appearance(Language.CZECH, Theme.Mode.DARK);
        AppSettings.load(file).setAppearance(chosen);
        assertThat(AppSettings.load(file).appearance()).isEqualTo(chosen);
    }

    @Test
    void fetchIntervalIsPersistedWithTheAppearance() throws Exception {
        Path file = tempDir.resolve("settings.properties");
        assertThat(AppSettings.load(file).preferences()).isEqualTo(Preferences.DEFAULT);

        Preferences chosen = new Preferences(new Appearance(Language.CZECH, Theme.Mode.DARK),
                new FetchInterval(false, 25), Optional.empty());
        AppSettings.load(file).setPreferences(chosen);
        assertThat(AppSettings.load(file).preferences()).isEqualTo(chosen);

        Files.writeString(file, "fetch.auto=true\nfetch.intervalMinutes=99999\n", StandardCharsets.UTF_8);
        assertThat(AppSettings.load(file).fetchInterval()).isEqualTo(new FetchInterval(true, FetchInterval.MAX_MINUTES));
        Files.writeString(file, "fetch.intervalMinutes=often\n", StandardCharsets.UTF_8);
        assertThat(AppSettings.load(file).fetchInterval()).isEqualTo(FetchInterval.DEFAULT);
    }

    @Test
    void sshKeyIsPersistedAndRemovedWithThePreferences() throws Exception {
        Path file = tempDir.resolve("settings.properties");
        Path key = tempDir.resolve("keys").resolve("id_work");
        Preferences withKey = new Preferences(Appearance.DEFAULT, FetchInterval.DEFAULT, Optional.of(key));

        AppSettings.load(file).setPreferences(withKey);
        assertThat(AppSettings.load(file).sshKey()).hasValue(key);
        assertThat(AppSettings.load(file).preferences()).isEqualTo(withKey);

        AppSettings.load(file).setPreferences(Preferences.DEFAULT);
        assertThat(AppSettings.load(file).sshKey()).isEmpty();
        assertThat(Files.readString(file, StandardCharsets.UTF_8)).doesNotContain("ssh.key");
    }

    @Test
    void diffFontIsPersistedAndRemovedWithThePreferences() throws Exception {
        Path file = tempDir.resolve("settings.properties");
        Preferences withFont = Preferences.DEFAULT.withEditorFont(new EditorFont("Courier New", 16));

        AppSettings.load(file).setPreferences(withFont);
        assertThat(AppSettings.load(file).editorFont()).isEqualTo(new EditorFont("Courier New", 16));
        assertThat(AppSettings.load(file).preferences()).isEqualTo(withFont);

        AppSettings.load(file).setPreferences(Preferences.DEFAULT);
        assertThat(AppSettings.load(file).editorFont()).isEqualTo(EditorFont.DEFAULT);
        assertThat(Files.readString(file, StandardCharsets.UTF_8)).doesNotContain("diff.font");

        Files.writeString(file, "diff.font.size=500\n", StandardCharsets.UTF_8);
        assertThat(AppSettings.load(file).editorFont().size()).isEqualTo(EditorFont.MAX_SIZE);
        Files.writeString(file, "diff.font.size=big\n", StandardCharsets.UTF_8);
        assertThat(AppSettings.load(file).editorFont()).isEqualTo(EditorFont.DEFAULT);
    }

    @Test
    void updateCheckAtStartIsOffUntilChosen() throws Exception {
        Path file = tempDir.resolve("settings.properties");
        assertThat(AppSettings.load(file).preferences().checkForUpdates()).isFalse();

        AppSettings.load(file).setPreferences(Preferences.DEFAULT.withCheckForUpdates(true));
        assertThat(AppSettings.load(file).preferences()).isEqualTo(Preferences.DEFAULT.withCheckForUpdates(true));

        AppSettings.load(file).setPreferences(Preferences.DEFAULT);
        assertThat(AppSettings.load(file).preferences().checkForUpdates()).isFalse();
    }

    @Test
    void authorsAreShownByNameOnlyUntilChosenOtherwise() throws Exception {
        Path file = tempDir.resolve("settings.properties");
        assertThat(AppSettings.load(file).authorDisplay()).isEqualTo(AuthorDisplay.NAME_ONLY);

        for (AuthorDisplay display : AuthorDisplay.values()) {
            Preferences chosen = Preferences.DEFAULT.withAuthorDisplay(display);
            AppSettings.load(file).setPreferences(chosen);
            assertThat(AppSettings.load(file).preferences()).isEqualTo(chosen);
        }

        Files.writeString(file, "history.authors=unknown\n", StandardCharsets.UTF_8);
        assertThat(AppSettings.load(file).authorDisplay()).isEqualTo(AuthorDisplay.NAME_ONLY);
    }

    @Test
    void gitExecutableIsPersistedAndRemovedWithThePreferences() throws Exception {
        Path file = tempDir.resolve("settings.properties");
        Path gitExe = tempDir.resolve("Git").resolve("cmd").resolve("git.exe");
        Preferences withGit = new Preferences(Appearance.DEFAULT, FetchInterval.DEFAULT, Optional.empty(),
                Optional.of(gitExe));

        AppSettings.load(file).setPreferences(withGit);
        assertThat(AppSettings.load(file).gitExecutable()).hasValue(gitExe);
        assertThat(AppSettings.load(file).preferences()).isEqualTo(withGit);

        AppSettings.load(file).setPreferences(Preferences.DEFAULT);
        assertThat(AppSettings.load(file).gitExecutable()).isEmpty();
        assertThat(Files.readString(file, StandardCharsets.UTF_8)).doesNotContain("git.executable");
    }

    @Test
    void wslGitIsOffByDefaultAndPersisted() throws Exception {
        Path file = tempDir.resolve("settings.properties");
        assertThat(AppSettings.load(file).preferences().wslGit()).isFalse();

        Preferences withWsl = Preferences.DEFAULT.withWslGit(true);
        AppSettings.load(file).setPreferences(withWsl);
        assertThat(AppSettings.load(file).wslGit()).isTrue();
        assertThat(AppSettings.load(file).preferences()).isEqualTo(withWsl);
    }

    @Test
    void textEditorIsTheBuiltInOneByDefaultAndPersisted() throws Exception {
        Path file = tempDir.resolve("settings.properties");
        assertThat(AppSettings.load(file).preferences().textEditor()).isEmpty();

        Path program = tempDir.resolve("Editor App/editor.exe");
        Preferences withProgram = Preferences.DEFAULT.withTextEditor(Optional.of(program));
        AppSettings.load(file).setPreferences(withProgram);
        assertThat(AppSettings.load(file).textEditor()).contains(program);
        assertThat(AppSettings.load(file).preferences()).isEqualTo(withProgram);

        AppSettings.load(file).setPreferences(Preferences.DEFAULT);
        assertThat(AppSettings.load(file).textEditor()).isEmpty();
    }

    @Test
    void systemThemeIsStoredAsItsCode() throws Exception {
        Path file = tempDir.resolve("settings.properties");
        Appearance chosen = new Appearance(Language.ENGLISH, Theme.Mode.SYSTEM);

        AppSettings.load(file).setAppearance(chosen);

        assertThat(Files.readString(file, StandardCharsets.UTF_8)).contains("ui.theme=system");
        assertThat(AppSettings.load(file).appearance()).isEqualTo(chosen);
    }

    @Test
    void unknownAppearanceValuesGiveDefaults() throws Exception {
        Path file = tempDir.resolve("settings.properties");
        Files.writeString(file, "ui.language=klingon\nui.theme=purple\n", StandardCharsets.UTF_8);

        assertThat(AppSettings.load(file).appearance()).isEqualTo(Appearance.DEFAULT);
    }

    @Test
    void brokenWindowLayoutIsIgnored() throws Exception {
        Path file = tempDir.resolve("settings.properties");
        Files.writeString(file, "window.x=10\nwindow.y=abc\nwindow.width=900\nwindow.height=700\n",
                StandardCharsets.UTF_8);

        assertThat(AppSettings.load(file).windowLayout()).isEmpty();
    }

    @Test
    void corruptFileFallsBackToDefaults() throws Exception {
        Path file = tempDir.resolve("settings.properties");
        Files.writeString(file, "lastOpenedRepository=\\u12", StandardCharsets.UTF_8); // malformed escape

        assertThat(AppSettings.load(file).lastOpenedRepository()).isEmpty();
    }
}
