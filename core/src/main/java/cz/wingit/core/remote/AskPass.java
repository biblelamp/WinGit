package cz.wingit.core.remote;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import cz.wingit.core.GitException;

/**
 * Passes {@link Credentials} to a {@code git} process without putting the password on the command line
 * or on disk: the user name goes to Git as {@code credential.username}, so Git asks only for the password,
 * and a small {@code GIT_ASKPASS} script echoes it from an environment variable of that process only.
 * The script never reads its argument: Git's prompt contains the remote URL, which someone else controls,
 * and expanding it in a {@code .cmd} script could run commands. Stored credential helpers are switched off
 * for the call, so stale saved credentials do not take precedence over what the user just entered.
 */
public final class AskPass {

    static final String PASSWORD_VARIABLE = "WINGIT_ASKPASS_PASSWORD";

    /**
     * Delayed expansion prints the value literally (also {@code & | < > ^ % !}); code page 65001 keeps
     * non-ASCII as UTF-8. No {@code %1}, {@code %*} or other argument expansion.
     */
    private static final String WINDOWS_SCRIPT = String.join("\r\n",
            "@echo off",
            "setlocal EnableDelayedExpansion",
            "chcp 65001 >nul",
            "echo(!" + PASSWORD_VARIABLE + "!",
            "");

    private static final String POSIX_SCRIPT = String.join("\n",
            "#!/bin/sh",
            "printf '%s\n' \"$" + PASSWORD_VARIABLE + "\"",
            "");

    /** The scripts once created: index 0 for Windows ({@code .cmd}), 1 for POSIX shells. */
    private static final Path[] SCRIPTS = new Path[2];

    private AskPass() {
    }

    /**
     * Git options (must precede the subcommand) that disable configured credential helpers and give Git
     * the user name, so it asks the script only for the password.
     */
    public static List<String> gitOptions(Credentials credentials) {
        return List.of("-c", "credential.helper=", "-c", "credential.username=" + credentials.username());
    }

    /**
     * Environment for an attempt without entered credentials: saved credentials (Git Credential
     * Manager, other helpers) are used, but GCM shows no window of its own; if nothing is saved the
     * command fails with an authentication error and WinGit asks with its own sign-in dialog.
     */
    public static Map<String, String> storedOnlyEnvironment() {
        return Map.of("GCM_INTERACTIVE", "never");
    }

    /** Environment that makes Git answer its password prompt with the password of {@code credentials}. */
    public static Map<String, String> environment(Credentials credentials) {
        return environment(credentials, !isWindows());
    }

    /**
     * {@link #environment(Credentials)} for a Git that runs the script with a POSIX shell ({@code posix}),
     * also on Windows: the Linux {@code git} in WSL gets the script through {@code /mnt/c/...}.
     */
    public static Map<String, String> environment(Credentials credentials, boolean posix) {
        return Map.of(
                "GIT_ASKPASS", script(posix).toString(),
                PASSWORD_VARIABLE, credentials.password(),
                "GCM_INTERACTIVE", "never");
    }

    /** {@link #gitOptions(Credentials)} followed by {@code args}. */
    public static List<String> withOptions(Credentials credentials, List<String> args) {
        List<String> all = new ArrayList<>(gitOptions(credentials));
        all.addAll(args);
        return all;
    }

    /** The script for this system; see {@link #script(boolean)}. */
    static Path script() {
        return script(!isWindows());
    }

    /**
     * The script is created once per run in the temp folder and removed on exit: a {@code .cmd} file, or with
     * {@code posix} a {@code .sh} file with LF line ends. On Windows the POSIX script needs no execute
     * permission: WSL shows files of Windows drives as executable.
     */
    static synchronized Path script(boolean posix) {
        int index = posix ? 1 : 0;
        if (SCRIPTS[index] != null && Files.isRegularFile(SCRIPTS[index])) {
            return SCRIPTS[index];
        }
        try {
            Path file = Files.createTempFile("wingit-askpass-", posix ? ".sh" : ".cmd");
            Files.writeString(file, posix ? POSIX_SCRIPT : WINDOWS_SCRIPT, StandardCharsets.US_ASCII);
            if (posix && !isWindows() && !file.toFile().setExecutable(true, true)) {
                throw new IOException("cannot make " + file + " executable");
            }
            file.toFile().deleteOnExit();
            SCRIPTS[index] = file;
            return file;
        } catch (IOException e) {
            throw new GitException("Cannot prepare credential prompt script: " + e.getMessage(), e);
        }
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }
}
