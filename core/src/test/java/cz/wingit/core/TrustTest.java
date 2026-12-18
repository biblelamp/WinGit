package cz.wingit.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import cz.wingit.core.merge.MergeConflicts;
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

    @Test
    void mergeDriversOfAnUntrustedRepositoryDoNotRunWhenAMergeIsTriedInAdvance() throws Exception {
        GitService git = new DefaultGitService(cli);
        Path repo = divergedRepository("merging");
        Path marker = repo.resolve("ran");
        cli.run(repo, List.of("config", "merge.probe.driver", "mkdir ran"));
        Files.writeString(repo.resolve(".git/info/attributes"), "*.txt merge=probe\n", StandardCharsets.UTF_8);

        assertThat(git.untrustedCommandSettings(repo)).containsExactly("merge.probe.driver");
        MergeConflicts conflicts = git.mergeConflicts(repo, "other");
        assertThat(conflicts.certainty()).isEqualTo(MergeConflicts.Certainty.LIKELY);
        assertThat(conflicts.files()).containsExactly("a.txt");
        assertThat(marker).doesNotExist();

        git.trustRepository(repo);
        assertThat(git.mergeConflicts(repo, "other").certainty()).isEqualTo(MergeConflicts.Certainty.EXACT);
        assertThat(marker).exists();
    }

    @Test
    void filtersOfAnUntrustedRepositoryDoNotRunWhenASwitchIsPredicted() throws Exception {
        GitService git = new DefaultGitService(cli);
        Path repo = divergedRepository("switching");
        Path marker = repo.resolve("ran");
        cli.run(repo, List.of("config", "filter.probe.clean", "mkdir ran"));
        Files.writeString(repo.resolve(".git/info/attributes"), "*.txt filter=probe\n", StandardCharsets.UTF_8);
        Files.writeString(repo.resolve("a.txt"), "local\n", StandardCharsets.UTF_8);

        assertThat(git.predictSwitchClashes(repo, "other", null)).isEmpty();
        assertThat(marker).doesNotExist();

        git.trustRepository(repo);
        git.predictSwitchClashes(repo, "other", null);
        assertThat(marker).exists();
    }

    @Test
    void linkedWorkTreeIsNotFetchedInTheBackgroundWithCommandsOfItsMainRepository() throws Exception {
        GitService git = new DefaultGitService(cli);
        Path repo = divergedRepository("main");
        Path linked = tempDir.resolve("linked");
        cli.run(repo, List.of("worktree", "add", "-q", linked.toString(), "other"));
        Path marker = tempDir.resolve("ran");
        cli.run(repo, List.of("remote", "add", "origin", "ssh://host.invalid/repo"));
        cli.run(repo, List.of("config", "core.sshCommand", makeDirectory(marker)));

        assertThat(git.untrustedCommandSettings(linked)).containsExactly("core.sshCommand");
        assertThat(git.fetchInBackground(linked)).isFalse();
        assertThat(marker).doesNotExist();

        git.trustRepository(linked);
        assertThatThrownBy(() -> git.fetchInBackground(linked)).isInstanceOf(GitException.class);
        assertThat(marker).exists();
    }

    @Test
    void submodulesOfAnUntrustedRepositoryAreNotFetchedInTheBackground() throws Exception {
        GitService git = new DefaultGitService(cli);
        Path library = divergedRepository("library");
        Path server = divergedRepository("server");
        Path repo = tempDir.resolve("clone");
        cli.run(tempDir, List.of("clone", "-q", server.toString(), repo.toString()));
        cli.run(repo, List.of("-c", "protocol.file.allow=always", "submodule", "--quiet", "add",
                library.toString().replace('\\', '/'), "lib"));
        cli.run(repo, List.of("config", "fetch.recurseSubmodules", "true"));
        Path marker = tempDir.resolve("ran");
        cli.run(repo.resolve("lib"), List.of("config", "remote.origin.uploadpack", makeDirectory(marker)));

        git.fetchInBackground(repo);
        assertThat(marker).doesNotExist();

        git.trustRepository(repo);
        assertThatThrownBy(() -> git.fetchInBackground(repo)).isInstanceOf(GitException.class);
        assertThat(marker).exists();
    }

    /** A shell command that creates {@code directory}; Git appends arguments, which the {@code :} takes. */
    private static String makeDirectory(Path directory) {
        return "mkdir '" + directory.toString().replace('\\', '/') + "'; :";
    }

    /** Branches {@code main} (current) and {@code other} that both changed {@code a.txt}. */
    private Path divergedRepository(String name) throws Exception {
        Path repo = Files.createDirectory(tempDir.resolve(name));
        cli.run(repo, List.of("init", "-q", "--initial-branch=main"));
        commit(repo, "base\n");
        cli.run(repo, List.of("branch", "other"));
        commit(repo, "main\n");
        cli.run(repo, List.of("switch", "-q", "other"));
        commit(repo, "other\n");
        cli.run(repo, List.of("switch", "-q", "main"));
        Files.createDirectories(repo.resolve(".git/info"));
        return repo;
    }

    private void commit(Path repo, String content) throws Exception {
        Files.writeString(repo.resolve("a.txt"), content, StandardCharsets.UTF_8);
        cli.run(repo, List.of("add", "."));
        cli.run(repo, List.of("-c", "user.name=Test", "-c", "user.email=test@example.invalid",
                "-c", "commit.gpgsign=false", "commit", "-q", "-m", "change"));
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
