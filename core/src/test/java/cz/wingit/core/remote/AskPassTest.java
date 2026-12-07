package cz.wingit.core.remote;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cz.wingit.core.cli.GitCli;
import cz.wingit.core.cli.GitResult;

class AskPassTest {

    @TempDir
    Path tempDir;

    @Test
    void gitReceivesUserNameAndPasswordFromScript() {
        // 'git credential fill' prompts through GIT_ASKPASS exactly like a push or fetch over HTTPS.
        Credentials credentials = new Credentials("joe", "p&a|s^s%PATH%!x<y>\"z\" ěščř");

        GitResult result = new GitCli().run(tempDir, AskPass.withOptions(credentials, List.of("credential", "fill")), null,
                AskPass.environment(credentials), "protocol=https\nhost=example.invalid\n\n");

        assertThat(result.stdout().lines())
                .contains("username=joe", "password=" + credentials.password());
    }

    @Test
    void posixScriptForWslHasLfLineEndsOnEverySystem() throws Exception {
        Path script = AskPass.script(true);

        assertThat(script.getFileName().toString()).endsWith(".sh");
        assertThat(Files.readString(script)).startsWith("#!/bin/sh\n").doesNotContain("\r");
        assertThat(AskPass.environment(new Credentials("joe", "pw"), true))
                .containsEntry("GIT_ASKPASS", script.toString());
    }

    @Test
    void promptFromTheRemoteUrlIsNeverRunAsCommands() {
        // Git builds its prompt from the URL, which someone else controls. Current Git percent-encodes the
        // user name in it; the script must not depend on that, so it ignores its argument altogether.
        Credentials credentials = new Credentials("joe", "secret");
        String hostile = "x\"&echo pwned>pwned.txt&\"";

        GitResult result = new GitCli().run(tempDir, AskPass.withOptions(credentials, List.of("credential", "fill")),
                null, AskPass.environment(credentials),
                "protocol=https\nhost=example.invalid\nusername=" + hostile + "\n\n");

        assertThat(result.stdout().lines()).contains("password=secret");
        assertThat(Files.exists(tempDir.resolve("pwned.txt"))).isFalse();
    }

    @Test
    void userNameGoesToGitAsConfigNotThroughTheScript() {
        assertThat(AskPass.gitOptions(new Credentials("joe", "secret")))
                .containsExactly("-c", "credential.helper=", "-c", "credential.username=joe")
                .noneMatch(option -> option.contains("secret"));
    }

    @Test
    void toStringHidesPassword() {
        assertThat(new Credentials("joe", "secret").toString()).doesNotContain("secret").contains("joe");
    }

    @Test
    void recognizesAuthenticationFailures() {
        assertThat(AuthFailures.isAuthenticationFailure(
                "fatal: could not read Username for 'https://github.com': terminal prompts disabled")).isTrue();
        assertThat(AuthFailures.isAuthenticationFailure(
                "remote: Invalid username or password.\nfatal: Authentication failed for 'https://x/y.git/'"))
                .isTrue();
        assertThat(AuthFailures.isAuthenticationFailure(
                "fatal: unable to access 'https://x/': The requested URL returned error: 403")).isTrue();
        assertThat(AuthFailures.isAuthenticationFailure(
                "! [rejected]        main -> main (fetch first)")).isFalse();
        assertThat(AuthFailures.isAuthenticationFailure(
                "fatal: Cannot prompt because user interactivity has been disabled.")).isTrue();
        assertThat(AuthFailures.isAuthenticationFailure(null)).isFalse();
    }

    @Test
    void theLauncherIsFoundOnlyWhenWinGitRunsInIt() throws Exception {
        Path launcher = Files.createFile(tempDir.resolve(AskPass.LAUNCHER));
        Path java = Files.createFile(tempDir.resolve("java.exe"));

        assertThat(AskPass.launcher(Optional.of(launcher.toString()), Optional.empty())).contains(launcher);
        assertThat(AskPass.launcher(Optional.empty(), Optional.of(launcher.toString()))).contains(launcher);
        // run from the sources: java.exe is no askpass
        assertThat(AskPass.launcher(Optional.empty(), Optional.of(java.toString()))).isEmpty();
        assertThat(AskPass.launcher(Optional.of(tempDir.resolve("gone/WinGit.exe").toString()), Optional.empty()))
                .isEmpty();
    }

    @Test
    void aProgramThatDoesNotAnswerIsNotUsed() throws Exception {
        // not a program at all (as one Windows refuses to start): the script is used instead
        Path fake = Files.writeString(tempDir.resolve(AskPass.LAUNCHER), "not a program");

        assertThat(AskPass.answers(fake)).isFalse();
        assertThat(AskPass.answers(tempDir.resolve("missing.exe"))).isFalse();
    }

    @Test
    void askPassMainPrintsThePasswordAsUtf8() throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();

        AskPassMain.write("p&a|s ěščř", out);

        assertThat(out.toString(java.nio.charset.StandardCharsets.UTF_8)).isEqualTo("p&a|s ěščř\n");
    }
}
