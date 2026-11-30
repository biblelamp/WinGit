package cz.wingit.core.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cz.wingit.core.DefaultGitService;
import cz.wingit.core.GitException;
import cz.wingit.core.GitService;

class GitExecutableTest {

    @TempDir
    Path tempDir;

    @Test
    void findsTheFirstGitOnPath() throws Exception {
        Path empty = Files.createDirectories(tempDir.resolve("empty"));
        Path first = Files.createDirectories(tempDir.resolve("first"));
        Path second = Files.createDirectories(tempDir.resolve("second"));
        Files.createFile(first.resolve("git"));
        Files.createFile(second.resolve("git"));
        String path = String.join(File.pathSeparator, empty.toString(), "", first.toString(), second.toString());

        assertThat(GitExecutable.findOnPath(path, null)).hasValue(first.resolve("git"));
        assertThat(GitExecutable.findOnPath(empty.toString(), null)).isEmpty();
        assertThat(GitExecutable.findOnPath(null, null)).isEmpty();
    }

    @Test
    void usesTheWindowsExtensions() throws Exception {
        Path cmd = Files.createDirectories(tempDir.resolve("cmd"));
        Files.createFile(cmd.resolve("git.exe"));
        Files.createDirectories(cmd.resolve("git")); // a folder named git is not the program

        assertThat(GitExecutable.findOnPath(cmd.toString(), ".COM;.EXE;.BAT")).hasValue(cmd.resolve("git.exe"));
        assertThat(GitExecutable.findOnPath(cmd.toString(), ".CMD")).isEmpty();
    }

    @Test
    void versionOfACandidateDoesNotSwitchToIt() throws Exception {
        GitService git = new DefaultGitService(new GitCli());
        String version = git.gitVersion(Optional.empty());
        assertThat(version).isNotBlank().isEqualTo(git.gitVersion());

        Path notGit = Files.writeString(tempDir.resolve("not-git.txt"), "hello");
        assertThatThrownBy(() -> git.gitVersion(Optional.of(notGit))).isInstanceOf(GitException.class);
        assertThat(git.gitVersion()).isEqualTo(version);
    }

    @Test
    void switchesTheExecutable() {
        GitService git = new DefaultGitService(new GitCli());
        git.setGitExecutable(Optional.of(tempDir.resolve("missing").resolve("git.exe")));
        assertThatThrownBy(git::gitVersion).isInstanceOf(GitException.class);

        git.setGitExecutable(Optional.empty());
        assertThat(git.gitVersion()).isNotBlank();
    }
}
