package cz.wingit.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.StoredConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cz.wingit.core.cli.GitCli;
import cz.wingit.core.reflog.BranchMove;
import cz.wingit.core.reflog.LostWorkEvent;
import cz.wingit.core.reflog.LostWorkEvent.Kind;

class LostWorkTest {

    @TempDir
    Path dir;

    private final GitCli cli = new GitCli();
    private final GitService git = new DefaultGitService(cli);
    private Path repo;
    private String main;

    @Test
    void resetShowsTheCommitsOnNoBranchAndMovingBackBringsThemBack() throws Exception {
        init();
        commit("a.txt", "two\n", "second");
        commit("a.txt", "three\n", "third");
        String tip = head();
        cli.run(repo, List.of("reset", "--hard", "HEAD~2"));

        LostWorkEvent reset = git.lostWork(repo, 100).get(0);

        assertThat(reset.kind()).isEqualTo(Kind.RESET);
        assertThat(reset.branch()).isEqualTo(main);
        assertThat(reset.target()).isEqualTo("HEAD~2");
        assertThat(reset.before()).isEqualTo(tip);
        assertThat(reset.beforeSubject()).isEqualTo("third");
        assertThat(reset.lostCommits()).isEqualTo(2);
        assertThat(reset.causedLoss()).isTrue();
        // the commit "third" was made on top of "second", which the reset lost: lost, but not by it
        assertThat(git.lostWork(repo, 100)).filteredOn(e -> e.kind() == Kind.COMMIT && e.text().equals("third"))
                .singleElement().satisfies(e -> {
                    assertThat(e.lost()).isTrue();
                    assertThat(e.dropped()).isFalse();
                    assertThat(e.causedLoss()).isFalse();
                });

        BranchMove move = git.branchMove(repo, tip);
        assertThat(move.state()).isEqualTo(BranchMove.State.POSSIBLE);
        assertThat(move.branch()).isEqualTo(main);
        assertThat(move.leaving()).isZero();
        assertThat(move.coming()).isEqualTo(2);
        assertThat(move.pushed()).isFalse();

        git.moveBranchTo(repo, tip);

        assertThat(head()).isEqualTo(tip);
        assertThat(repo.resolve("a.txt")).hasContent("three\n");
        assertThat(git.lostWork(repo, 100)).noneMatch(LostWorkEvent::lost);
        assertThat(git.branchMove(repo, tip).state()).isEqualTo(BranchMove.State.ALREADY_THERE);
    }

    @Test
    void amendKeepsTheOldVersionAndHeadDuplicatesAreLeftOut() throws Exception {
        init();
        commit("a.txt", "two\n", "first try");
        String old = head();
        Files.writeString(repo.resolve("a.txt"), "two, fixed\n", StandardCharsets.UTF_8);
        git.commit(repo, git.status(repo).changes(), "fixed", null, true);

        List<LostWorkEvent> events = git.lostWork(repo, 100);

        assertThat(events).filteredOn(e -> e.kind() == Kind.AMEND).singleElement().satisfies(e -> {
            assertThat(e.before()).isEqualTo(old);
            assertThat(e.text()).isEqualTo("fixed");
            assertThat(e.branch()).isEqualTo(main);
            assertThat(e.lostCommits()).isEqualTo(1);
        });
        // HEAD's reflog has the same commits; only the branch's entries are kept
        assertThat(events).filteredOn(e -> e.kind() == Kind.COMMIT).hasSize(1);
    }

    @Test
    void switchesAndRebasesAreListedOnce() throws Exception {
        init();
        cli.run(repo, List.of("switch", "-q", "-c", "feature"));
        commit("f.txt", "f\n", "feature work");
        String beforeRebase = head();
        cli.run(repo, List.of("switch", "-q", main));
        commit("b.txt", "b\n", "main work");
        cli.run(repo, List.of("switch", "-q", "feature"));
        cli.run(repo, List.of("rebase", "-q", main));

        List<LostWorkEvent> events = git.lostWork(repo, 100);

        assertThat(events).filteredOn(e -> e.kind() == Kind.REBASE).singleElement().satisfies(e -> {
            assertThat(e.branch()).isEqualTo("feature");
            assertThat(e.before()).isEqualTo(beforeRebase);
            assertThat(e.lostCommits()).isEqualTo(1);
        });
        assertThat(events).filteredOn(e -> e.kind() == Kind.SWITCH).first().satisfies(e -> {
            assertThat(e.from()).isEqualTo(main);
            assertThat(e.target()).isEqualTo("feature");
            assertThat(e.branch()).isNull();
            assertThat(e.lost()).isFalse();
            assertThat(e.dropped()).isTrue();
        });
        assertThat(events).noneMatch(e -> e.kind() == Kind.OTHER);
    }

    @Test
    void workOfADeletedBranchIsFoundThroughTheSwitchAwayFromIt() throws Exception {
        init();
        cli.run(repo, List.of("switch", "-q", "-c", "spike"));
        commit("s.txt", "s\n", "spike work");
        String spike = head();
        cli.run(repo, List.of("switch", "-q", main));
        cli.run(repo, List.of("branch", "-q", "-D", "spike"));

        assertThat(git.lostWork(repo, 100)).filteredOn(LostWorkEvent::causedLoss).singleElement().satisfies(e -> {
            assertThat(e.kind()).isEqualTo(Kind.SWITCH);
            assertThat(e.from()).isEqualTo("spike");
            assertThat(e.before()).isEqualTo(spike);
        });
    }

    @Test
    void forcePushListsTheReplacedServerBranch() throws Exception {
        Path server = dir.resolve("server.git");
        cli.run(dir, List.of("init", "--bare", "-q", server.toString()));
        init();
        commit("a.txt", "two\n", "second");
        cli.run(repo, List.of("remote", "add", "origin", server.toString()));
        cli.run(repo, List.of("push", "-q", "-u", "origin", main));
        String pushed = head();
        cli.run(repo, List.of("reset", "--hard", "HEAD~1"));
        commit("a.txt", "other\n", "other second");
        cli.run(repo, List.of("push", "-q", "--force", "origin", main));

        List<LostWorkEvent> events = git.lostWork(repo, 100);

        assertThat(events).filteredOn(e -> e.kind() == Kind.FORCE_PUSH).singleElement().satisfies(e -> {
            assertThat(e.branch()).isEqualTo("origin/" + main);
            assertThat(e.before()).isEqualTo(pushed);
            assertThat(e.lostCommits()).isEqualTo(1);
        });
        // the first push only made the branch grow: not listed
        assertThat(events).filteredOn(e -> e.branch() != null && e.branch().startsWith("origin/")).hasSize(1);
    }

    @Test
    void moveIsRefusedWhenALocalChangeIsInTheWay() throws Exception {
        init();
        String first = head();
        commit("a.txt", "two\n", "second");
        Files.writeString(repo.resolve("a.txt"), "local edit\n", StandardCharsets.UTF_8);

        assertThatThrownBy(() -> git.moveBranchTo(repo, first))
                .isInstanceOfSatisfying(GitCommandException.class, e -> assertThat(LocalFailures.find(e.stderr()))
                        .hasValueSatisfying(f -> {
                            assertThat(f.kind()).isEqualTo(LocalFailures.Kind.CHANGES_IN_WAY);
                            assertThat(f.detail()).isEqualTo("a.txt");
                        }));
        assertThat(repo.resolve("a.txt")).hasContent("local edit\n");
    }

    @Test
    void unrelatedLocalChangesAreKeptByTheMove() throws Exception {
        init();
        String first = head();
        commit("b.txt", "b\n", "second");
        Files.writeString(repo.resolve("a.txt"), "local edit\n", StandardCharsets.UTF_8);

        git.moveBranchTo(repo, first);

        assertThat(head()).isEqualTo(first);
        assertThat(repo.resolve("b.txt")).doesNotExist();
        assertThat(repo.resolve("a.txt")).hasContent("local edit\n");
    }

    @Test
    void detachedHeadCannotBeMoved() throws Exception {
        init();
        String first = head();
        commit("a.txt", "two\n", "second");
        cli.run(repo, List.of("switch", "-q", "--detach", first));

        BranchMove move = git.branchMove(repo, first);
        assertThat(move.state()).isEqualTo(BranchMove.State.DETACHED);
        assertThat(move.branch()).isNull();
    }

    private String head() {
        return git.recentCommits(repo, 1).get(0).id();
    }

    private void init() throws Exception {
        repo = dir.resolve("repo");
        Files.createDirectories(repo);
        git.init(repo);
        try (Git jgit = Git.open(repo.toFile())) {
            StoredConfig config = jgit.getRepository().getConfig();
            config.setString("user", null, "name", "Test");
            config.setString("user", null, "email", "test@example.invalid");
            config.setBoolean("commit", null, "gpgsign", false);
            config.setString("core", null, "hooksPath", "no-hooks");
            config.save();
        }
        commit("a.txt", "base\n", "base");
        main = git.currentBranch(repo).orElseThrow();
    }

    private void commit(String path, String content, String message) throws Exception {
        Files.writeString(repo.resolve(path), content, StandardCharsets.UTF_8);
        git.commit(repo, git.status(repo).changes(), message);
    }
}
