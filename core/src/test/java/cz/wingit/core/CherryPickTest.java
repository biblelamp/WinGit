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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import cz.wingit.core.cli.GitCli;
import cz.wingit.core.merge.CherryPickCandidates;
import cz.wingit.core.merge.CherryPickCheck;
import cz.wingit.core.merge.CherryPickResult;
import cz.wingit.core.merge.MergeState;
import cz.wingit.core.remote.RemoteFailures;
import cz.wingit.core.status.ChangeType;

class CherryPickTest {

    @TempDir
    Path repo;

    private final GitCli cli = new GitCli();
    private final GitService git = new DefaultGitService(cli);
    private String main;

    @Test
    void copiesTheCommitWithItsAuthorAndMessage() throws Exception {
        init();
        String fix = commitOnFeature("f.txt", "fix\n", "the fix");
        commit("b.txt", "main\n", "main work"); // another parent, so the copy gets another id

        assertThat(git.cherryPickCheck(repo, fix))
                .isEqualTo(new CherryPickCheck(CherryPickCheck.State.POSSIBLE, main));
        CherryPickResult result = git.cherryPick(repo, fix, true);

        assertThat(result).isEqualTo(new CherryPickResult(false, List.of(), List.of()));
        assertThat(repo.resolve("f.txt")).hasContent("fix\n");
        assertThat(git.recentCommits(repo, 1)).singleElement().satisfies(c -> {
            assertThat(c.id()).isNotEqualTo(fix);
            assertThat(c.message()).isEqualTo("the fix");
            assertThat(c.author()).isEqualTo("Other");
        });
        assertThat(git.status(repo).isClean()).isTrue();
    }

    @Test
    void withoutCommitItWaitsAndContinuingKeepsAuthorAndMessage() throws Exception {
        init();
        String base = head();
        String fix = commitOnFeature("f.txt", "fix\n", "the fix");

        git.cherryPick(repo, fix, false);

        assertThat(head()).isEqualTo(base);
        assertThat(git.status(repo).changes()).singleElement()
                .satisfies(c -> assertThat(c.staged()).isEqualTo(ChangeType.ADDED));
        assertThat(git.mergeState(repo)).hasValueSatisfying(
                s -> assertThat(s.kind()).isEqualTo(MergeState.Kind.CHERRY_PICK));
        assertThat(git.cherryPickCheck(repo, fix).state()).isEqualTo(CherryPickCheck.State.OPERATION_IN_PROGRESS);

        git.continueOperation(repo, MergeState.Kind.CHERRY_PICK);
        assertThat(git.recentCommits(repo, 1)).singleElement().satisfies(c -> {
            assertThat(c.message()).isEqualTo("the fix");
            assertThat(c.author()).isEqualTo("Other");
        });
        assertThat(git.mergeState(repo)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void conflictsWaitAndAbortingKeepsOtherLocalChanges(boolean commitNow) throws Exception {
        init();
        commit("other.txt", "other\n", "other");
        String fix = commitOnFeature("a.txt", "theirs\n", "the fix");
        commit("a.txt", "mine\n", "mine");
        String mine = head();
        write("other.txt", "edited\n");

        CherryPickResult result = git.cherryPick(repo, fix, commitNow);

        assertThat(result.conflicts()).containsExactly("a.txt");
        assertThat(git.mergeState(repo)).hasValueSatisfying(
                s -> assertThat(s.kind()).isEqualTo(MergeState.Kind.CHERRY_PICK));
        git.abortOperation(repo, MergeState.Kind.CHERRY_PICK);
        assertThat(head()).isEqualTo(mine);
        assertThat(repo.resolve("a.txt")).hasContent("mine\n");
        assertThat(repo.resolve("other.txt")).hasContent("edited\n");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void changesTheBranchAlreadyHasMakeNoCommit(boolean commitNow) throws Exception {
        init();
        String fix = commitOnFeature("a.txt", "same\n", "the fix");
        commit("a.txt", "same\n", "the same fix");
        String before = head();

        CherryPickResult result = git.cherryPick(repo, fix, commitNow);

        assertThat(result.nothingToCopy()).isTrue();
        assertThat(head()).isEqualTo(before);
        assertThat(git.mergeState(repo)).isEmpty();
        assertThat(git.status(repo).isClean()).isTrue();
    }

    @Test
    void aFailedCommitPutsEverythingBack() throws Exception {
        init();
        String fix = commitOnFeature("f.txt", "fix\n", "the fix");
        // no Git user: the changes apply, the commit fails
        cli.run(repo, List.of("config", "user.name", ""));
        cli.run(repo, List.of("config", "user.email", ""));
        cli.run(repo, List.of("config", "user.useConfigOnly", "true"));

        assertThatThrownBy(() -> git.cherryPick(repo, fix, true)).isInstanceOf(GitCommandException.class);

        assertThat(git.mergeState(repo)).isEmpty();
        assertThat(git.status(repo).isClean()).isTrue();
        assertThat(git.cherryPickCheck(repo, fix).state()).isEqualTo(CherryPickCheck.State.POSSIBLE);
    }

    @Test
    void localChangesInTheWayAreRecognizedAndNothingChanges() throws Exception {
        init();
        String fix = commitOnFeature("a.txt", "fix\n", "the fix");
        String before = head();
        write("a.txt", "edit\n");

        assertThatThrownBy(() -> git.cherryPick(repo, fix, true))
                .isInstanceOfSatisfying(GitCommandException.class, e -> assertThat(RemoteFailures.find(e.stderr()))
                        .hasValueSatisfying(f -> assertThat(f.kind())
                                .isEqualTo(RemoteFailures.Kind.LOCAL_CHANGES_IN_WAY)));
        assertThat(head()).isEqualTo(before);
        assertThat(repo.resolve("a.txt")).hasContent("edit\n");
    }

    @Test
    void stagedChangesAreNeverRisked() throws Exception {
        init();
        String fix = commitOnFeature("f.txt", "fix\n", "the fix");
        write("staged.txt", "staged\n");
        cli.run(repo, List.of("add", "staged.txt"));

        assertThat(git.cherryPickCheck(repo, fix).state()).isEqualTo(CherryPickCheck.State.STAGED_CHANGES);
        assertThatThrownBy(() -> git.cherryPick(repo, fix, false)).isInstanceOf(GitException.class);
        assertThat(repo.resolve("staged.txt")).hasContent("staged\n");
        assertThat(repo.resolve("f.txt")).doesNotExist();
    }

    @Test
    void commitsOfTheBranchAndMergesAreNotCopied() throws Exception {
        init();
        assertThat(git.cherryPickCheck(repo, head()).state()).isEqualTo(CherryPickCheck.State.ALREADY_IN_BRANCH);

        commitOnFeature("f.txt", "feature\n", "feature work");
        commit("b.txt", "main\n", "main work");
        cli.run(repo, List.of("switch", "-q", "-c", "joined"));
        git.merge(repo, "feature", true);
        String merge = head();
        cli.run(repo, List.of("switch", "-q", main));
        assertThat(git.cherryPickCheck(repo, merge).state()).isEqualTo(CherryPickCheck.State.MERGE_COMMIT);
    }

    @Test
    void candidatesAreTheBranchCommitsNotInTheCurrentOneAndCopiedOnesAreMarked() throws Exception {
        init();
        String one = commitOnFeature("f1.txt", "1\n", "one");
        cli.run(repo, List.of("switch", "-q", "feature"));
        commit("f2.txt", "2\n", "two");
        String two = head();
        cli.run(repo, List.of("switch", "-q", "-c", "side", main));
        commit("s.txt", "s\n", "side");
        cli.run(repo, List.of("switch", "-q", "feature"));
        git.merge(repo, "side", true);
        commit("f3.txt", "3\n", "three");
        cli.run(repo, List.of("switch", "-q", main));
        commit("m.txt", "main\n", "main work"); // another parent, so the copy of "one" gets another id
        git.cherryPick(repo, one, true);

        CherryPickCandidates all = git.cherryPickCandidates(repo, "feature", 10);
        // no merge commit; "side" is not in main either (commits of the same second may come in any order)
        assertThat(all.commits()).extracting(c -> c.message()).containsExactlyInAnyOrder("three", "side", "two", "one");
        assertThat(all.copied()).containsExactly(one);
        assertThat(all.more()).isFalse();

        CherryPickCandidates newest = git.cherryPickCandidates(repo, "feature", 2);
        assertThat(newest.commits()).hasSize(2);
        assertThat(newest.more()).isTrue();
        assertThat(git.cherryPickCandidates(repo, main, 10).commits()).isEmpty();
        assertThat(git.cherryPickCommand(two, false)).isEqualTo("git cherry-pick --no-commit " + two);
        assertThatThrownBy(() -> git.cherryPickCandidates(repo, "no-such-branch", 10))
                .isInstanceOf(GitException.class);
    }

    /** Commits on a new branch "feature" as another author and switches back; returns the commit. */
    private String commitOnFeature(String path, String content, String message) throws Exception {
        cli.run(repo, List.of("switch", "-q", "-c", "feature"));
        write(path, content);
        cli.run(repo, List.of("add", path));
        cli.run(repo, List.of("commit", "-q", "-m", message, "--author", "Other <other@example.invalid>"));
        String commit = head();
        cli.run(repo, List.of("switch", "-q", main));
        return commit;
    }

    private void write(String path, String content) throws Exception {
        Files.writeString(repo.resolve(path), content, StandardCharsets.UTF_8);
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
