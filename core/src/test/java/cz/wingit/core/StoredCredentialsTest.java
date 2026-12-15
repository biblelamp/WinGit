package cz.wingit.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cz.wingit.core.cli.GitCli;
import cz.wingit.core.remote.Credentials;
import cz.wingit.core.repo.TrustedRepositories;

class StoredCredentialsTest {

    private static final String URL = "https://wingit-test.invalid/team/project.git";

    @TempDir
    Path tempDir;

    private final GitCli cli = new GitCli();

    @Test
    void savedPasswordIsReadAndForgotten() throws Exception {
        GitService git = new DefaultGitService(cli, TrustedRepositories.load(tempDir.resolve("trusted.txt")));
        Path store = tempDir.resolve("store.txt");
        Path repo = repositoryWithOnlyAStoreFile(store);
        git.trustRepository(repo); // its own credential.helper names a program

        assertThat(git.storedCredentials(repo, URL)).isEmpty(); // nothing saved: no prompt, just empty

        git.storeCredentials(repo, URL, new Credentials("octo", "glpat-secret&token"));
        assertThat(git.storedCredentials(repo, URL)).contains(new Credentials("octo", "glpat-secret&token"));
        assertThat(git.storedCredentials(repo, "https://other.invalid/x.git")).isEmpty();

        git.forgetCredentials(repo, URL, git.storedCredentials(repo, URL).orElseThrow());
        assertThat(git.storedCredentials(repo, URL)).isEmpty();
        assertThat(Files.readString(store, StandardCharsets.UTF_8)).doesNotContain("secret");
    }

    @Test
    void helperOfAnUntrustedRepositoryIsNotRun() throws Exception {
        GitService git = new DefaultGitService(cli, TrustedRepositories.load(tempDir.resolve("trusted.txt")));
        Path store = tempDir.resolve("store.txt");
        Path repo = repositoryWithOnlyAStoreFile(store);

        assertThatThrownBy(() -> git.storedCredentials(repo, URL)).isInstanceOf(GitException.class);
        assertThatThrownBy(() -> git.forgetCredentials(repo, URL, new Credentials("octo", "x")))
                .isInstanceOf(GitException.class);
        assertThat(store).doesNotExist();
    }

    /**
     * A repository whose credential helpers are only a store file in the temp folder: the test must never
     * read or write the real credential store.
     */
    private Path repositoryWithOnlyAStoreFile(Path store) throws Exception {
        Path repo = Files.createDirectory(tempDir.resolve("repo"));
        cli.run(repo, List.of("init", "-q"));
        cli.run(repo, List.of("config", "--local", "credential.helper", "")); // drops the global helpers
        cli.run(repo, List.of("config", "--local", "--add", "credential.helper",
                "store --file=\"" + store.toString().replace('\\', '/') + "\""));
        return repo;
    }
}
