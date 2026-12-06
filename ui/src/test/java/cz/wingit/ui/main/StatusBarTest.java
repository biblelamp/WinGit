package cz.wingit.ui.main;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cz.wingit.core.cli.CommandLog;
import cz.wingit.core.cli.GitCli;

class StatusBarTest {

    @TempDir
    Path tempDir;

    @Test
    void showsTheLastCommandTheUserStarted() throws Exception {
        GitCli cli = new GitCli();
        AtomicReference<StatusBar> bar = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> bar.set(new StatusBar(cli.log(), () -> { })));
        assertThat(message(bar)).isEqualTo("Ready");

        cli.runAllowing(tempDir, List.of("rev-parse", "HEAD"), 128);
        assertThat(message(bar)).isEqualTo("git rev-parse HEAD — Error 128");

        // an automatic command (the background fetch) leaves the line as it is
        CommandLog.automatic(() -> cli.run(tempDir, List.of("--version")));
        assertThat(message(bar)).isEqualTo("git rev-parse HEAD — Error 128");

        cli.run(tempDir, List.of("--version"));
        assertThat(message(bar)).startsWith("git --version — OK, ");

        cli.log().clear();
        assertThat(message(bar)).isEqualTo("Ready");
    }

    private static String message(AtomicReference<StatusBar> bar) throws Exception {
        AtomicReference<String> text = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> { }); // deliver the updates posted by the listener
        SwingUtilities.invokeAndWait(() -> text.set(bar.get().message()));
        return text.get();
    }
}
