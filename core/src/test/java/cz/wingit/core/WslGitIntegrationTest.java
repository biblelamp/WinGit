package cz.wingit.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assumptions.assumeThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import cz.wingit.core.cli.GitCli;
import cz.wingit.core.merge.MergeResult;
import cz.wingit.core.merge.MergeState;
import cz.wingit.core.remote.AskPass;
import cz.wingit.core.remote.Credentials;

/**
 * The Linux {@code git} of the default WSL distribution, run by WinGit on Windows for a repository opened as
 * {@code \\wsl.localhost\<distro>\tmp\...}. Skipped without WSL or without Git in the distribution. The test
 * makes its own folder with {@code mktemp -d} in the distribution and removes it at the end.
 */
@EnabledOnOs(OS.WINDOWS)
class WslGitIntegrationTest {

    private String linuxDir;
    private Path root;
    private DefaultGitService git;

    @BeforeEach
    void createFolderInWsl() throws Exception {
        String out = wsl("sh", "-c", "command -v git >/dev/null && echo \"$WSL_DISTRO_NAME\" && mktemp -d");
        List<String> lines = out == null ? List.of() : out.lines().toList();
        assumeThat(lines).as("WSL with git").hasSize(2);
        linuxDir = lines.get(1).strip();
        root = Path.of("\\\\wsl.localhost\\" + lines.get(0).strip() + linuxDir.replace('/', '\\'));
        GitCli cli = new GitCli();
        cli.setWslGit(true);
        git = new DefaultGitService(cli);
    }

    @AfterEach
    void removeFolder() throws Exception {
        if (linuxDir != null && linuxDir.startsWith("/tmp/")) {
            wsl("rm", "-rf", "--", linuxDir);
        }
    }

    @Test
    void commitsBranchesMergesAndClonesWithLinuxGit() throws Exception {
        Path repo = root.resolve("repo");
        Files.createDirectories(repo);
        git.init(repo);
        git.setRepositoryIdentity(repo, "WSL Test", "wsl@example.invalid");
        Files.writeString(repo.resolve("a.txt"), "one\n", StandardCharsets.UTF_8);
        Files.writeString(repo.resolve("run ě.sh"), "#!/bin/sh\necho hi\n", StandardCharsets.UTF_8);
        wsl("chmod", "+x", "--", linuxDir + "/repo/run ě.sh");

        git.commit(repo, git.status(repo).changes(), "first", null);
        assertThat(git.status(repo).changes()).as("JGit status after a Linux commit").isEmpty();
        String main = git.currentBranch(repo).orElseThrow();

        git.createBranch(repo, "feature", git.recentCommits(repo, 1).get(0).id(), true);
        Files.writeString(repo.resolve("a.txt"), "feature\n", StandardCharsets.UTF_8);
        git.commit(repo, git.status(repo).changes(), "on feature", null);
        git.switchBranch(repo, main);
        Files.writeString(repo.resolve("a.txt"), "main\n", StandardCharsets.UTF_8);
        git.commit(repo, git.status(repo).changes(), "on main", null);

        MergeResult merge = git.merge(repo, "feature", false);
        assertThat(merge.conflicts()).containsExactly("a.txt");
        Files.writeString(repo.resolve("a.txt"), "both\n", StandardCharsets.UTF_8);
        git.stage(repo, git.status(repo).changes());
        git.commit(repo, git.status(repo).changes(), "merge feature", null); // a merge ends with a commit

        assertThat(git.status(repo).changes()).isEmpty();
        assertThat(git.recentCommits(repo, 1).get(0).parents()).hasSize(2);

        Path copy = root.resolve("copy ž");
        git.clone(linuxDir + "/repo", copy, null);
        assertThat(git.isWorkTree(copy)).isTrue();
        assertThat(Files.readString(copy.resolve("a.txt"))).isEqualTo("both\n");

        // a pull with rebase that stops on a conflict, then continues without an editor
        git.setRepositoryIdentity(copy, "WSL Test", "wsl@example.invalid");
        Files.writeString(repo.resolve("a.txt"), "upstream\n", StandardCharsets.UTF_8);
        git.commit(repo, git.status(repo).changes(), "upstream change", null);
        Files.writeString(copy.resolve("a.txt"), "local\n", StandardCharsets.UTF_8);
        git.commit(copy, git.status(copy).changes(), "local change", null);
        assertThatThrownBy(() -> git.pull(copy, null, null, true)).isInstanceOf(GitMergeConflictException.class);
        Files.writeString(copy.resolve("a.txt"), "upstream and local\n", StandardCharsets.UTF_8);
        git.stage(copy, git.status(copy).changes());
        git.continueOperation(copy, MergeState.Kind.REBASE); // GIT_EDITOR=true reaches Linux through WSLENV

        assertThat(git.mergeState(copy)).isEmpty();
        assertThat(git.recentCommits(copy, 2)).extracting(c -> c.message().strip())
                .containsExactly("local change", "upstream change");
    }

    @Test
    void linuxGitGetsThePasswordFromThePosixAskPassScript() throws Exception {
        Credentials credentials = new Credentials("joe", "p&a|s^s%PATH%!x<y>\"z\" '$HOME' ěščř");
        GitCli cli = new GitCli();
        cli.setWslGit(true);
        Map<String, String> environment = AskPass.environment(credentials, true);

        String out = cli.run(root, AskPass.withOptions(credentials, List.of("credential", "fill")), null,
                environment, "protocol=https\nhost=example.invalid\n\n").stdout();

        assertThat(out.lines()).contains("username=joe", "password=" + credentials.password());
    }

    /** Runs a program in the default WSL distribution; {@code null} if WSL does not answer. */
    private static String wsl(String... command) throws InterruptedException {
        List<String> line = new java.util.ArrayList<>(List.of("wsl.exe", "--exec"));
        line.addAll(List.of(command));
        try {
            Process process = new ProcessBuilder(line).redirectErrorStream(true).start();
            process.getOutputStream().close();
            byte[] out = process.getInputStream().readAllBytes();
            if (!process.waitFor(60, TimeUnit.SECONDS) || process.exitValue() != 0) {
                return null;
            }
            return new String(out, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }
}
