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
import cz.wingit.core.status.ChangeType;
import cz.wingit.core.status.FileChange;

class FileOperationsTest {

    @TempDir
    Path repo;

    private final GitService git = new DefaultGitService(new GitCli());

    @Test
    void stageAndUnstageIncludingNewAndDeletedFiles() throws Exception {
        init();
        write("kept.txt", "1");
        write("gone.txt", "2");
        git.commit(repo, git.status(repo).changes(), "initial");
        write("kept.txt", "changed");
        Files.delete(repo.resolve("gone.txt"));
        write("new [1].txt", "new");

        git.stage(repo, git.status(repo).changes());
        assertThat(git.status(repo).changes()).containsExactly(
                new FileChange("gone.txt", ChangeType.DELETED, null),
                new FileChange("kept.txt", ChangeType.MODIFIED, null),
                new FileChange("new [1].txt", ChangeType.ADDED, null));

        git.unstage(repo, git.status(repo).changes());
        assertThat(git.status(repo).changes()).containsExactly(
                new FileChange("gone.txt", null, ChangeType.DELETED),
                new FileChange("kept.txt", null, ChangeType.MODIFIED),
                new FileChange("new [1].txt", null, ChangeType.UNTRACKED));
        assertThat(repo.resolve("kept.txt")).hasContent("changed"); // working tree untouched
    }

    @Test
    void unstageWorksBeforeTheFirstCommit() throws Exception {
        init();
        write("a.txt", "a");
        git.stage(repo, git.status(repo).changes());
        assertThat(git.status(repo).changes()).containsExactly(new FileChange("a.txt", ChangeType.ADDED, null));

        git.unstage(repo, git.status(repo).changes());

        assertThat(git.status(repo).changes()).containsExactly(new FileChange("a.txt", null, ChangeType.UNTRACKED));
    }

    @Test
    void discardRestoresTrackedFiles() throws Exception {
        init();
        write("mod.txt", "original");
        write("del.txt", "original");
        write("staged.txt", "original");
        git.commit(repo, git.status(repo).changes(), "initial");
        write("mod.txt", "changed");
        Files.delete(repo.resolve("del.txt"));
        write("staged.txt", "staged change");
        git.stage(repo, git.status(repo).changes().stream().filter(c -> c.path().equals("staged.txt")).toList());
        write("staged.txt", "staged and more");
        write("keep-me.txt", "not selected");
        List<FileChange> selected = git.status(repo).changes().stream()
                .filter(c -> !c.path().equals("keep-me.txt")).toList();
        List<String> shown = git.discardCommands(selected);
        int logged = git.commandLog().records().size();

        git.discard(repo, selected);

        // the confirmation shows exactly what then runs
        assertThat(shown).containsExactly("git restore --source=HEAD --staged --worktree -- del.txt mod.txt staged.txt");
        assertThat(git.commandLog().records().subList(logged, git.commandLog().records().size()))
                .extracting(cz.wingit.core.cli.CommandRecord::command).containsExactlyElementsOf(shown);

        assertThat(git.status(repo).changes())
                .containsExactly(new FileChange("keep-me.txt", null, ChangeType.UNTRACKED));
        assertThat(repo.resolve("mod.txt")).hasContent("original");
        assertThat(repo.resolve("del.txt")).hasContent("original");
        assertThat(repo.resolve("staged.txt")).hasContent("original");
    }

    @Test
    void discardRefusesNewFiles() throws Exception {
        // a new project, everything staged, Discard instead of Unstage: nothing may be lost
        init();
        write("added.txt", "a");
        git.stage(repo, git.status(repo).changes());
        write("untracked.txt", "u");
        List<FileChange> changes = git.status(repo).changes();
        assertThat(changes).allMatch(GitService::isNew);

        for (FileChange change : changes) {
            assertThatThrownBy(() -> git.discard(repo, List.of(change)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        assertThat(git.status(repo).changes()).containsExactlyInAnyOrderElementsOf(changes);
        assertThat(repo.resolve("added.txt")).hasContent("a");
        assertThat(repo.resolve("untracked.txt")).hasContent("u");
    }

    @Test
    void discardOfManyFilesShowsAFewAndPassesAllOnStdin() throws Exception {
        init();
        int count = DefaultGitService.INLINE_PATHS + 5;
        for (int i = 0; i < count; i++) {
            write(String.format("f%02d.txt", i), "original");
        }
        git.commit(repo, git.status(repo).changes(), "initial");
        for (int i = 0; i < count; i++) {
            write(String.format("f%02d.txt", i), "changed");
        }
        List<FileChange> changes = git.status(repo).changes();

        assertThat(git.discardCommands(changes)).containsExactly(
                "git restore --source=HEAD --staged --worktree -- f00.txt f01.txt f02.txt … (+" + (count - 3) + ")");
        git.discard(repo, changes);

        assertThat(git.status(repo).changes()).isEmpty();
    }

    @Test
    void statusIsCleanRightAfterDiscardOfMultiLineFiles() throws Exception {
        init();
        for (int i = 0; i < 5; i++) {
            write("f" + i + ".txt", "line 1\nline 2\nline 3\n");
        }
        git.commit(repo, git.status(repo).changes(), "initial");
        for (int round = 0; round < 5; round++) {
            for (int i = 0; i < 5; i++) {
                write("f" + i + ".txt", "line 1\nchanged " + round + "\nline 3\n");
            }
            assertThat(git.status(repo).changes()).hasSize(5);

            git.discard(repo, git.status(repo).changes());

            assertThat(git.status(repo).changes()).as("round %d", round).isEmpty();
        }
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
    }

    private void write(String path, String text) throws Exception {
        Files.writeString(repo.resolve(path), text, StandardCharsets.UTF_8);
    }
}
