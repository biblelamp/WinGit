package cz.wingit.core.cli;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import cz.wingit.core.GitCancelledException;
import cz.wingit.core.GitCommandException;
import cz.wingit.core.GitException;
import cz.wingit.core.WslUnavailableException;

/**
 * Runs the native {@code git} executable.
 * <p>
 * Every call gets {@code core.quotepath=false} and {@code core.longpaths=true}; output is decoded
 * as UTF-8; Git's messages are in English ({@code LC_MESSAGES=C}); stdin is closed (or receives the given input) and terminal prompts are disabled, so a missing credential fails
 * instead of hanging (Git Credential Manager still shows its own UI).
 * <p>
 * Output is buffered in memory, so this runner is meant for commands with small output
 * (init, clone, commit, ...). Large outputs such as {@code git log} need a streaming variant.
 * <p>
 * With {@link #setWslGit WSL Git} on, a work tree inside a WSL distribution ({@code \\wsl.localhost\...},
 * see {@link WslPath}) is handled by the Linux {@code git} of that distribution through {@code wsl.exe}.
 * The variables that WinGit sets go to Linux through {@code WSLENV}.
 */
public final class GitCli {

    private static final List<String> BASE_OPTIONS = List.of(
            "-c", "core.quotepath=false",
            "-c", "core.longpaths=true");

    private static final long KILL_WAIT_SECONDS = 5;

    /** Variables that every call gets: no terminal prompts, English messages. */
    private static final Map<String, String> BASE_ENVIRONMENT = Map.of(
            "GIT_TERMINAL_PROMPT", "0",
            // Untranslated messages: WinGit recognizes Git's errors by their English text (a localized Git
            // follows the Windows language). Only the messages: file names and contents are not affected.
            "LC_MESSAGES", "C");

    /** The Windows program that runs Linux programs in a WSL distribution, by its full path. */
    static final String WSL_EXECUTABLE = WindowsPrograms.system32("wsl.exe");

    /**
     * Variables whose value is a Windows path: {@code WSLENV} flag {@code /p} tells WSL to change it into the
     * Linux path (also with a custom {@code automount.root}).
     */
    private static final Set<String> WSL_PATH_VARIABLES = Set.of("GIT_ASKPASS");

    /** Changed by {@link #setExecutable}; commands already running keep the one they started with. */
    private volatile String executable;

    /** Changed by {@link #setWslGit}: whether the Linux git runs the commands in WSL work trees. */
    private volatile boolean wslGit;

    private final CommandLog log = new CommandLog();
    /** Log number of the command this thread ran last, for the exception thrown when it failed. */
    private final ThreadLocal<Long> lastLogId = ThreadLocal.withInitial(() -> -1L);

    /** Uses {@code git} from {@code PATH}. */
    public GitCli() {
        this("git");
    }

    public GitCli(String executable) {
        this.executable = executable;
    }

    /** Runs {@code executable} for the commands started from now on ({@code git}: the one on {@code PATH}). */
    public void setExecutable(String executable) {
        this.executable = executable;
    }

    /** Every command this runner starts, for the Git command log. */
    public CommandLog log() {
        return log;
    }

    /** The executable commands are run with, e.g. {@code git} or {@code C:\Git\cmd\git.exe}. */
    public String executable() {
        return executable;
    }

    /**
     * Uses the Linux {@code git} of the WSL distribution for work trees inside that distribution
     * ({@code true}), or the Windows Git for all work trees ({@code false}, the default).
     */
    public void setWslGit(boolean enabled) {
        this.wslGit = enabled;
    }

    public boolean wslGit() {
        return wslGit;
    }

    /** The WSL folder of {@code workDir} if the Linux git runs the commands there; empty: {@link #executable()}. */
    public Optional<WslPath> wslLocation(Path workDir) {
        return wslGit ? WslPath.parse(workDir.toString()) : Optional.empty();
    }

    public GitResult run(Path workDir, List<String> args) {
        return run(workDir, args, null);
    }

    /**
     * Runs {@code git <args>} in the home folder of {@code distro} (with {@code null}: of the default WSL
     * distribution) and waits for it; for commands that need no repository, e.g. {@code --version}.
     *
     * @throws GitCommandException on a non-zero exit code
     * @throws GitException        if {@code wsl.exe} cannot be started
     */
    public GitResult runInWsl(String distro, List<String> args) {
        Invocation invocation = invocation(executable, Optional.of(new WslPath(distro, null)), neutralFolder(),
                args, Map.of(), System.getenv("WSLENV"), neutralFolder());
        GitResult result = execute(invocation, null, null, null, args);
        if (result.exitCode() != 0) {
            throw failure(args, result);
        }
        return result;
    }

    /**
     * The names of the installed WSL distributions ({@code wsl.exe --list --quiet}).
     *
     * @throws WslUnavailableException if {@code wsl.exe} cannot be started or lists no distribution
     */
    public List<String> wslDistributions() {
        ProcessBuilder builder = new ProcessBuilder(WSL_EXECUTABLE, "--list", "--quiet")
                .directory(neutralFolder().toFile()).redirectErrorStream(true);
        builder.environment().put("WSL_UTF8", "1");
        GitResult result;
        try {
            Process process = builder.start();
            process.getOutputStream().close();
            StreamPump out = new StreamPump("wsl-list", process.getInputStream(), null);
            out.start();
            int exitCode = process.waitFor();
            out.join();
            result = new GitResult(exitCode, out.text(), "");
        } catch (IOException e) {
            throw new WslUnavailableException("Cannot start WSL ('" + WSL_EXECUTABLE + "'). Is WSL installed?", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GitCancelledException();
        }
        List<String> distributions = result.exitCode() == 0 ? parseDistributions(result.stdout()) : List.of();
        if (distributions.isEmpty()) {
            throw new WslUnavailableException("WSL has no Linux distribution: " + result.stdout().strip());
        }
        return distributions;
    }

    /** One name per line; also without {@code WSL_UTF8} (UTF-16 read as bytes: NUL characters, a BOM). */
    static List<String> parseDistributions(String output) {
        return output.replace("\0", "").replace("\uFEFF", "").lines().map(String::strip)
                .filter(line -> !line.isEmpty()).toList();
    }

    /**
     * Runs {@code git <args>} in {@code workDir} and waits for it.
     *
     * @param progress receives stderr lines while the process runs (may be {@code null})
     * @throws GitCommandException  on a non-zero exit code
     * @throws GitCancelledException if the calling thread is interrupted; the process is killed
     * @throws GitException          if Git cannot be started
     */
    public GitResult run(Path workDir, List<String> args, Consumer<String> progress) {
        return run(workDir, args, progress, Map.of(), null);
    }

    /**
     * Runs {@code git <args>} in {@code workDir} with extra environment variables and optional input.
     *
     * @param progress    receives stderr lines while the process runs (may be {@code null})
     * @param environment variables added to the inherited environment
     * @param stdin       text written (UTF-8) to the process input before it is closed (may be {@code null})
     * @throws GitCommandException  on a non-zero exit code
     * @throws GitCancelledException if the calling thread is interrupted; the process is killed
     * @throws GitException          if Git cannot be started
     */
    public GitResult run(Path workDir, List<String> args, Consumer<String> progress,
                         Map<String, String> environment, String stdin) {
        GitResult result = execute(workDir, args, progress, environment, stdin);
        if (result.exitCode() != 0) {
            throw failure(args, result);
        }
        return result;
    }

    /**
     * Runs {@code git <args>} like {@link #run(Path, List)}, but also returns (with its output) when Git
     * exits with one of {@code allowedExitCodes}, for commands that report a result by the exit code
     * (e.g. {@code git merge-tree}: 1 means conflicts).
     *
     * @throws GitCommandException on any other non-zero exit code
     */
    public GitResult runAllowing(Path workDir, List<String> args, int... allowedExitCodes) {
        GitResult result = execute(workDir, args, null, Map.of(), null);
        if (result.exitCode() == 0) {
            return result;
        }
        for (int allowed : allowedExitCodes) {
            if (result.exitCode() == allowed) {
                return result;
            }
        }
        throw failure(args, result);
    }

    /**
     * Runs {@code git <args>} and logs it to {@code log}, whatever the exit code; for operations whose
     * steps are shown to the user.
     *
     * @return the logged command (check {@link LoggedCommand#succeeded()})
     * @throws GitCancelledException if the calling thread is interrupted
     * @throws GitException          if Git cannot be started
     */
    public LoggedCommand runLogged(Path workDir, List<String> args, List<LoggedCommand> log) {
        GitResult result = execute(workDir, args, null, Map.of(), null);
        String output = (result.stdout().strip() + "\n" + result.stderr().strip()).strip();
        LoggedCommand command = new LoggedCommand(display(args), result.exitCode(), output);
        log.add(command);
        return command;
    }

    private GitResult execute(Path workDir, List<String> args, Consumer<String> progress,
                              Map<String, String> environment, String stdin) {
        return execute(invocation(executable, wslLocation(workDir), workDir, args, environment,
                System.getenv("WSLENV"), neutralFolder()), progress, stdin, workDir, args);
    }

    /** Runs {@code invocation} and logs it as {@code git <args>} in {@code logDir} (may be {@code null}). */
    private GitResult execute(Invocation invocation, Consumer<String> progress, String stdin,
                              Path logDir, List<String> args) {
        CommandRecord record = log.started(logDir, args);
        lastLogId.set(record.id());
        long startNanos = System.nanoTime();
        ProcessBuilder builder = new ProcessBuilder(invocation.command()).directory(invocation.directory().toFile());
        builder.environment().remove("LANGUAGE");
        builder.environment().putAll(invocation.environment());

        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            String program = invocation.command().get(0);
            String message = program.equals(WSL_EXECUTABLE)
                    ? "Cannot start WSL ('" + WSL_EXECUTABLE + "'). Is WSL installed?"
                    : "Cannot start Git ('" + program + "'). Is Git installed and on PATH?";
            log.finished(record, CommandRecord.State.NOT_STARTED, -1, startNanos, message);
            throw new GitException(message, e);
        }
        StreamPump stdout = new StreamPump("git-stdout", process.getInputStream(), null);
        StreamPump stderr = new StreamPump("git-stderr", process.getErrorStream(), progress);
        stdout.start();
        stderr.start();
        writeInput(process, stdin);

        int exitCode;
        try {
            exitCode = process.waitFor();
            stdout.join();
            stderr.join();
        } catch (InterruptedException e) {
            kill(process);
            Thread.currentThread().interrupt();
            log.finished(record, CommandRecord.State.CANCELLED, -1, startNanos, "");
            throw new GitCancelledException();
        }

        GitResult result = new GitResult(exitCode, stdout.text(), stderr.text());
        log.finished(record, exitCode == 0 ? CommandRecord.State.SUCCEEDED : CommandRecord.State.FAILED, exitCode,
                startNanos, (result.stdout().strip() + "\n" + result.stderr().strip()).strip());
        return result;
    }

    /**
     * What a call starts: the command line, its working folder and the variables added to the inherited
     * environment.
     */
    record Invocation(List<String> command, Path directory, Map<String, String> environment) {
    }

    /**
     * The process that runs {@code git <args>}. Without {@code wsl}: {@code git} in {@code workDir}. With
     * {@code wsl}: {@code wsl.exe -d <distro> --cd <linuxPath> --exec git ...} ({@code --exec}: no shell reads
     * the arguments) in {@code neutralDir}, because a process cannot start in a UNC folder on Windows.
     *
     * @param wsl             the WSL folder to run in; a {@code null} distro means the default one, a
     *                        {@code null} Linux path the home folder
     * @param inheritedWslEnv the {@code WSLENV} of WinGit itself (may be {@code null}); its entries stay
     */
    static Invocation invocation(String git, Optional<WslPath> wsl, Path workDir, List<String> args,
                                 Map<String, String> environment, String inheritedWslEnv, Path neutralDir) {
        Map<String, String> variables = new LinkedHashMap<>(BASE_ENVIRONMENT);
        variables.putAll(environment);
        List<String> command = new ArrayList<>();
        if (wsl.isEmpty()) {
            command.add(git);
            command.addAll(BASE_OPTIONS);
            command.addAll(args);
            return new Invocation(command, workDir, variables);
        }
        command.add(WSL_EXECUTABLE);
        if (wsl.get().distro() != null) {
            command.addAll(List.of("-d", wsl.get().distro()));
        }
        command.addAll(List.of("--cd", wsl.get().linuxPath() != null ? wsl.get().linuxPath() : "~"));
        command.addAll(List.of("--exec", "git"));
        command.addAll(BASE_OPTIONS);
        command.addAll(args);
        variables.put("WSLENV", wslEnv(variables.keySet(), inheritedWslEnv));
        variables.put("WSL_UTF8", "1"); // messages of wsl.exe itself in UTF-8, not UTF-16
        return new Invocation(command, neutralDir, variables);
    }

    /**
     * {@code inherited} with each of {@code names} added (sorted, {@code /p} for paths); a name that
     * {@code inherited} already lists keeps its own flags.
     */
    static String wslEnv(Set<String> names, String inherited) {
        Set<String> entries = new LinkedHashSet<>();
        Set<String> listed = new TreeSet<>();
        if (inherited != null) {
            for (String entry : inherited.split(":")) {
                if (!entry.isBlank()) {
                    entries.add(entry);
                    int slash = entry.indexOf('/');
                    listed.add(slash < 0 ? entry : entry.substring(0, slash));
                }
            }
        }
        for (String name : new TreeSet<>(names)) {
            if (!listed.contains(name)) {
                entries.add(WSL_PATH_VARIABLES.contains(name) ? name + "/p" : name);
            }
        }
        return String.join(":", entries);
    }

    /** A local folder to start {@code wsl.exe} in. */
    private static Path neutralFolder() {
        return Path.of(System.getProperty("user.home"));
    }

    /** Sends {@code stdin} (if any) and closes the input; pumps already drain the outputs. */
    private static void writeInput(Process process, String stdin) {
        try (OutputStream in = process.getOutputStream()) {
            if (stdin != null) {
                in.write(stdin.getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException ignored) {
            // Git exited without reading everything; its exit code and stderr tell why.
        }
    }

    private GitCommandException failure(List<String> args, GitResult result) {
        return new GitCommandException(display(args), result.exitCode(), result.stderr(), lastLogId.get());
    }

    private static String display(List<String> args) {
        return "git " + String.join(" ", args);
    }

    /** Kills git and its helpers (e.g. git-remote-https) and waits briefly so files are released. */
    private static void kill(Process process) {
        List<ProcessHandle> handles = process.descendants().collect(Collectors.toList());
        handles.add(process.toHandle());
        handles.forEach(ProcessHandle::destroyForcibly);

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(KILL_WAIT_SECONDS);
        for (ProcessHandle handle : handles) {
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) {
                break;
            }
            try {
                handle.onExit().get(remaining, TimeUnit.NANOSECONDS);
            } catch (Exception e) {
                // best effort
            }
        }
    }
}
