package cz.wingit.core.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cz.wingit.core.GitCommandException;
import cz.wingit.core.GitException;

class CommandLogTest {

    @TempDir
    Path tempDir;

    @Test
    void logsSucceededAndFailedCommands() {
        GitCli cli = new GitCli();
        List<CommandRecord> changes = new ArrayList<>();
        cli.log().addListener(changes::add);

        cli.run(tempDir, List.of("--version"));
        cli.runAllowing(tempDir, List.of("rev-parse", "HEAD"), 128);

        List<CommandRecord> records = cli.log().records();
        assertThat(records).hasSize(2);
        CommandRecord version = records.get(0);
        assertThat(version.command()).isEqualTo("git --version");
        assertThat(version.workDir()).isEqualTo(tempDir);
        assertThat(version.state()).isEqualTo(CommandRecord.State.SUCCEEDED);
        assertThat(version.exitCode()).isZero();
        assertThat(version.output()).startsWith("git version");
        assertThat(version.took()).isNotNull();
        assertThat(version.automatic()).isFalse();
        CommandRecord failed = records.get(1);
        assertThat(failed.state()).isEqualTo(CommandRecord.State.FAILED);
        assertThat(failed.exitCode()).isEqualTo(128);
        assertThat(failed.output()).contains("not a git repository");
        // started (running), then ended, for each command
        assertThat(changes).extracting(CommandRecord::state).containsExactly(CommandRecord.State.RUNNING,
                CommandRecord.State.SUCCEEDED, CommandRecord.State.RUNNING, CommandRecord.State.FAILED);
        assertThat(changes.get(1).id()).isEqualTo(changes.get(0).id());
    }

    @Test
    void failureNamesItsCommandInTheLog() {
        GitCli cli = new GitCli();
        cli.run(tempDir, List.of("--version"));

        assertThatThrownBy(() -> cli.run(tempDir, List.of("rev-parse", "HEAD")))
                .isInstanceOfSatisfying(GitCommandException.class,
                        e -> assertThat(e.logId()).isEqualTo(cli.log().records().get(1).id()));
    }

    @Test
    void logsGitThatCannotStart() {
        GitCli cli = new GitCli("wingit-no-such-git");

        assertThatThrownBy(() -> cli.run(tempDir, List.of("--version"))).isInstanceOf(GitException.class);

        CommandRecord record = cli.log().records().get(0);
        assertThat(record.state()).isEqualTo(CommandRecord.State.NOT_STARTED);
        assertThat(record.output()).contains("Cannot start Git");
    }

    @Test
    void marksAutomaticCommands() {
        GitCli cli = new GitCli();

        CommandLog.automatic(() -> cli.run(tempDir, List.of("--version")));
        cli.run(tempDir, List.of("--version"));

        assertThat(cli.log().records()).extracting(CommandRecord::automatic).containsExactly(true, false);
    }

    @Test
    void keepsOnlyTheNewestCommands() {
        CommandLog log = new CommandLog();
        for (int i = 0; i < CommandLog.CAPACITY + 5; i++) {
            log.started(null, List.of("status", String.valueOf(i)));
        }

        List<CommandRecord> records = log.records();
        assertThat(records).hasSize(CommandLog.CAPACITY);
        assertThat(records.get(0).command()).isEqualTo("git status 5");
    }

    @Test
    void clearForgetsCommandsAlsoWhenTheyEndLater() {
        CommandLog log = new CommandLog();
        CommandRecord running = log.started(null, List.of("fetch"));

        log.clear();
        log.finished(running, CommandRecord.State.SUCCEEDED, 0, System.nanoTime(), "");

        assertThat(log.records()).isEmpty();
    }

    @Test
    void leavesOutInternalOptions() {
        assertThat(CommandLog.display(List.of("--literal-pathspecs", "add", "--", "a.txt")))
                .isEqualTo("git add -- a.txt");
        assertThat(CommandLog.display(List.of("-c", "credential.helper=", "-c", "credential.username=jane",
                "push", "origin", "main"))).isEqualTo("git push origin main");
        assertThat(CommandLog.display(List.of("reset", "-q", "--mixed", "abc"))).isEqualTo("git reset --mixed abc");
        assertThat(CommandLog.display(List.of("push", "--progress", "origin"))).isEqualTo("git push origin");
        assertThat(CommandLog.display(List.of("commit", "-c", "credential.helper=")))
                .isEqualTo("git commit -c credential.helper=");
    }

    @Test
    void quotesArgumentsWithSpaces() {
        assertThat(CommandLog.display(List.of("add", "--", "my file.txt", "")))
                .isEqualTo("git add -- \"my file.txt\" \"\"");
    }

    @Test
    void masksPasswordsAndTokens() {
        assertThat(CommandLog.display(List.of("clone", "https://jane:s3cret@example.com/repo.git", "repo")))
                .isEqualTo("git clone https://jane:***@example.com/repo.git repo");
        assertThat(CommandLog.display(List.of("remote", "set-url", "origin",
                "https://ghp_abcdef123456@github.com/jane/repo.git")))
                .isEqualTo("git remote set-url origin https://***@github.com/jane/repo.git");
        assertThat(CommandLog.display(List.of("-c", "http.extraHeader=Authorization: Bearer abc", "fetch")))
                .isEqualTo("git -c http.extraHeader=*** fetch");
        assertThat(CommandLog.mask("fatal: unable to access 'https://jane:s3cret@example.com/r.git/'"))
                .isEqualTo("fatal: unable to access 'https://jane:***@example.com/r.git/'");
        // a user name alone is no secret
        assertThat(CommandLog.mask("https://jane@example.com/r.git")).isEqualTo("https://jane@example.com/r.git");
        assertThat(CommandLog.mask("git@github.com:jane/repo.git")).isEqualTo("git@github.com:jane/repo.git");
    }

    @Test
    void doesNotKeepTheOutputOfCredentialCommands() {
        CommandLog log = new CommandLog();
        CommandRecord running = log.started(tempDir, List.of("credential", "fill"));
        log.finished(running, CommandRecord.State.SUCCEEDED, 0, System.nanoTime(), "password=s3cret");

        CommandRecord record = log.records().get(0);
        assertThat(record.outputHidden()).isTrue();
        assertThat(record.output()).isEmpty();
    }

    @Test
    void cutsVeryLongOutput() {
        CommandLog log = new CommandLog();
        CommandRecord running = log.started(tempDir, List.of("status"));
        log.finished(running, CommandRecord.State.SUCCEEDED, 0, System.nanoTime(),
                "x".repeat(CommandLog.MAX_OUTPUT + 10));

        assertThat(log.records().get(0).output()).hasSizeLessThan(CommandLog.MAX_OUTPUT + 100)
                .endsWith("(10 more characters)");
    }
}
