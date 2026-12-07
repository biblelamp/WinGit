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
import cz.wingit.core.merge.MergeResult;
import cz.wingit.core.merge.MergeResult.Outcome;
import cz.wingit.core.merge.StashedMerge;
import cz.wingit.core.remote.RemoteFailures;

class MergeTest {

    @TempDir
    Path repo;

    private final GitService git = new DefaultGitService(new GitCli());
    private String main;

    @Test
    void fastForwardUpToDateAndMergeCommit() throws Exception {
        init();
        git.createBranch(repo, "feature", true);
        commit("f.txt", "feature", "feature work");
        git.switchBranch(repo, main);

        assertThat(git.merge(repo, "feature", false).outcome()).isEqualTo(Outcome.FAST_FORWARD);
        assertThat(repo.resolve("f.txt")).hasContent("feature");
        assertThat(git.merge(repo, "feature", false).outcome()).isEqualTo(Outcome.UP_TO_DATE);

        git.switchBranch(repo, "feature");
        commit("g.txt", "more", "more feature work");
        git.switchBranch(repo, main);
        MergeResult result = git.merge(repo, "feature", true);

        // the merge dialog shows exactly what then runs
        assertThat(git.mergeCommand("feature", true)).isEqualTo("git merge --no-edit --no-ff feature")
                .isIn(git.commandLog().records().stream().map(cz.wingit.core.cli.CommandRecord::command).toList());
        assertThat(git.mergeCommand("feature", false)).isEqualTo("git merge --no-edit --ff feature");
        assertThat(result.outcome()).isEqualTo(Outcome.MERGED);
        assertThat(git.recentCommits(repo, 1).get(0).isMerge()).isTrue();
        assertThat(git.mergeInProgress(repo)).isFalse();
    }

    @Test
    void conflictsLeaveMergeInProgressWithMessageAndCanBeAborted() throws Exception {
        init();
        git.createBranch(repo, "feature", true);
        commit("a.txt", "feature version\n", "feature change");
        git.switchBranch(repo, main);
        commit("a.txt", "main version\n", "main change");

        MergeResult result = git.merge(repo, "feature", false);

        assertThat(result.outcome()).isEqualTo(Outcome.CONFLICTS);
        assertThat(result.conflicts()).containsExactly("a.txt");
        assertThat(git.mergeInProgress(repo)).isTrue();
        assertThat(git.mergeMessage(repo)).hasValueSatisfying(m -> {
            assertThat(m).startsWith("Merge branch 'feature'");
            assertThat(m).doesNotContain("#");
        });

        git.abortMerge(repo);

        assertThat(git.mergeInProgress(repo)).isFalse();
        assertThat(git.status(repo).isClean()).isTrue();
        assertThat(repo.resolve("a.txt")).hasContent("main version\n");
        assertThat(git.mergeMessage(repo)).isEmpty();
    }

    @Test
    void resolvedConflictIsCommittedThroughTheCommitDialogPath() throws Exception {
        init();
        git.createBranch(repo, "feature", true);
        commit("a.txt", "feature version\n", "feature change");
        git.switchBranch(repo, main);
        commit("a.txt", "main version\n", "main change");
        git.merge(repo, "feature", false);

        Files.writeString(repo.resolve("a.txt"), "resolved\n", StandardCharsets.UTF_8);
        git.commit(repo, git.status(repo).changes(), git.mergeMessage(repo).orElseThrow());

        assertThat(git.mergeInProgress(repo)).isFalse();
        assertThat(git.recentCommits(repo, 1).get(0).isMerge()).isTrue();
    }

    @Test
    void refusesWhenLocalChangesWouldBeOverwrittenAndRejectsOptionLikeRefs() throws Exception {
        init();
        git.createBranch(repo, "feature", true);
        commit("a.txt", "feature version\n", "feature change");
        git.switchBranch(repo, main);
        Files.writeString(repo.resolve("a.txt"), "local edit\n", StandardCharsets.UTF_8);

        assertThatThrownBy(() -> git.merge(repo, "feature", false))
                .isInstanceOfSatisfying(GitCommandException.class, e -> assertThat(RemoteFailures.find(e.stderr()))
                        .hasValueSatisfying(f -> {
                            assertThat(f.kind()).isEqualTo(RemoteFailures.Kind.LOCAL_CHANGES_IN_WAY);
                            assertThat(f.files()).containsExactly("a.txt");
                        }));
        assertThat(git.mergeInProgress(repo)).isFalse();
        assertThatThrownBy(() -> git.merge(repo, "--abort", false)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void mergeWithStashBringsTheLocalChangesBack() throws Exception {
        init();
        commit("b.txt", "b\n", "second file");
        git.createBranch(repo, "feature", true);
        commit("a.txt", "feature version\n", "feature change");
        git.switchBranch(repo, main);
        Files.writeString(repo.resolve("b.txt"), "local edit\n", StandardCharsets.UTF_8);

        StashedMerge result = git.mergeWithStash(repo, "feature", false, false);

        assertThat(result.outcome()).isEqualTo(StashedMerge.Outcome.RESTORED);
        assertThat(result.merge().outcome()).isEqualTo(Outcome.FAST_FORWARD);
        assertThat(repo.resolve("a.txt")).hasContent("feature version\n");
        assertThat(repo.resolve("b.txt")).hasContent("local edit\n");
        assertThat(git.refs(repo).stashes()).isEmpty();
    }

    @Test
    void mergeWithStashKeepsACopyWhenTheChangesClash() throws Exception {
        init();
        git.createBranch(repo, "feature", true);
        commit("a.txt", "feature version\n", "feature change");
        git.switchBranch(repo, main);
        Files.writeString(repo.resolve("a.txt"), "local edit\n", StandardCharsets.UTF_8);

        StashedMerge result = git.mergeWithStash(repo, "feature", false, false);

        assertThat(result.outcome()).isEqualTo(StashedMerge.Outcome.RESTORE_CONFLICTS);
        assertThat(result.conflicts()).containsExactly("a.txt");
        assertThat(git.refs(repo).stashes()).singleElement()
                .satisfies(s -> assertThat(s.message()).contains(StashedMerge.STASH_MESSAGE));
    }

    @Test
    void unrelatedHistoriesAreRecognized() throws Exception {
        init();
        new GitCli().run(repo, List.of("switch", "--orphan", "other"));
        commit("z.txt", "other\n", "unrelated start");
        git.switchBranch(repo, main);

        assertThatThrownBy(() -> git.merge(repo, "other", false))
                .isInstanceOfSatisfying(GitCommandException.class, e -> assertThat(LocalFailures.find(e.stderr()))
                        .hasValueSatisfying(f -> assertThat(f.kind()).isEqualTo(LocalFailures.Kind.UNRELATED_HISTORIES)));
        assertThat(git.mergeInProgress(repo)).isFalse();
    }

    @Test
    void switchFailuresAreRecognized() throws Exception {
        init();
        git.createBranch(repo, "feature", false);
        Path other = repo.resolveSibling(repo.getFileName() + "-wt");
        new GitCli().run(repo, List.of("worktree", "add", other.toString(), "feature"));
        try {
            assertThatThrownBy(() -> git.switchBranch(repo, "feature"))
                    .isInstanceOfSatisfying(GitCommandException.class, e -> assertThat(LocalFailures.find(e.stderr()))
                            .hasValueSatisfying(f -> assertThat(f.kind()).isEqualTo(LocalFailures.Kind.WORKTREE_IN_USE)));
        } finally {
            new GitCli().run(repo, List.of("worktree", "remove", "--force", other.toString()));
        }
        assertThatThrownBy(() -> git.switchBranch(repo, "gone"))
                .isInstanceOfSatisfying(GitCommandException.class, e -> assertThat(LocalFailures.find(e.stderr()))
                        .contains(new LocalFailures.LocalFailure(LocalFailures.Kind.MISSING_REF, "gone")));
        assertThat(git.switchBranch(repo, "feature")).isEmpty(); // nothing kept open
    }

    @Test
    void restoreFilesBringsBackTheVersionOfTheIndex() throws Exception {
        init();
        Files.writeString(repo.resolve("a.txt"), "stale\n", StandardCharsets.UTF_8);

        assertThat(git.restoreFiles(repo, List.of("a.txt"))).isEmpty();
        assertThat(repo.resolve("a.txt")).hasContent("base\n");
        assertThat(git.status(repo).isClean()).isTrue();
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
