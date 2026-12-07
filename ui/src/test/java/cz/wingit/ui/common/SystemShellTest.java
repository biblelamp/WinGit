package cz.wingit.ui.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SystemShellTest {

    @Test
    void wslFolderOpensAShellOfItsDistro() {
        assertThat(SystemShell.wslTerminal("\\\\wsl.localhost\\Ubuntu\\home\\me\\my repo"))
                .contains(java.util.List.of(cz.wingit.core.cli.WindowsPrograms.system32("cmd.exe"), "/c", "start",
                        cz.wingit.core.cli.WindowsPrograms.system32("wsl.exe"), "-d", "Ubuntu",
                        "--cd", "/home/me/my repo"));
        assertThat(SystemShell.wslTerminal("C:\\repo")).isEmpty();
        // cmd.exe would read these characters: the usual terminal opens instead
        assertThat(SystemShell.wslTerminal("\\\\wsl$\\Ubuntu\\home\\a&b")).isEmpty();
        assertThat(SystemShell.wslTerminal("\\\\wsl$\\Ubuntu\\home\\100%")).isEmpty();
    }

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

    @Test
    void filesTheSystemWouldRunAreRecognized() {
        String pathExt = ".COM;.EXE;.BAT;.CMD;.VBS;.JS;.WSF;.MSC;.TOOL";

        assertThat(SystemShell.isRunnable("setup.cmd", null)).isTrue();
        assertThat(SystemShell.isRunnable("Setup.CMD", null)).isTrue();
        assertThat(SystemShell.isRunnable("setup.cmd. ", null)).isTrue();
        assertThat(SystemShell.isRunnable("installer.exe", null)).isTrue();
        assertThat(SystemShell.isRunnable("link.lnk", null)).isTrue();
        assertThat(SystemShell.isRunnable("build.ps1", null)).isTrue();
        assertThat(SystemShell.isRunnable("x.tool", pathExt)).isTrue();

        assertThat(SystemShell.isRunnable("x.tool", null)).isFalse();
        assertThat(SystemShell.isRunnable("Main.java", pathExt)).isFalse();
        assertThat(SystemShell.isRunnable("README.md", pathExt)).isFalse();
        assertThat(SystemShell.isRunnable("Makefile", pathExt)).isFalse();
        assertThat(SystemShell.isRunnable("cmd.txt", pathExt)).isFalse();
    }

    @Test
    void chosenProgramGetsTheFileAsAnArgument() {
        Path file = tempDir.resolve("setup.cmd");
        Path program = tempDir.resolve("notepad++.exe");

        assertThat(SystemShell.programCommand(program, file, "Windows 11"))
                .containsExactly(program.toString(), file.toString());
        Path bundle = Path.of("/Applications/TextEdit.app");
        assertThat(SystemShell.programCommand(bundle, file, "Mac OS X"))
                .containsExactly("open", "-a", bundle.toString(), file.toString());
    }
}
