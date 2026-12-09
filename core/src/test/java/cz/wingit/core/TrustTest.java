package cz.wingit.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.StoredConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cz.wingit.core.cli.GitCli;
import cz.wingit.core.repo.TrustedRepositories;

class TrustTest {

    @TempDir
    Path tempDir;

    private final GitCli cli = new GitCli();

    @Test
    void filtersOfAnUntrustedRepositoryDoNotRunWhenTheStatusIsRead() throws Exception {
        Path list = tempDir.resolve("trusted.txt");
        GitService git = new DefaultGitService(cli, TrustedRepositories.load(list));
        Path repo = downloadedRepository();
        Path marker = repo.resolve("ran");

        assertThat(git.untrustedCommandSettings(repo)).containsExactly("filter.probe");
        git.status(repo);
        assertThat(marker).doesNotExist();

        git.trustRepository(repo);
        assertThat(git.isTrustedRepository(repo)).isTrue();
        assertThat(git.untrustedCommandSettings(repo)).isEmpty();
        touch(repo.resolve("a.txt"));
        git.status(repo);
        assertThat(marker).exists(); // trusted: Git's own behavior

        // the choice is kept for the next run, and forgotten when the repository is removed
        assertThat(TrustedRepositories.load(list).isTrusted(repo)).isTrue();
        git.forgetTrust(repo);
        assertThat(git.isTrustedRepository(repo)).isFalse();
        assertThat(TrustedRepositories.load(list).isTrusted(repo)).isFalse();
        assertThat(git.untrustedCommandSettings(repo)).containsExactly("filter.probe");
    }

    /** A repository with a clean filter that creates the directory {@code ran} in it, its file not matching the index. */
    private Path downloadedRepository() throws Exception {
        Path repo = Files.createDirectory(tempDir.resolve("downloaded"));
        cli.run(repo, List.of("init", "-q", "--initial-branch=main"));
        Files.writeString(repo.resolve("a.txt"), "hello\n", StandardCharsets.UTF_8);
        Files.writeString(repo.resolve(".gitattributes"), "*.txt filter=probe\n", StandardCharsets.UTF_8);
        cli.run(repo, List.of("add", "."));
        cli.run(repo, List.of("-c", "user.name=Test", "-c", "user.email=test@example.invalid",
                "-c", "commit.gpgsign=false", "commit", "-q", "-m", "first"));
        try (Git jgit = Git.open(repo.toFile())) {
            StoredConfig config = jgit.getRepository().getConfig();
            // JGit runs the filter in the work tree, through cmd.exe on Windows (sh when cygpath is on the
            // PATH): no path in the command, as cmd takes "/" for an option and quotes do not survive sh -c
            config.setString("filter", "probe", "clean", "mkdir ran");
            config.save();
        }
        touch(repo.resolve("a.txt")); // like files unpacked from an archive: the content must be compared
        return repo;
    }

    private static void touch(Path file) throws Exception {
        Files.setLastModifiedTime(file, FileTime.from(Instant.now().plusSeconds(60)));
    }
}
