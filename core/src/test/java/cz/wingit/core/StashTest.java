package cz.wingit.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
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
import cz.wingit.core.refs.Stash;
import cz.wingit.core.diff.FileVersion;
import cz.wingit.core.diff.FileDiff;
import cz.wingit.core.log.CommitFile;
import cz.wingit.core.status.ChangeType;
import cz.wingit.core.status.FileChange;

class StashTest {

    @TempDir
    Path repo;

    private final GitService git = new DefaultGitService(new GitCli());

    @Test
    void stashesChangesWithMessageAndPopsThemBack() throws Exception {
        init();
        write("a.txt", "edited\n");
        write("new.txt", "new file\n");

        assertThat(git.stash(repo, "  half-done\nlogin  ", true)).isTrue();

        assertThat(git.status(repo).isClean()).isTrue();
        assertThat(repo.resolve("a.txt")).hasContent("base\n");
        assertThat(repo.resolve("new.txt")).doesNotExist();
        List<Stash> stashes = git.refs(repo).stashes();
        assertThat(stashes).hasSize(1);
        assertThat(stashes.get(0).message()).endsWith(": half-done login");

        assertThat(git.applyStash(repo, stashes.get(0), true)).isEmpty();

        assertThat(repo.resolve("a.txt")).hasContent("edited\n");
        assertThat(repo.resolve("new.txt")).hasContent("new file\n");
        assertThat(git.refs(repo).stashes()).isEmpty();
    }

    @Test
    void untrackedFilesStayUnlessIncludedAndNothingToStashIsReported() throws Exception {
        init();
        assertThat(git.stash(repo, "", true)).isFalse();

        write("new.txt", "new file\n");
        assertThat(git.stash(repo, "", false)).isFalse();
        assertThat(repo.resolve("new.txt")).exists();

        write("a.txt", "edited\n");
        assertThat(git.stash(repo, null, false)).isTrue();
        assertThat(repo.resolve("new.txt")).exists();
        assertThat(git.refs(repo).stashes().get(0).message()).startsWith("WIP on ");
    }

    @Test
    void applyKeepsTheStashAndDropDeletesIt() throws Exception {
        init();
        write("a.txt", "first\n");
        git.stash(repo, "first", true);
        write("a.txt", "second\n");
        git.stash(repo, "second", true);
        List<Stash> stashes = git.refs(repo).stashes();
        assertThat(stashes).extracting(Stash::index).containsExactly(0, 1);

        assertThat(git.applyStash(repo, stashes.get(1), false)).isEmpty();
        assertThat(repo.resolve("a.txt")).hasContent("first\n");
        assertThat(git.refs(repo).stashes()).hasSize(2);

        git.dropStash(repo, stashes.get(0));
        List<Stash> left = git.refs(repo).stashes();
        assertThat(left).hasSize(1);
        assertThat(left.get(0).message()).endsWith(": first");
    }

    @Test
    void refusesAStashWhoseListChanged() throws Exception {
        init();
        write("a.txt", "first\n");
        git.stash(repo, "first", true);
        Stash old = git.refs(repo).stashes().get(0);
        write("a.txt", "second\n");
        git.stash(repo, "second", true); // "first" is stash@{1} now

        assertThatThrownBy(() -> git.dropStash(repo, old)).isInstanceOf(GitException.class)
                .hasMessageContaining("changed");
        assertThatThrownBy(() -> git.applyStash(repo, old, true)).isInstanceOf(GitException.class);
        assertThat(git.refs(repo).stashes()).hasSize(2);
    }

    @Test
    void conflictingPopReportsFilesAndKeepsTheStash() throws Exception {
        init();
        write("a.txt", "stashed version\n");
        git.stash(repo, "wip", true);
        commit("a.txt", "committed version\n", "other change");

        List<String> conflicts = git.applyStash(repo, git.refs(repo).stashes().get(0), true);

        assertThat(conflicts).containsExactly("a.txt");
        assertThat(git.refs(repo).stashes()).hasSize(1);
    }

    @Test
    void refusesToOverwriteLocalChanges() throws Exception {
        init();
        write("a.txt", "stashed version\n");
        git.stash(repo, "wip", true);
        write("a.txt", "local edit\n");

        assertThatThrownBy(() -> git.applyStash(repo, git.refs(repo).stashes().get(0), true))
                .isInstanceOf(GitCommandException.class);
        assertThat(repo.resolve("a.txt")).hasContent("local edit\n");
        assertThat(git.refs(repo).stashes()).hasSize(1);
    }

    @Test
    void stashesOnlyTheGivenFilesAndLeavesTheOthers() throws Exception {
        init();
        commit("[x].txt", "base\n", "names are not patterns");
        commit("x.txt", "base\n", "x");
        for (String name : List.of("a.txt", "[x].txt", "x.txt", "new.txt", "other.txt")) {
            write(name, "edited\n");
        }

        assertThat(git.stashFiles(repo, changes("[x].txt", "new.txt"), "part")).isTrue();

        assertThat(git.status(repo).changes()).extracting(FileChange::path)
                .containsExactlyInAnyOrder("a.txt", "x.txt", "other.txt");
        assertThat(repo.resolve("new.txt")).doesNotExist();
        Stash stash = git.refs(repo).stashes().get(0);
        assertThat(stash.message()).endsWith(": part");
        assertThat(git.applyStash(repo, stash, true)).isEmpty();
        assertThat(repo.resolve("[x].txt")).hasContent("edited\n");
        assertThat(repo.resolve("new.txt")).hasContent("edited\n");
        assertThat(git.stashFiles(repo, List.of(), "nothing")).isFalse(); // not everything
        assertThat(git.refs(repo).stashes()).isEmpty();
    }

    @Test
    void stashesFilesDeletedRenamedOrAddedInTheIndex() throws Exception {
        init();
        commit("gone.txt", "gone\n", "gone");
        commit("old.txt", "a text long enough\nto be found again\nunder its new name\n", "old");
        GitCli cli = new GitCli();
        cli.run(repo, List.of("rm", "-q", "gone.txt"));
        cli.run(repo, List.of("mv", "old.txt", "renamed.txt"));
        write("added.txt", "added\n");
        cli.run(repo, List.of("add", "added.txt"));
        List<FileChange> all = git.status(repo).changes();
        assertThat(all).extracting(FileChange::staged)
                .containsExactlyInAnyOrder(ChangeType.DELETED, ChangeType.RENAMED, ChangeType.ADDED);

        assertThat(git.stashFiles(repo, all, "index")).isTrue();

        assertThat(git.status(repo).isClean()).isTrue();
        assertThat(repo.resolve("gone.txt")).exists();
        assertThat(repo.resolve("old.txt")).exists();
        assertThat(repo.resolve("renamed.txt")).doesNotExist();
        assertThat(repo.resolve("added.txt")).doesNotExist();
        assertThat(git.applyStash(repo, git.refs(repo).stashes().get(0), true)).isEmpty();
        assertThat(repo.resolve("gone.txt")).doesNotExist();
        assertThat(repo.resolve("old.txt")).doesNotExist();
        assertThat(repo.resolve("renamed.txt")).exists();
        assertThat(repo.resolve("added.txt")).hasContent("added\n");
    }

    @Test
    void contentsShowTrackedAndNewFilesAgainstTheCommitTheStashWasMadeOn() throws Exception {
        init();
        commit("gone.txt", "gone\n", "gone");
        write("a.txt", "edited\n");
        Files.delete(repo.resolve("gone.txt"));
        write("new.txt", "new file\n");
        write("staged.txt", "staged\n");
        new GitCli().run(repo, List.of("add", "staged.txt"));
        git.stash(repo, "wip", true);
        Stash stash = git.refs(repo).stashes().get(0);

        List<CommitFile> files = git.stashContents(repo, stash);

        assertThat(files).extracting(CommitFile::path, CommitFile::change).containsExactly(
                tuple("a.txt", ChangeType.MODIFIED), tuple("gone.txt", ChangeType.DELETED),
                tuple("new.txt", ChangeType.ADDED), tuple("staged.txt", ChangeType.ADDED));
        FileDiff edited = git.stashFileDiff(repo, stash, files.get(0));
        assertThat(edited.left().source()).isEqualTo(FileVersion.Source.STASH_BASE);
        assertThat(edited.left().text()).isEqualTo("base\n");
        assertThat(edited.left().revision()).isEqualTo(git.recentCommits(repo, 1).get(0).id());
        assertThat(edited.right().source()).isEqualTo(FileVersion.Source.STASH);
        assertThat(edited.right().text()).isEqualTo("edited\n");
        FileDiff gone = git.stashFileDiff(repo, stash, files.get(1));
        assertThat(gone.left().exists()).isTrue();
        assertThat(gone.right().exists()).isFalse();
        FileDiff added = git.stashFileDiff(repo, stash, files.get(2)); // kept apart by Git
        assertThat(added.left().exists()).isFalse();
        assertThat(added.right().text()).isEqualTo("new file\n");
        assertThat(git.stashFileDiff(repo, stash, files.get(3)).right().text()).isEqualTo("staged\n");
        assertThat(git.status(repo).isClean()).isTrue(); // reading changes nothing
    }

    @Test
    void stashWithoutNewFilesHasNoAddedOnes() throws Exception {
        init();
        write("a.txt", "edited\n");
        write("new.txt", "stays\n");
        git.stash(repo, "wip", false);

        assertThat(git.stashContents(repo, git.refs(repo).stashes().get(0))).extracting(CommitFile::path)
                .containsExactly("a.txt");
    }

    private List<FileChange> changes(String... paths) {
        return git.status(repo).changes().stream().filter(c -> List.of(paths).contains(c.path())).toList();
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
    }

    private void write(String path, String content) throws Exception {
        Files.writeString(repo.resolve(path), content, StandardCharsets.UTF_8);
    }

    private void commit(String path, String content, String message) throws Exception {
        write(path, content);
        git.commit(repo, git.status(repo).changes(), message);
    }
}
