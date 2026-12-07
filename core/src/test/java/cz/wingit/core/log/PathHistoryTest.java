package cz.wingit.core.log;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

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
        cli.run(repo, List.of("init", "-q"));
        cli.run(repo, List.of("config", "user.name", "Test"));
        cli.run(repo, List.of("config", "user.email", "test@example.invalid"));
        String first = commit("a.txt", "1", "add a");
        String second = commit("src/main/b.txt", "1", "add b");
        String third = commit("a.txt", "2", "change a");
        String fourth = commit("src/main/c.txt", "1", "add c");

        assertThat(git.commitsChanging(repo, "HEAD", "a.txt")).containsExactlyInAnyOrder(first, third);
        assertThat(git.commitsChanging(repo, "HEAD", "src")).containsExactlyInAnyOrder(second, fourth);
        assertThat(git.commitsChanging(repo, "HEAD", " .\\src\\main\\ ")).containsExactlyInAnyOrder(second, fourth);
        assertThat(git.commitsChanging(repo, "HEAD", "src/main/b.txt")).containsExactly(second);
        assertThat(git.commitsChanging(repo, "HEAD", "missing.txt")).isEmpty();
        assertThatThrownBy(() -> git.commitsChanging(repo, "HEAD", "../outside"))
                .isInstanceOf(IllegalArgumentException.class);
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

    private String commit(String path, String content, String message) throws Exception {
        Path file = repo.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        cli.run(repo, List.of("add", "--", path));
        cli.run(repo, List.of("commit", "-q", "-m", message));
        return cli.run(repo, List.of("rev-parse", "HEAD")).stdout().strip();
    }
}
