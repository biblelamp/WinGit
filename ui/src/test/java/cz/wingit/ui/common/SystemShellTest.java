package cz.wingit.ui.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SystemShellTest {

    @TempDir
    Path tempDir;

    @Test
    void findsGitBashOfAGitForWindowsInstallation() throws Exception {
        Path git = tempDir.resolve("Git");
        Files.createDirectories(git.resolve("cmd"));
        Files.createDirectories(git.resolve("mingw64/bin"));
        Files.createFile(git.resolve("git-bash.exe"));

        assertThat(SystemShell.gitBashFor(git.resolve("cmd/git.exe"))).contains(git.resolve("git-bash.exe"));
        assertThat(SystemShell.gitBashFor(git.resolve("mingw64/bin/git.exe"))).contains(git.resolve("git-bash.exe"));
        assertThat(SystemShell.gitBashFor(tempDir.resolve("MinGit/cmd/git.exe"))).isEmpty();
    }

    @Test
    void findsAProgramOnThePath() throws Exception {
        Path empty = Files.createDirectory(tempDir.resolve("empty"));
        Path bin = Files.createDirectory(tempDir.resolve("bin"));
        Files.createFile(bin.resolve("tool.exe"));
        String path = String.join(File.pathSeparator, empty.toString(), "", "\"" + bin + "\"");

        assertThat(SystemShell.findOnPath("tool.exe", path)).contains(bin.resolve("tool.exe"));
        assertThat(SystemShell.findOnPath("other.exe", path)).isEmpty();
        assertThat(SystemShell.findOnPath("tool.exe", null)).isEmpty();
    }
}
