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
import cz.wingit.core.merge.MergeState;
import cz.wingit.core.merge.RevertCheck;
import cz.wingit.core.merge.RevertResult;
import cz.wingit.core.remote.RemoteFailures;
import cz.wingit.core.status.ChangeType;

class RevertTest {

    @TempDir
    Path repo;

    private final GitCli cli = new GitCli();
    private final GitService git = new DefaultGitService(cli);
    private String main;

    @Test
    void revertMakesANewCommitThatUndoesTheOne() throws Exception {
        init();
        commit("a.txt", "two\n", "second");
        String second = head();

        assertThat(git.revertCheck(repo, second)).isEqualTo(new RevertCheck(RevertCheck.State.POSSIBLE, false));
        RevertResult result = git.revert(repo, second, false, true);

        assertThat(result.conflicts()).isEmpty();
        assertThat(repo.resolve("a.txt")).hasContent("base\n");
        assertThat(git.recentCommits(repo, 3)).extracting(c -> c.message().lines().findFirst().orElse(""))
                .containsExactly("Revert \"second\"", "second", "base");
        assertThat(git.status(repo).isClean()).isTrue();
    }

    @Test
    void withoutCommitTheChangesAreStagedAndTheRevertWaits() throws Exception {
        init();
        commit("a.txt", "two\n", "second");
        String second = head();

        git.revert(repo, second, false, false);

        assertThat(head()).isEqualTo(second);
        assertThat(git.status(repo).changes()).singleElement()
                .satisfies(c -> assertThat(c.staged()).isEqualTo(ChangeType.MODIFIED));
        assertThat(git.mergeState(repo)).hasValueSatisfying(
                s -> assertThat(s.kind()).isEqualTo(MergeState.Kind.REVERT));
        assertThat(git.revertCheck(repo, second).state()).isEqualTo(RevertCheck.State.OPERATION_IN_PROGRESS);
    }

    @Test
    void aMergeCommitIsRevertedAgainstItsMainLine() throws Exception {
        init();
        cli.run(repo, List.of("switch", "-q", "-c", "feature"));
        commit("f.txt", "feature\n", "feature work");
        cli.run(repo, List.of("switch", "-q", main));
        commit("b.txt", "main\n", "main work");
        git.merge(repo, "feature", true);
        String merge = head();

        RevertCheck check = git.revertCheck(repo, merge);
        assertThat(check.merge()).isTrue();
        git.revert(repo, merge, check.merge(), true);

        assertThat(repo.resolve("f.txt")).doesNotExist();
        assertThat(repo.resolve("b.txt")).hasContent("main\n");
    }

    @Test
    void conflictsLeaveTheRevertWaitingAndItCanBeAborted() throws Exception {
        init();
        commit("a.txt", "two\n", "second");
        String second = head();
        commit("a.txt", "three\n", "third");
        String third = head();

        RevertResult result = git.revert(repo, second, false, true);

        assertThat(result.conflicts()).containsExactly("a.txt");
        assertThat(git.mergeState(repo)).hasValueSatisfying(
                s -> assertThat(s.kind()).isEqualTo(MergeState.Kind.REVERT));
        git.abortOperation(repo, MergeState.Kind.REVERT);
        assertThat(head()).isEqualTo(third);
        assertThat(repo.resolve("a.txt")).hasContent("three\n");
    }

    @Test
    void localChangesInTheWayAreRecognizedAndNothingChanges() throws Exception {
        init();
        commit("a.txt", "two\n", "second");
        String second = head();
        Files.writeString(repo.resolve("a.txt"), "edit\n", StandardCharsets.UTF_8);

        assertThatThrownBy(() -> git.revert(repo, second, false, true))
                .isInstanceOfSatisfying(GitCommandException.class, e -> assertThat(RemoteFailures.find(e.stderr()))
                        .hasValueSatisfying(f -> assertThat(f.kind())
                                .isEqualTo(RemoteFailures.Kind.LOCAL_CHANGES_IN_WAY)));
        assertThat(head()).isEqualTo(second);
        assertThat(repo.resolve("a.txt")).hasContent("edit\n");
    }

    @Test
    void aCommitOfAnotherBranchIsNotInTheBranch() throws Exception {
        init();
        cli.run(repo, List.of("switch", "-q", "-c", "feature"));
        commit("f.txt", "feature\n", "feature work");
        String feature = head();
        cli.run(repo, List.of("switch", "-q", main));

        assertThat(git.revertCheck(repo, feature).state()).isEqualTo(RevertCheck.State.NOT_IN_BRANCH);
    }

    private String head() {
        return git.recentCommits(repo, 1).get(0).id();
    }

    private void init() throws Exception {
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
