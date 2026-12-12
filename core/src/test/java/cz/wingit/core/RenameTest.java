package cz.wingit.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.StoredConfig;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import cz.wingit.core.cli.GitCli;
import cz.wingit.core.diff.FileDiff;
import cz.wingit.core.status.ChangeType;
import cz.wingit.core.status.FileChange;

/**
 * A file moved, staged (like {@code git mv}) or only in the working tree, is one renamed entry, and every action
 * handles both paths; also when the name changes only in letter case.
 */
class RenameTest {

    private static final String CONTENT = "line 1\nline 2\nline 3\nline 4\nline 5\nline 6\nline 7\nline 8\n";

    @TempDir
    Path repo;

    private final GitService git = new DefaultGitService(new GitCli());

    @BeforeEach
    void commitOriginal() throws Exception {
        git.init(repo);
        try (Git jgit = Git.open(repo.toFile())) {
            StoredConfig config = jgit.getRepository().getConfig();
            config.setString("user", null, "name", "Test");
            config.setString("user", null, "email", "test@example.invalid");
            config.setBoolean("commit", null, "gpgsign", false);
            config.setString("core", null, "hooksPath", "no-hooks");
            config.save();
        }
        write("old/Dialog.java", CONTENT);
        write("other.txt", "other");
        git.commit(repo, git.status(repo).changes(), "initial");
    }

    @Test
    void stagedMoveIsReportedAsOneRename() throws Exception {
        moveAndStage();

        assertThat(git.status(repo).changes()).containsExactly(
                FileChange.renamed("old/Dialog.java", "common/Dialog.java", null));

        write("common/Dialog.java", CONTENT + "line 9\n");
        assertThat(git.status(repo).changes()).containsExactly(
                FileChange.renamed("old/Dialog.java", "common/Dialog.java", ChangeType.MODIFIED));
    }

    @Test
    void unstagedMoveIsOneRenameInTheWorkingTree() throws Exception {
        move();

        assertThat(git.status(repo).changes()).containsExactly(
                FileChange.renamedInWorkingTree("old/Dialog.java", "common/Dialog.java"));
    }

    @Test
    void unrelatedNewFileIsNotARename() throws Exception {
        Files.delete(repo.resolve("old/Dialog.java"));
        write("notes.txt", "something else entirely\n");

        assertThat(git.status(repo).changes()).containsExactly(
                new FileChange("notes.txt", null, ChangeType.UNTRACKED),
                new FileChange("old/Dialog.java", null, ChangeType.DELETED));
    }

    @Test
    void renameInTheWorkingTreeIsStagedAsARename() throws Exception {
        move();
        write("common/Dialog.java", CONTENT + "line 9\n");

        git.stage(repo, git.status(repo).changes());

        assertThat(git.status(repo).changes()).containsExactly(
                FileChange.renamed("old/Dialog.java", "common/Dialog.java", null));
    }

    @Test
    void diffOfARenameInTheWorkingTreeComparesWithTheOriginal() throws Exception {
        move();
        write("common/Dialog.java", CONTENT + "line 9\n");

        FileDiff diff = git.fileDiff(repo, git.status(repo).changes().get(0));

        assertThat(diff.left().text()).isEqualTo(CONTENT);
        assertThat(diff.right().text()).isEqualTo(CONTENT + "line 9\n");
    }

    @Test
    void commitOfARenameInTheWorkingTree() throws Exception {
        move();
        write("other.txt", "not selected");
        git.stage(repo, List.of(new FileChange("other.txt", null, ChangeType.MODIFIED)));

        git.commit(repo, List.of(FileChange.renamedInWorkingTree("old/Dialog.java", "common/Dialog.java")),
                "move dialog");

        assertThat(git.status(repo).changes()).containsExactly(
                new FileChange("other.txt", ChangeType.MODIFIED, null));
        assertThat(headPaths()).containsExactly("common/Dialog.java", "other.txt");
    }

    @Test
    void discardOfARenameInTheWorkingTreeMovesTheFileBack() throws Exception {
        move();
        write("common/Dialog.java", CONTENT + "changed after the move\n");

        git.discard(repo, git.status(repo).changes());

        assertThat(git.status(repo).isClean()).isTrue();
        assertThat(repo.resolve("old/Dialog.java")).hasContent(CONTENT.strip());
        assertThat(repo.resolve("common/Dialog.java")).doesNotExist();
    }

    @ParameterizedTest
    @ValueSource(strings = {"notes.txt", "заметки.txt"})
    void nameChangedOnlyInLetterCase(String name) throws Exception {
        String renamed = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        write(name, "text\n");
        git.commit(repo, git.status(repo).changes(), "add " + name);

        renameOnDisk(name, renamed);
        FileChange rename = FileChange.renamedInWorkingTree(name, renamed);
        assertThat(git.status(repo).changes()).containsExactly(rename);

        git.discard(repo, List.of(rename));
        assertThat(git.status(repo).isClean()).isTrue();
        assertThat(namesOnDisk()).contains(name).doesNotContain(renamed);

        renameOnDisk(name, renamed);
        write("other.txt", "not selected");
        git.stage(repo, List.of(new FileChange("other.txt", null, ChangeType.MODIFIED)));
        git.commit(repo, List.of(rename), "rename " + name);

        assertThat(headPaths()).containsExactlyInAnyOrder("old/Dialog.java", "other.txt", renamed);
        assertThat(git.status(repo).changes()).containsExactly(
                new FileChange("other.txt", ChangeType.MODIFIED, null));
    }

    @Test
    void commitLeavesOutAFileCreatedAgainAtTheOriginalPath() throws Exception {
        moveAndStage();
        write("old/Dialog.java", "a new file");

        git.commit(repo, List.of(rename()), "move dialog");

        assertThat(headPaths()).containsExactly("common/Dialog.java", "other.txt");
        assertThat(git.status(repo).changes()).containsExactly(
                new FileChange("old/Dialog.java", null, ChangeType.UNTRACKED));
    }

    @Test
    void fileCreatedAgainAtTheOriginalPathStaysUntracked() throws Exception {
        moveAndStage();
        write("old/Dialog.java", "a new file");

        assertThat(git.status(repo).changes()).containsExactly(
                FileChange.renamed("old/Dialog.java", "common/Dialog.java", null),
                new FileChange("old/Dialog.java", null, ChangeType.UNTRACKED));
    }

    @Test
    void diffComparesTheOriginalWithTheMovedFile() throws Exception {
        moveAndStage();

        FileDiff diff = git.fileDiff(repo, rename());

        assertThat(diff.left().exists()).isTrue();
        assertThat(diff.left().text()).isEqualTo(CONTENT);
        assertThat(diff.right().text()).isEqualTo(CONTENT);
    }

    @Test
    void unstageUndoesBothSidesOfTheRename() throws Exception {
        moveAndStage();

        git.unstage(repo, List.of(rename()));

        assertThat(git.status(repo).changes()).containsExactly(
                FileChange.renamedInWorkingTree("old/Dialog.java", "common/Dialog.java"));
    }

    @Test
    void commitIncludesTheDeletionOfTheOriginal() throws Exception {
        moveAndStage();
        write("other.txt", "not selected");

        git.commit(repo, List.of(rename()), "move dialog");

        assertThat(git.status(repo).changes()).containsExactly(
                new FileChange("other.txt", null, ChangeType.MODIFIED));
        assertThat(inHead("common/Dialog.java")).isTrue();
        assertThat(inHead("old/Dialog.java")).isFalse();
    }

    @Test
    void discardMovesTheFileBack() throws Exception {
        moveAndStage();
        write("common/Dialog.java", CONTENT + "changed after the move\n");

        assertThat(git.status(repo).changes()).noneMatch(GitService::isNew); // a rename is not a new file

        git.discard(repo, git.status(repo).changes());

        assertThat(git.status(repo).isClean()).isTrue();
        assertThat(repo.resolve("old/Dialog.java")).hasContent(CONTENT.strip());
        assertThat(repo.resolve("common/Dialog.java")).doesNotExist();
    }

    private void moveAndStage() throws Exception {
        move();
        git.stage(repo, git.status(repo).changes());
    }

    private void move() throws Exception {
        Files.createDirectories(repo.resolve("common"));
        Files.move(repo.resolve("old/Dialog.java"), repo.resolve("common/Dialog.java"));
    }

    /** Through a temporary name: on a file system that ignores letter case a direct move may do nothing. */
    private void renameOnDisk(String from, String to) throws Exception {
        Path temporary = repo.resolve(from + ".moving");
        Files.move(repo.resolve(from), temporary);
        Files.move(temporary, repo.resolve(to));
    }

    private List<String> namesOnDisk() throws Exception {
        try (Stream<Path> files = Files.list(repo)) {
            return files.map(p -> p.getFileName().toString()).toList();
        }
    }

    private List<String> headPaths() throws Exception {
        List<String> paths = new ArrayList<>();
        try (Git jgit = Git.open(repo.toFile()); TreeWalk walk = new TreeWalk(jgit.getRepository())) {
            walk.addTree(jgit.getRepository().resolve("HEAD^{tree}"));
            walk.setRecursive(true);
            while (walk.next()) {
                paths.add(walk.getPathString());
            }
        }
        return paths;
    }

    private FileChange rename() {
        return git.status(repo).changes().stream()
                .filter(c -> c.staged() == ChangeType.RENAMED).findFirst().orElseThrow();
    }

    private boolean inHead(String path) throws Exception {
        try (Git jgit = Git.open(repo.toFile());
             TreeWalk walk = TreeWalk.forPath(jgit.getRepository(), path,
                     jgit.getRepository().resolve("HEAD^{tree}"))) {
            return walk != null;
        }
    }

    private void write(String path, String text) throws Exception {
        Path file = repo.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }
}
