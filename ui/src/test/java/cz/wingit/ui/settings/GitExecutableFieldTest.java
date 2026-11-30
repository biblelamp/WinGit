package cz.wingit.ui.settings;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cz.wingit.core.DefaultGitService;
import cz.wingit.core.cli.GitCli;
import cz.wingit.core.cli.GitExecutable;
import cz.wingit.ui.Messages;
import cz.wingit.ui.Theme;

class GitExecutableFieldTest {

    @TempDir
    Path tempDir;

    @BeforeAll
    static void installTheme() {
        Theme.install(Theme.Mode.LIGHT);
    }

    @Test
    void emptyFieldUsesGitFromPathAndShowsItsVersion() throws Exception {
        GitExecutableField field = create(Optional.empty());
        GitExecutableField.State state = waitForCheck(field);

        assertThat(state).isEqualTo(GitExecutableField.State.OK); // the build needs Git on PATH
        Path onPath = GitExecutable.findOnPath().orElseThrow();
        assertThat(onEdt(() -> field.textField().getText())).isEqualTo(onPath.toString()); // shown, ...
        assertThat(onEdt(field::executable)).isEmpty(); // ... but still means "git from PATH"
        assertThat(onEdt(field::statusText)).isEqualTo(Messages.format("settings.gitExe.versionOnPath",
                new DefaultGitService(new GitCli()).gitVersion()));
        assertThat(onEdt(field::acceptable)).isTrue();
    }

    @Test
    void fileThatIsNotGitCannotBeChosen() throws Exception {
        Path notGit = Files.writeString(tempDir.resolve("not-git.txt"), "hello");
        GitExecutableField field = create(Optional.of(notGit));

        assertThat(waitForCheck(field)).isEqualTo(GitExecutableField.State.INVALID);
        assertThat(onEdt(field::statusText)).isEqualTo(Messages.get("settings.gitExe.notGit"));
        assertThat(onEdt(field::acceptable)).isFalse();
    }

    @Test
    void missingFileCannotBeChosen() throws Exception {
        GitExecutableField field = create(Optional.of(tempDir.resolve("nowhere").resolve("git.exe")));

        assertThat(waitForCheck(field)).isEqualTo(GitExecutableField.State.INVALID);
        assertThat(onEdt(field::statusText)).isEqualTo(Messages.get("settings.gitExe.missing"));
        assertThat(onEdt(field::acceptable)).isFalse();
    }

    private static GitExecutableField create(Optional<Path> executable) throws Exception {
        AtomicReference<GitExecutableField> field = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            GitExecutableField created = new GitExecutableField(new DefaultGitService(new GitCli()), () -> { });
            created.setExecutable(executable);
            field.set(created);
        });
        return field.get();
    }

    private static GitExecutableField.State waitForCheck(GitExecutableField field) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        GitExecutableField.State state = onEdt(field::state);
        while (state == GitExecutableField.State.CHECKING && System.nanoTime() < deadline) {
            Thread.sleep(50);
            state = onEdt(field::state);
        }
        return state;
    }

    private static <T> T onEdt(java.util.function.Supplier<T> read) throws Exception {
        AtomicReference<T> value = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> value.set(read.get()));
        return value.get();
    }
}
