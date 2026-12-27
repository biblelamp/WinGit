package cz.wingit.core.log;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cz.wingit.core.DefaultGitService;
import cz.wingit.core.GitService;
import cz.wingit.core.cli.GitCli;

class PathHistoryTest {

    @TempDir
    Path repo;

    private final GitCli cli = new GitCli();
    private final GitService git = new DefaultGitService(cli);

    @Test
    void findsTheCommitsThatChangedAFileOrAFolder() throws Exception {
        init();
        String first = commit("a.txt", "1", "add a");
        String second = commit("src/main/b.txt", "1", "add b");
        String third = commit("a.txt", "2", "change a");
        String fourth = commit("src/main/c.txt", "1", "add c");

        assertThat(git.commitsChanging(repo, "HEAD", "a.txt").keySet()).containsExactlyInAnyOrder(first, third);
        assertThat(git.commitsChanging(repo, "HEAD", "src").keySet()).containsExactlyInAnyOrder(second, fourth);
        assertThat(git.commitsChanging(repo, "HEAD", " .\\src\\main\\ ").keySet())
                .containsExactlyInAnyOrder(second, fourth);
        assertThat(git.commitsChanging(repo, "HEAD", "src/main/b.txt").keySet()).containsExactly(second);
        assertThat(git.commitsChanging(repo, "HEAD", "missing.txt").keySet()).isEmpty();
        assertThatThrownBy(() -> git.commitsChanging(repo, "HEAD", "../outside"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theHistoryOfAFileGoesOnBeforeItWasRenamedOrMoved() throws Exception {
        init();
        String text = "line one\nline two\nline three\nline four\nline five\n";
        String added = commit("old.txt", text, "add");
        commit("other.txt", "x", "other file");
        String changed = commit("old.txt", text + "line six\n", "change");
        cli.run(repo, List.of("mv", "old.txt", "new.txt"));
        cli.run(repo, List.of("commit", "-q", "-m", "rename"));
        String renamed = head();
        Files.createDirectories(repo.resolve("docs"));
        cli.run(repo, List.of("mv", "new.txt", "docs/moved.txt"));
        cli.run(repo, List.of("commit", "-q", "-m", "move"));
        String moved = head();
        String last = commit("docs/moved.txt", text + "line six\nline seven\n", "change again");

        Map<String, String> history = git.commitsChanging(repo, "HEAD", "docs/moved.txt");

        assertThat(history.keySet()).containsExactlyInAnyOrder(last, moved, renamed, changed, added);
        assertThat(history).containsEntry(last, "docs/moved.txt").containsEntry(moved, "docs/moved.txt")
                .containsEntry(renamed, "new.txt").containsEntry(changed, "old.txt").containsEntry(added, "old.txt");
        // deleted and added again: the deleting commit is shown under the name the file had
        cli.run(repo, List.of("rm", "-q", "docs/moved.txt"));
        cli.run(repo, List.of("commit", "-q", "-m", "delete"));
        String deleted = head();
        String again = commit("docs/moved.txt", text, "add again");
        assertThat(git.commitsChanging(repo, "HEAD", "docs/moved.txt")).containsEntry(deleted, "docs/moved.txt")
                .containsEntry(again, "docs/moved.txt").containsEntry(changed, "old.txt");

        // a folder is not followed: only what was done inside it
        assertThat(git.commitsChanging(repo, "HEAD", "docs")).containsOnlyKeys(moved, last, deleted, again)
                .containsValues("docs");
    }

    @Test
    void anEmptyRepositoryHasNoCommits() {
        cli.run(repo, List.of("init", "-q"));

        assertThat(git.commitsChanging(repo, "HEAD", "a.txt")).isEmpty();
    }

    @Test
    void pathsAreNormalizedAsGitNamesThem() {
        assertThat(PathHistory.normalize("src\\main\\")).hasValue("src/main");
        assertThat(PathHistory.normalize("./README.md")).hasValue("README.md");
        assertThat(PathHistory.normalize("/a//b/")).hasValue("a/b");
        assertThat(PathHistory.normalize("  ")).isEmpty();
        assertThat(PathHistory.normalize(".")).isEmpty();
        assertThat(PathHistory.normalize("a/../../b")).isEmpty();
        assertThat(PathHistory.normalize("a..b/c")).hasValue("a..b/c");
    }

    private void init() {
        cli.run(repo, List.of("init", "-q"));
        cli.run(repo, List.of("config", "user.name", "Test"));
        cli.run(repo, List.of("config", "user.email", "test@example.invalid"));
    }

    private String head() {
        return cli.run(repo, List.of("rev-parse", "HEAD")).stdout().strip();
    }

    private String commit(String path, String content, String message) throws Exception {
        Path file = repo.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        cli.run(repo, List.of("add", "--", path));
        cli.run(repo, List.of("commit", "-q", "-m", message));
        return cli.run(repo, List.of("rev-parse", "HEAD")).stdout().strip();
    }
}
