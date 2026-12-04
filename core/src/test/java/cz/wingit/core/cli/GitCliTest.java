package cz.wingit.core.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cz.wingit.core.GitCommandException;
import cz.wingit.core.GitException;

class GitCliTest {

    @TempDir
    Path tempDir;

    @Test
    void runsGit() {
        GitResult result = new GitCli().run(tempDir, List.of("--version"));

        assertThat(result.exitCode()).isZero();
        assertThat(result.stdout()).startsWith("git version");
    }

    @Test
    void nonZeroExitBecomesTypedException() {
        assertThatThrownBy(() -> new GitCli().run(tempDir, List.of("rev-parse", "HEAD")))
                .isInstanceOfSatisfying(GitCommandException.class, e -> {
                    assertThat(e.exitCode()).isEqualTo(128);
                    assertThat(e.command()).isEqualTo("git rev-parse HEAD");
                    assertThat(e.stderr()).contains("not a git repository");
                });
    }

    @Test
    void missingExecutableIsReported() {
        assertThatThrownBy(() -> new GitCli("wingit-no-such-git").run(tempDir, List.of("--version")))
                .isExactlyInstanceOf(GitException.class)
                .hasMessageContaining("Cannot start Git");
    }

    @Test
    void windowsGitRunsInTheWorkTree() {
        Path workTree = Path.of("repo");
        GitCli.Invocation invocation = GitCli.invocation("git", Optional.empty(), workTree, List.of("status"),
                Map.of("GIT_EDITOR", "true"), null, Path.of("home"));

        assertThat(invocation.command())
                .containsExactly("git", "-c", "core.quotepath=false", "-c", "core.longpaths=true", "status");
        assertThat(invocation.directory()).isEqualTo(workTree);
        assertThat(invocation.environment()).containsEntry("GIT_TERMINAL_PROMPT", "0")
                .containsEntry("LC_MESSAGES", "C").containsEntry("GIT_EDITOR", "true")
                .doesNotContainKeys("WSLENV", "WSL_UTF8");
    }

    @Test
    void wslWorkTreeRunsLinuxGitThroughWslExe() {
        Path home = Path.of("home");
        GitCli.Invocation invocation = GitCli.invocation("C:\\Git\\cmd\\git.exe",
                Optional.of(new WslPath("Ubuntu", "/home/me/my repo")), Path.of("ignored"),
                List.of("commit", "--file=-"), Map.of("GIT_ASKPASS", "C:\\Temp\\a.sh",
                        "WINGIT_ASKPASS_PASSWORD", "secret", "GIT_AUTHOR_DATE", "@1 +0000"),
                null, home);

        assertThat(invocation.command()).containsExactly(GitCli.WSL_EXECUTABLE, "-d", "Ubuntu", "--cd", "/home/me/my repo",
                "--exec", "git", "-c", "core.quotepath=false", "-c", "core.longpaths=true", "commit", "--file=-");
        assertThat(invocation.directory()).isEqualTo(home); // never a UNC folder
        assertThat(invocation.environment())
                .containsEntry("WSLENV", "GIT_ASKPASS/p:GIT_AUTHOR_DATE:GIT_TERMINAL_PROMPT:LC_MESSAGES:"
                        + "WINGIT_ASKPASS_PASSWORD")
                .containsEntry("WSL_UTF8", "1")
                .containsEntry("GIT_ASKPASS", "C:\\Temp\\a.sh");
    }

    @Test
    void defaultDistroAndHomeFolderWhenNotGiven() {
        GitCli.Invocation invocation = GitCli.invocation("git", Optional.of(new WslPath(null, null)),
                Path.of("home"), List.of("--version"), Map.of(), null, Path.of("home"));

        assertThat(invocation.command()).containsExactly(GitCli.WSL_EXECUTABLE, "--cd", "~", "--exec", "git",
                "-c", "core.quotepath=false", "-c", "core.longpaths=true", "--version");
    }

    @Test
    void wslEnvKeepsInheritedEntries() {
        assertThat(GitCli.wslEnv(Set.of("LC_MESSAGES", "GIT_ASKPASS", "USERPROFILE"), "USERPROFILE/up:FOO"))
                .isEqualTo("USERPROFILE/up:FOO:GIT_ASKPASS/p:LC_MESSAGES");
        assertThat(GitCli.wslEnv(Set.of("GIT_EDITOR"), "")).isEqualTo("GIT_EDITOR");
        assertThat(GitCli.wslEnv(Set.of("GIT_EDITOR"), "GIT_EDITOR")).isEqualTo("GIT_EDITOR");
    }

    @Test
    void wslLocationOnlyWhenEnabled() {
        GitCli cli = new GitCli();
        Path workTree = Path.of("\\\\wsl.localhost\\Ubuntu\\home\\me");

        assertThat(cli.wslLocation(workTree)).isEmpty();
        cli.setWslGit(true);
        assertThat(cli.wslLocation(workTree)).contains(new WslPath("Ubuntu", "/home/me"));
        assertThat(cli.wslLocation(tempDir)).isEmpty();
    }

    @Test
    void wslIsStartedByItsFullPath() {
        assertThat(GitCli.WSL_EXECUTABLE).endsWith("\\System32\\wsl.exe");
    }

    @Test
    void distributionNamesAreReadInUtf8AndUtf16() {
        assertThat(GitCli.parseDistributions("Ubuntu\r\nDebian\r\n\r\n")).containsExactly("Ubuntu", "Debian");
        // UTF-16LE output read as single bytes: a NUL after each character and a byte order mark
        assertThat(GitCli.parseDistributions("\uFEFFU\0b\0u\0n\0t\0u\0\r\0\n\0")).containsExactly("Ubuntu");
        assertThat(GitCli.parseDistributions("")).isEmpty();
    }
}
