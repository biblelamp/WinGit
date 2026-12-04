package cz.wingit.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** Parts of {@link DefaultGitService} for Git in WSL that need no WSL. */
class WslServiceTest {

    @Test
    void localWindowsPathsBecomeLinuxPathsForAClone() {
        assertThat(DefaultGitService.wslCloneSource("C:\\work\\repo", "Ubuntu")).isEqualTo("/mnt/c/work/repo");
        assertThat(DefaultGitService.wslCloneSource("d:/work/repo", "Ubuntu")).isEqualTo("/mnt/d/work/repo");
        assertThat(DefaultGitService.wslCloneSource("file:///C:/work/repo", "Ubuntu")).isEqualTo("/mnt/c/work/repo");
        assertThat(DefaultGitService.wslCloneSource("\\\\wsl.localhost\\Ubuntu\\home\\me\\repo", "Ubuntu"))
                .isEqualTo("/home/me/repo");
    }

    @Test
    void urlsStayAsTheyAre() {
        for (String url : new String[] {"https://example.invalid/repo.git", "git@example.invalid:me/repo.git",
            "ssh://git@example.invalid/repo", "/home/me/repo", "../repo", "file:///home/me/repo"}) {
            assertThat(DefaultGitService.wslCloneSource(url, "Ubuntu")).isEqualTo(url);
        }
    }

    @Test
    void pathsThatLinuxGitCannotOpenAreRefused() {
        assertThatThrownBy(() -> DefaultGitService.wslCloneSource("\\\\server\\share\\repo", "Ubuntu"))
                .isInstanceOf(GitException.class).hasMessageContaining("cannot open");
        assertThatThrownBy(() -> DefaultGitService.wslCloneSource("\\\\wsl$\\Debian\\repo", "Ubuntu"))
                .isInstanceOf(GitException.class);
    }

    @Test
    void branchRebaseWinsOverPullRebase() {
        assertThat(new DefaultGitService.PullConfig(null, null).configured()).isFalse();
        assertThat(new DefaultGitService.PullConfig(null, null).rebases()).isFalse();
        assertThat(new DefaultGitService.PullConfig(null, "true").rebases()).isTrue();
        assertThat(new DefaultGitService.PullConfig("false", "true").rebases()).isFalse();
        assertThat(new DefaultGitService.PullConfig("merges", null).rebases()).isTrue();
        assertThat(new DefaultGitService.PullConfig(null, "false").configured()).isTrue();
    }
}
