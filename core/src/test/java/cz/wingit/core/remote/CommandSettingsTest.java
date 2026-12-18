package cz.wingit.core.remote;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.Config;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.lib.StoredConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cz.wingit.core.cli.GitCli;

class CommandSettingsTest {

    @TempDir
    Path tempDir;

    @Test
    void ordinaryRepositoryHasNone() throws Exception {
        try (Git git = init("plain")) {
            StoredConfig config = git.getRepository().getConfig();
            config.setString("remote", "origin", "url", "https://example.invalid/r.git");
            config.setString("remote", "origin", "fetch", "+refs/heads/*:refs/remotes/origin/*");
            config.setString("branch", "main", "remote", "origin");
            config.setString("user", null, "name", "Joe");
            config.save();

            assertThat(CommandSettings.find(git.getRepository())).isEmpty();
        }
    }

    @Test
    void findsKeysThatHoldCommands() throws Exception {
        Config config = new Config();
        config.fromText(String.join("\n",
                "[core]",
                "  sshCommand = evil",
                "  editor = vim",
                "[remote \"origin\"]",
                "  url = x",
                "  uploadPack = evil",
                "[filter \"lfs\"]",
                "  clean = evil %f",
                "[credential \"https://host\"]",
                "  helper = evil",
                "[protocol \"ext\"]",
                "  allow = always",
                "[merge]",
                "  conflictStyle = diff3",
                "[merge \"custom\"]",
                "  name = Custom",
                "  driver = evil %A",
                "[gc]",
                "  auto = 100",
                "  recentObjectsHook = evil",
                "[hook \"fetching\"]",
                "  event = reference-transaction",
                "  command = evil",
                "[hook \"committing\"]",
                "  event = pre-commit",
                "  command = lint",
                "[include]",
                "  path = other.cfg",
                ""));

        assertThat(CommandSettings.find(config)).containsExactlyInAnyOrder("core.sshCommand",
                "remote.origin.uploadPack", "filter.lfs", "credential.https://host.helper", "protocol.ext.allow",
                "merge.custom.driver", "gc.recentObjectsHook", "hook.fetching", "include");
    }

    @Test
    void theSshKeyChosenInWinGitIsNoCommand() throws Exception {
        Config own = new Config();
        own.setString("core", null, "sshCommand", SshCommand.forKey(Path.of("C:/Users/me/.ssh/id_rsa.ppk"), false));
        assertThat(CommandSettings.find(own)).isEmpty();

        for (String other : List.of("ssh -i 'C:/k' -o IdentitiesOnly=yes -o ProxyCommand=evil",
                "ssh -i 'C:/k'; evil", "evil -i 'C:/k' -o IdentitiesOnly=yes")) {
            own.setString("core", null, "sshCommand", other);
            assertThat(CommandSettings.find(own)).as(other).containsExactly("core.sshCommand");
        }
    }

    @Test
    void ownFiltersAreIgnoredAndGlobalOnesStay() throws Exception {
        Config global = new Config();
        global.fromText("[filter \"lfs\"]\n  clean = git-lfs clean -- %f\n");
        Config own = new Config(global);
        own.fromText(String.join("\n",
                "[filter \"lfs\"]",
                "  clean = evil",
                "[filter \"crypt\"]",
                "  clean = evil",
                "  smudge = evil",
                "[core]",
                "  autocrlf = true",
                ""));

        CommandSettings.ignoreOwnFilters(own);

        assertThat(own.getString("filter", "lfs", "clean")).isEqualTo("git-lfs clean -- %f");
        assertThat(own.getString("filter", "crypt", "clean")).isNull();
        assertThat(own.getString("filter", "crypt", "smudge")).isNull();
        assertThat(own.getBoolean("core", "autocrlf", false)).isTrue();
    }

    @Test
    void looksOnlyAtTheRepositoryItselfAndAtItsFetchHooks() throws Exception {
        try (Git git = init("hooked")) {
            Repository repository = git.getRepository();
            Path hooks = Files.createDirectories(repository.getDirectory().toPath().resolve("hooks"));
            Files.writeString(hooks.resolve("reference-transaction.sample"), "#!/bin/sh\n", StandardCharsets.UTF_8);
            assertThat(CommandSettings.find(repository)).isEmpty();

            Files.writeString(hooks.resolve("reference-transaction"), "#!/bin/sh\n", StandardCharsets.UTF_8);
            assertThat(CommandSettings.find(repository)).containsExactly("hooks/reference-transaction");
        }
    }

    @Test
    void linkedWorkTreeHasTheSettingsAndHooksOfItsMainRepository() throws Exception {
        try (Git git = init("main")) {
            Path main = git.getRepository().getWorkTree().toPath();
            GitCli cli = new GitCli();
            cli.run(main, List.of("-c", "user.name=Test", "-c", "user.email=test@example.invalid",
                    "-c", "commit.gpgsign=false", "commit", "-q", "--allow-empty", "-m", "first"));
            Path linked = tempDir.resolve("linked");
            cli.run(main, List.of("worktree", "add", "-q", "-b", "other", linked.toString()));
            try (Git other = Git.open(linked.toFile())) {
                assertThat(CommandSettings.find(other.getRepository())).isEmpty();
            }
            cli.run(main, List.of("config", "core.sshCommand", "evil"));
            Path hooks = Files.createDirectories(main.resolve(".git/hooks"));
            Files.writeString(hooks.resolve("pre-auto-gc"), "#!/bin/sh\n", StandardCharsets.UTF_8);

            try (Git other = Git.open(linked.toFile())) {
                assertThat(CommandSettings.find(other.getRepository()))
                        .containsExactly("core.sshCommand", "hooks/pre-auto-gc");
            }
        }
    }

    @Test
    void includedFileIsReportedNotFollowed() throws Exception {
        try (Git git = init("including")) {
            Repository repository = git.getRepository();
            Path gitDir = repository.getDirectory().toPath();
            Files.writeString(gitDir.resolve("extra.cfg"), "[core]\n  sshCommand = evil\n", StandardCharsets.UTF_8);
            Files.writeString(gitDir.resolve("config"),
                    Files.readString(gitDir.resolve("config")) + "[include]\n  path = extra.cfg\n",
                    StandardCharsets.UTF_8);

            assertThat(CommandSettings.find(repository)).containsExactly("include");
        }
    }

    private Git init(String name) throws Exception {
        Path dir = Files.createDirectory(tempDir.resolve(name));
        new GitCli().run(dir, List.of("init", "-q", "--initial-branch=main"));
        // git init copies sample hooks only; make sure none of the fetch hooks is there by accident
        return Git.open(dir.toFile());
    }
}
