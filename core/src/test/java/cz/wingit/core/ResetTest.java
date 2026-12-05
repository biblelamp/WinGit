package cz.wingit.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.StoredConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cz.wingit.core.cli.GitCli;
import cz.wingit.core.reflog.LostWorkEvent;
import cz.wingit.core.reflog.ResetMode;
import cz.wingit.core.status.ChangeType;
import cz.wingit.core.status.FileChange;

class ResetTest {

    @TempDir
    Path repo;

    private final GitService git = new DefaultGitService(new GitCli());
    private String first;
    private String second;

    @Test
    void mixedKeepsTheChangesUnstaged() throws Exception {
        init();

        git.reset(repo, first, ResetMode.MIXED);

        assertThat(head()).isEqualTo(first);
        assertThat(repo.resolve("a.txt")).hasContent("two\n");
        assertThat(git.status(repo).changes()).singleElement().satisfies(c -> {
            assertThat(c.staged()).isNull();
            assertThat(c.unstaged()).isEqualTo(ChangeType.MODIFIED);
        });
    }

    @Test
    void softKeepsTheChangesStaged() throws Exception {
        init();

        git.reset(repo, first, ResetMode.SOFT);

        assertThat(head()).isEqualTo(first);
        assertThat(git.status(repo).changes()).singleElement()
                .satisfies(c -> assertThat(c.staged()).isEqualTo(ChangeType.MODIFIED));
    }

    @Test
    void hardDeletesTrackedChangesButKeepsUntrackedFilesAndTheReflogKeepsTheCommit() throws Exception {
        init();
        Files.writeString(repo.resolve("a.txt"), "edit\n", StandardCharsets.UTF_8);
        Files.writeString(repo.resolve("new.txt"), "untracked\n", StandardCharsets.UTF_8);

        assertThat(ResetMode.lostByHard(git.status(repo).changes())).containsExactly("a.txt");

        git.reset(repo, first, ResetMode.HARD);

        assertThat(head()).isEqualTo(first);
        assertThat(repo.resolve("a.txt")).hasContent("one\n");
        assertThat(repo.resolve("new.txt")).hasContent("untracked\n");
        assertThat(git.lostWork(repo, 10).get(0)).satisfies(e -> {
            assertThat(e.kind()).isEqualTo(LostWorkEvent.Kind.RESET);
            assertThat(e.before()).isEqualTo(second);
            assertThat(e.causedLoss()).isTrue();
        });
    }

    @Test
    void hardLossesIncludeStagedNewFiles() {
        List<FileChange> changes = List.of(
                new FileChange("added.txt", ChangeType.ADDED, null),
                new FileChange("edited.txt", null, ChangeType.MODIFIED),
                new FileChange("untracked.txt", null, ChangeType.UNTRACKED));

        assertThat(ResetMode.lostByHard(changes)).containsExactly("added.txt", "edited.txt");
    }

    private String head() {
        return git.recentCommits(repo, 1).get(0).id();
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
        commit("one\n", "first");
        first = head();
        commit("two\n", "second");
        second = head();
    }

    private void commit(String content, String message) throws Exception {
        Files.writeString(repo.resolve("a.txt"), content, StandardCharsets.UTF_8);
        git.commit(repo, git.status(repo).changes(), message);
    }
}
