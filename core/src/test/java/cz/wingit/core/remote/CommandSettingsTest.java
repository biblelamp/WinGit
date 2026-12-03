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
                "[include]",
                "  path = other.cfg",
                ""));

        assertThat(CommandSettings.find(config)).containsExactlyInAnyOrder("core.sshCommand",
                "remote.origin.uploadPack", "filter", "credential.https://host.helper", "protocol.ext.allow",
                "include");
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
