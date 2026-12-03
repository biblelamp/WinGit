package cz.wingit.ui.remote;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cz.wingit.core.DefaultGitService;
import cz.wingit.core.GitService;
import cz.wingit.core.cli.GitCli;
import cz.wingit.core.log.CommitInfo;
import cz.wingit.ui.Messages;

class RemoteProblemsTest {

    @TempDir
    Path tempDir;

    private final GitCli cli = new GitCli();
    private final GitService git = new DefaultGitService(cli);

    @Test
    void forcePushWarningListsTheCommitsOnlyOnTheServer() throws Exception {
        Path server = tempDir.resolve("server.git");
        cli.run(tempDir, List.of("init", "--bare", "-q", server.toString()));
        Path mine = clone(server, "mine");
        commit(mine, "file.txt", "Base");
        cli.run(mine, List.of("push", "-q", "-u", "origin", "HEAD"));
        Path theirs = clone(server, "theirs");
        commit(theirs, "other.txt", "Their work");
        cli.run(theirs, List.of("push", "-q"));
        commit(mine, "mine.txt", "My rewritten work");
        cli.run(mine, List.of("fetch", "-q"));

        RemoteProblems.ServerOnly serverOnly = RemoteProblems.serverOnly(git, mine).orElseThrow();

        assertThat(serverOnly.count()).isEqualTo(1);
        assertThat(serverOnly.commits()).extracting(CommitInfo::message).containsExactly("Their work");
        assertThat(serverOnly.branch()).isEqualTo(cli.run(mine, List.of("branch", "--show-current")).stdout().strip());
    }

    @Test
    void currentBranchDeletedOnServerIsRecognizedBeforePushOrPull() throws Exception {
        Path server = tempDir.resolve("gone.git");
        cli.run(tempDir, List.of("init", "--bare", "-q", server.toString()));
        Path mine = clone(server, "mine");
        commit(mine, "file.txt", "Base");
        cli.run(mine, List.of("push", "-q", "-u", "origin", "HEAD"));
        cli.run(mine, List.of("switch", "-q", "-c", "feature"));
        cli.run(mine, List.of("push", "-q", "-u", "origin", "feature"));
        assertThat(RemoteProblems.goneCurrentBranch(git, mine)).isEmpty();

        String branch = "feature";
        cli.run(mine, List.of("push", "-q", "origin", "--delete", branch)); // also drops origin/feature

        assertThat(RemoteProblems.goneCurrentBranch(git, mine)).hasValueSatisfying(b -> {
            assertThat(b.name()).isEqualTo(branch);
            assertThat(b.upstream()).isEqualTo("origin/" + branch);
        });
    }

    @Test
    void captionSaysHowManyCommitsAndWhenOnlyTheNewestAreListed() {
        assertThat(RemoteProblems.lostCaption(13, 13)).isEqualTo(Messages.format("remote.forcePush.lost", 13));
        assertThat(RemoteProblems.lostCaption(1000, 1500))
                .startsWith(Messages.format("remote.forcePush.lost", 1500))
                .endsWith(Messages.format("remote.forcePush.newest", 1000));
    }

    private Path clone(Path server, String name) throws Exception {
        Path repo = tempDir.resolve(name);
        cli.run(tempDir, List.of("clone", "-q", server.toString(), repo.toString()));
        cli.run(repo, List.of("config", "user.name", "Test"));
        cli.run(repo, List.of("config", "user.email", "test@example.com"));
        return repo;
    }

    private void commit(Path repo, String file, String message) throws Exception {
        Files.writeString(repo.resolve(file), message);
        cli.run(repo, List.of("add", file));
        cli.run(repo, List.of("commit", "-q", "-m", message));
    }
}
