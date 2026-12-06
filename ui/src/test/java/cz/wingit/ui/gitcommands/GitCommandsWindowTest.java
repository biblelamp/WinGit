package cz.wingit.ui.gitcommands;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import cz.wingit.core.cli.CommandRecord;
import cz.wingit.core.cli.CommandRecord.State;

class GitCommandsWindowTest {

    private static final Path REPO = Path.of("C:", "work", "repo");
    private static final Path OTHER = Path.of("C:", "work", "other");

    @Test
    void listsNewestFirstAndFiltersByRepositoryAndText() throws Exception {
        CommandRecord status = record(1, REPO, "git status", State.SUCCEEDED, 0, "clean");
        CommandRecord push = record(2, REPO, "git push origin main", State.FAILED, 1, "rejected");
        CommandRecord fetch = record(3, OTHER, "git fetch origin", State.SUCCEEDED, 0, "");
        CommandRecord version = record(4, null, "git --version", State.SUCCEEDED, 0, "git version 2.47");

        SwingUtilities.invokeAndWait(() -> {
            CommandsPane pane = new CommandsPane();
            pane.showRecords(List.of(status, push, fetch, version));
            assertThat(pane.shown()).containsExactly(version, fetch, push, status);
            assertThat(pane.onlyRepositoryBox().isEnabled()).isFalse(); // no repository open

            pane.setRepository(Optional.of(REPO));
            assertThat(pane.shown()).containsExactly(push, status);

            pane.filterField().setText("REJECTED"); // the output counts too
            assertThat(pane.shown()).containsExactly(push);

            pane.filterField().setText("nothing like this");
            assertThat(pane.shown()).isEmpty();
            assertThat(pane.placeholder()).isEqualTo("No command matches the filter.");

            pane.filterField().setText("");
            pane.onlyRepositoryBox().doClick();
            assertThat(pane.shown()).hasSize(4);
        });
    }

    @Test
    void selectionStaysOnTheSameCommandWhenNewOnesCome() throws Exception {
        CommandRecord first = record(1, REPO, "git status", State.SUCCEEDED, 0, "");
        CommandRecord running = record(2, REPO, "git fetch", State.RUNNING, -1, "");
        CommandRecord ended = new CommandRecord(2, running.started(), REPO, "git fetch", false, State.SUCCEEDED, 0,
                Duration.ofMillis(1500), "From origin", false);
        CommandRecord newer = record(3, REPO, "git push", State.SUCCEEDED, 0, "");

        SwingUtilities.invokeAndWait(() -> {
            CommandsPane pane = new CommandsPane();
            pane.showRecords(List.of(first, running));
            pane.selectNewest();
            assertThat(pane.selected()).contains(running);

            pane.showRecords(List.of(first, ended, newer));

            assertThat(pane.selected()).contains(ended);
        });
    }

    @Test
    void selectingACommandShowsItAlsoWhenTheFilterHidesIt() throws Exception {
        CommandRecord here = record(1, REPO, "git status", State.SUCCEEDED, 0, "");
        CommandRecord elsewhere = record(2, OTHER, "git push", State.FAILED, 1, "rejected");

        SwingUtilities.invokeAndWait(() -> {
            CommandsPane pane = new CommandsPane();
            pane.showRecords(List.of(here, elsewhere));
            pane.setRepository(Optional.of(REPO));
            pane.filterField().setText("status");
            assertThat(pane.shown()).containsExactly(here);

            pane.select(2);

            assertThat(pane.selected()).contains(elsewhere);
            assertThat(pane.filterField().getText()).isEmpty();
            assertThat(pane.onlyRepositoryBox().isSelected()).isFalse();
            pane.select(99); // not in the log: nothing changes
            assertThat(pane.selected()).contains(elsewhere);
        });
    }

    @Test
    void reportListsTheCommandsOldestFirstWithTheirOutput() {
        CommandRecord status = record(1, REPO, "git status", State.SUCCEEDED, 0, "");
        CommandRecord push = record(2, REPO, "git push", State.FAILED, 1, "! [rejected]\nhint: pull first");

        String report = GitCommandsWindow.report(List.of(push, status));

        assertThat(report).startsWith("git status\nFolder: " + REPO)
                .contains("\n\ngit push\nFolder: " + REPO)
                .contains("Exit code: 1")
                .endsWith("! [rejected]\nhint: pull first\n");
    }

    @Test
    void texts() throws Exception {
        CommandRecord failed = record(1, REPO, "git push", State.FAILED, 128, "");
        CommandRecord hidden = new CommandRecord(2, Instant.EPOCH, REPO, "git credential fill", false,
                State.SUCCEEDED, 0, Duration.ofMillis(45), "", true);
        CommandRecord automatic = new CommandRecord(3, Instant.EPOCH, REPO, "git fetch", true, State.RUNNING, -1,
                null, "", false);

        assertThat(GitCommandsText.result(failed)).isEqualTo("Error 128");
        assertThat(GitCommandsText.took(Duration.ofMillis(45))).isEqualTo("45 ms");
        assertThat(GitCommandsText.took(Duration.ofMillis(1440))).isEqualTo("1.4 s");
        assertThat(GitCommandsText.took(null)).isEmpty();
        assertThat(GitCommandsText.command(automatic)).isEqualTo("git fetch  (automatic)");
        assertThat(GitCommandsText.status(automatic)).isEqualTo("Running: git fetch");
        assertThat(GitCommandsText.status(hidden)).isEqualTo("git credential fill — OK, 45 ms");
        assertThat(GitCommandsText.status(failed)).isEqualTo("git push — Error 128");
        assertThat(GitCommandsWindow.outputText(hidden)).isEqualTo("(Not kept: it may contain a password.)");
        assertThat(GitCommandsWindow.outputText(failed)).isEqualTo("(Git printed nothing)");
        assertThat(GitCommandsWindow.infoText(failed)).startsWith("Folder: " + REPO).contains("Exit code: 128");
        assertThat(GitCommandsWindow.infoText(automatic)).contains("Running…");
    }

    private static CommandRecord record(long id, Path workDir, String command, State state, int exitCode,
                                        String output) {
        return new CommandRecord(id, Instant.ofEpochSecond(1_000 + id), workDir, command, false, state, exitCode,
                state == State.RUNNING ? null : Duration.ofMillis(200), output, false);
    }
}
