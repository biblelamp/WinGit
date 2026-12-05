package cz.wingit.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GitLocksTest {

    @TempDir
    Path dir;

    @Test
    void recognizesLockFilesInsideGitFolders() {
        assertThat(GitLocks.isGitLock(Path.of("/work/repo/.git/index.lock"))).isTrue();
        assertThat(GitLocks.isGitLock(Path.of("/work/repo/.git/refs/heads/main.lock"))).isTrue();
        assertThat(GitLocks.isGitLock(Path.of("/work/repo/.git/worktrees/wt/index.lock"))).isTrue();
        assertThat(GitLocks.isGitLock(Path.of("/work/repo/src/index.lock"))).isFalse();
        assertThat(GitLocks.isGitLock(Path.of("/work/repo/.git/index"))).isFalse();
        assertThat(GitLocks.isGitLock(Path.of("/work/repo/.git/.lock"))).isFalse();
    }

    @Test
    void removesALeftOverLockOnly() throws Exception {
        Path gitDir = Files.createDirectories(dir.resolve("repo/.git"));
        Path lock = Files.createFile(gitDir.resolve("index.lock"));
        Path index = Files.createFile(gitDir.resolve("index"));
        Path workFile = Files.createFile(dir.resolve("repo/data.lock"));

        GitLocks.remove(lock);
        GitLocks.remove(lock); // already gone: fine

        assertThat(lock).doesNotExist();
        assertThatThrownBy(() -> GitLocks.remove(index)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> GitLocks.remove(workFile)).isInstanceOf(IllegalArgumentException.class);
        assertThat(index).exists();
        assertThat(workFile).exists();
    }

    @Test
    void lookingForGitProcessesWorks() {
        GitLocks.gitRunning(); // only must not fail; the answer depends on the computer
    }
}
