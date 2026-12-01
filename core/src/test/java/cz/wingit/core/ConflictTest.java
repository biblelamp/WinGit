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
import cz.wingit.core.merge.ConflictFile;
import cz.wingit.core.merge.ConflictText.Choice;
import cz.wingit.core.merge.MergeState;
import cz.wingit.core.status.ChangeType;

class ConflictTest {

    @TempDir
    Path repo;

    private final GitCli cli = new GitCli();
    private final GitService git = new DefaultGitService(cli);
    private String main;

    @Test
    void mergeConflictIsShownPerPlaceAndResolvedOneByOne() throws Exception {
        String same = "s1\ns2\ns3\ns4\ns5\n";
        conflictingBranches("one\n" + same + "two\n", "main one\n" + same + "main two\n",
                "feature one\n" + same + "feature two\n");
        git.merge(repo, "feature", false);

        assertThat(git.mergeState(repo)).contains(new MergeState(MergeState.Kind.MERGE, main, "feature"));
        ConflictFile file = git.conflictFile(repo, "a.txt");
        assertThat(file.inTarget()).isTrue();
        assertThat(file.inSource()).isTrue();
        assertThat(file.conflictCount()).isEqualTo(2);
        assertThat(file.segments().get(0).ours()).containsExactly("main one");
        assertThat(file.segments().get(0).theirs()).containsExactly("feature one");

        assertThatThrownBy(() -> git.resolveConflict(repo, "a.txt", 0, 3, Choice.OURS))
                .isInstanceOf(GitException.class);
        git.resolveConflict(repo, "a.txt", 0, 2, Choice.THEIRS);
        assertThat(git.conflictFile(repo, "a.txt").conflictCount()).isEqualTo(1);
        assertThat(isConflicted("a.txt")).isTrue();

        git.resolveConflict(repo, "a.txt", 0, 1, Choice.BOTH);

        assertThat(repo.resolve("a.txt")).hasContent("feature one\n" + same + "main two\nfeature two\n");
        assertThat(isConflicted("a.txt")).isFalse(); // the last place resolved marks the file
        assertThat(git.mergeState(repo)).isPresent(); // still to be committed
    }

    @Test
    void wholeFileTakesOneSideAndDeletedSideDeletes() throws Exception {
        init();
        commit("gone.txt", "base\n", "add gone");
        git.createBranch(repo, "feature", true);
        commit("a.txt", "feature\n", "feature a");
        cli.run(repo, List.of("rm", "-q", "gone.txt"));
        git.commit(repo, git.status(repo).changes(), "feature deletes gone");
        git.switchBranch(repo, main);
        commit("a.txt", "main\n", "main a");
        commit("gone.txt", "changed on main\n", "main changes gone");
        git.merge(repo, "feature", false);

        ConflictFile gone = git.conflictFile(repo, "gone.txt");
        assertThat(gone.inTarget()).isTrue();
        assertThat(gone.inSource()).isFalse();

        git.takeConflictSide(repo, "a.txt", false);
        git.takeConflictSide(repo, "gone.txt", false);

        assertThat(repo.resolve("a.txt")).hasContent("feature\n");
        assertThat(repo.resolve("gone.txt")).doesNotExist();
        assertThat(git.status(repo).changes()).noneMatch(c -> c.unstaged() == ChangeType.CONFLICTED);
    }

    @Test
    void rebaseConflictNamesBothSidesAndCanContinueOrAbort() throws Exception {
        conflictingBranches("base2\n", "x\n", "y\n");
        cli.run(repo, List.of("switch", "-q", "feature"));
        assertThatThrownBy(() -> cli.run(repo, List.of("rebase", main))).isInstanceOf(GitCommandException.class);

        assertThat(git.mergeState(repo)).contains(new MergeState(MergeState.Kind.REBASE, main, "feature"));

        git.takeConflictSide(repo, "a.txt", false);
        git.continueOperation(repo, MergeState.Kind.REBASE);

        assertThat(git.mergeState(repo)).isEmpty();
        assertThat(git.currentBranch(repo)).contains("feature");
        assertThat(repo.resolve("a.txt")).hasContent("y\n");

        cli.run(repo, List.of("switch", "-q", main));
        commit("a.txt", "z\n", "main again");
        cli.run(repo, List.of("switch", "-q", "feature"));
        assertThatThrownBy(() -> cli.run(repo, List.of("rebase", main))).isInstanceOf(GitCommandException.class);
        git.abortOperation(repo, MergeState.Kind.REBASE);
        assertThat(git.mergeState(repo)).isEmpty();
        assertThat(repo.resolve("a.txt")).hasContent("y\n");
    }

    /** a.txt is {@code base} in a commit on main; then feature and main each commit their own text. */
    private void conflictingBranches(String base, String mainText, String featureText) throws Exception {
        init();
        commit("a.txt", base, "shared base");
        git.createBranch(repo, "feature", true);
        commit("a.txt", featureText, "feature change");
        git.switchBranch(repo, main);
        commit("a.txt", mainText, "main change");
    }

    private boolean isConflicted(String path) {
        return git.status(repo).changes().stream()
                .anyMatch(c -> c.path().equals(path) && c.unstaged() == ChangeType.CONFLICTED);
    }

    private void init() throws Exception {
        git.init(repo);
        try (Git jgit = Git.open(repo.toFile())) {
            StoredConfig config = jgit.getRepository().getConfig();
            config.setString("user", null, "name", "Test");
            config.setString("user", null, "email", "test@example.invalid");
            config.setBoolean("commit", null, "gpgsign", false);
            config.setString("core", null, "hooksPath", "no-hooks");
            config.setString("merge", null, "conflictStyle", "merge");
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
