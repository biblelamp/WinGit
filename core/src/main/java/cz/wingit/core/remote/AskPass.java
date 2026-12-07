package cz.wingit.core.remote;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import cz.wingit.core.GitException;

/**
 * Passes {@link Credentials} to a {@code git} process without putting the password on the command line
 * or on disk: the user name goes to Git as {@code credential.username}, so Git asks only for the password,
 * and a small {@code GIT_ASKPASS} program prints it from an environment variable of that process only.
 * It never reads its argument: Git's prompt contains the remote URL, which someone else controls.
 * On Windows that program is {@code WinGit.exe} itself, which only prints the password when Git starts it
 * so ({@link AskPassMain}): a {@code .cmd} script would always be started through {@code cmd.exe}, which
 * parses the whole command line, the prompt included, before the script runs. Only where WinGit does not
 * run from its launcher (from the sources) or the launcher does not answer, a {@code .cmd} script stands
 * in. Stored credential helpers are switched off for the call, so stale saved credentials do not take precedence over what the user just entered.
 */
public final class AskPass {

    static final String PASSWORD_VARIABLE = "WINGIT_ASKPASS_PASSWORD";
    /** The launcher jpackage builds; started by Git with {@link #PASSWORD_VARIABLE} set, it is the askpass. */
    static final String LAUNCHER = "WinGit.exe";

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
    /** The {@link #LAUNCHER} this WinGit runs in, once looked for; empty if none or if it does not answer. */
    private static Optional<Path> windowsProgram;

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
                "GIT_ASKPASS", program(posix).toString(),
                PASSWORD_VARIABLE, credentials.password(),
                "GCM_INTERACTIVE", "never");
    }

    /** {@link #gitOptions(Credentials)} followed by {@code args}. */
    public static List<String> withOptions(Credentials credentials, List<String> args) {
        List<String> all = new ArrayList<>(gitOptions(credentials));
        all.addAll(args);
        return all;
    }

    /**
     * What Git runs for the password: on Windows the {@link #LAUNCHER} WinGit runs in, if any,
     * otherwise (and for {@code posix}) the script of {@link #script(boolean)}.
     */
    static Path program(boolean posix) {
        if (!posix) {
            Optional<Path> program = windowsProgram();
            if (program.isPresent()) {
                return program.get();
            }
        }
        return script(posix);
    }

    private static synchronized Optional<Path> windowsProgram() {
        if (windowsProgram == null) {
            windowsProgram = isWindows()
                    ? launcher(Optional.ofNullable(System.getProperty("jpackage.app-path")),
                            ProcessHandle.current().info().command()).filter(AskPass::answers)
                    : Optional.empty();
        }
        return windowsProgram;
    }

    /**
     * Whether {@code program} runs and prints the password it is given, checked once before it is used:
     * if not (blocked by an application control policy, an unexpected launcher), the sign-in still works
     * with the script.
     */
    static boolean answers(Path program) {
        String probe = "wingit-askpass-probe";
        try {
            ProcessBuilder builder = new ProcessBuilder(program.toString(), "Password: ")
                    .redirectError(ProcessBuilder.Redirect.DISCARD);
            builder.environment().put(PASSWORD_VARIABLE, probe);
            Process process = builder.start();
            process.getOutputStream().close();
            // first wait, then read: a program that never ends must not block the sign-in
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return false;
            }
            byte[] output = process.getInputStream().readNBytes(256);
            return process.exitValue() == 0 && new String(output, StandardCharsets.UTF_8).strip().equals(probe);
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /**
     * The {@link #LAUNCHER} this JVM runs in: {@code appPath} (the {@code jpackage.app-path} property that
     * the launcher sets), else the program of this process if it is the launcher (not {@code java.exe}).
     */
    static Optional<Path> launcher(Optional<String> appPath, Optional<String> command) {
        try {
            return appPath.or(() -> command).map(Path::of).map(Path::toAbsolutePath)
                    .filter(path -> path.getFileName().toString().equalsIgnoreCase(LAUNCHER))
                    .filter(Files::isRegularFile);
        } catch (RuntimeException e) {
            return Optional.empty(); // not a valid path
        }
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
