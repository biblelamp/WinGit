package cz.wingit.ui.common;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import cz.wingit.core.cli.WindowsPrograms;
import cz.wingit.core.cli.WslPath;

/**
 * Opens folders in the system file manager, files in a chosen program and terminals in a folder. The only
 * platform-specific code of these features: Windows (Explorer; a WSL shell for folders inside WSL, Git Bash,
 * Windows Terminal or PowerShell) and Linux/other systems (the desktop's file manager; a common terminal
 * emulator).
 */
public final class SystemShell {

    /** Linux terminals tried in this order, with the option that sets their working folder (or null). */
    private static final String[][] LINUX_TERMINALS = {
        {"x-terminal-emulator", null},
        {"gnome-terminal", "--working-directory="},
        {"konsole", "--workdir="},
        {"xfce4-terminal", "--working-directory="},
        {"xterm", null},
    };

    private SystemShell() {
    }

    public static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    /** Opens {@code dir} in the file manager. Blocks briefly: call off the EDT. */
    public static void openFolder(Path dir) throws IOException {
        if (isWindows()) {
            start(List.of("explorer.exe", dir.toString()), null);
            return;
        }
        if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            throw new IOException("The desktop cannot open folders");
        }
        Desktop.getDesktop().open(dir.toFile());
    }

    /**
     * Shows {@code file} in the file manager: on Windows its folder with the file selected, elsewhere its
     * folder. A file that does not exist (deleted) shows its nearest existing folder. Call off the EDT.
     */
    public static void showInFolder(Path file) throws IOException {
        if (isWindows() && Files.exists(file)) {
            start(List.of("explorer.exe", "/select,", file.toString()), null);
            return;
        }
        Path dir = file.getParent();
        while (dir != null && !Files.isDirectory(dir)) {
            dir = dir.getParent();
        }
        if (dir == null) {
            throw new IOException("No folder of " + file + " exists");
        }
        openFolder(dir);
    }

    /**
     * Opens {@code file} for editing in the program the system associates with it. A file the system would
     * run instead (a {@code .cmd}, {@code .exe}, shortcut, script, ...: it may come from someone else's
     * branch) is never opened: it is shown in the file manager. Call off the EDT.
     *
     * @return {@code false} if the file was only shown in the file manager
     */
    public static boolean openForEditing(Path file) throws IOException {
        if (isRunnable(file.getFileName().toString(), isWindows() ? System.getenv("PATHEXT") : null)) {
            showInFolder(file);
            return false;
        }
        if (!Desktop.isDesktopSupported()) {
            throw new IOException("The desktop cannot open files");
        }
        Desktop desktop = Desktop.getDesktop();
        if (desktop.isSupported(Desktop.Action.EDIT)) {
            try {
                desktop.edit(file.toFile());
                return true;
            } catch (IOException e) {
                // no "edit" action for this type: open it, which for a non-runnable type means viewing
            }
        }
        if (!desktop.isSupported(Desktop.Action.OPEN)) {
            throw new IOException("The desktop cannot open files");
        }
        desktop.open(file.toFile());
        return true;
    }

    /**
     * Opens {@code file} in {@code program} (a text editor the user chose), handing the file over as an
     * argument: the file itself is never run. Call off the EDT.
     */
    public static void openWith(Path program, Path file) throws IOException {
        if (!Files.exists(program)) {
            throw new IOException("Program not found: " + program);
        }
        if (isWindows() && !isExe(program)) {
            // Windows runs a .cmd or .bat through cmd.exe, which would read the file name as commands
            throw new IOException("Not a program (.exe): " + program);
        }
        start(programCommand(program, file, System.getProperty("os.name", "")), null);
    }

    /** The command that opens {@code file} in {@code program}; on macOS an application bundle is opened by {@code open -a}. */
    static List<String> programCommand(Path program, Path file, String os) {
        if (os.toLowerCase(Locale.ROOT).startsWith("mac") && program.getFileName() != null
                && program.getFileName().toString().endsWith(".app")) {
            return List.of("open", "-a", program.toString(), file.toString());
        }
        return List.of(program.toString(), file.toString());
    }

    /** Whether {@code program} is a Windows program file ({@code .exe}), which gets its arguments as they are. */
    public static boolean isExe(Path program) {
        Path name = program.getFileName();
        return name != null && name.toString().toLowerCase(Locale.ROOT).endsWith(".exe");
    }

    /** Extensions the system runs rather than edits, besides those of {@code PATHEXT}. */
    private static final List<String> RUNNABLE_EXTENSIONS = List.of(
            ".com", ".exe", ".bat", ".cmd", ".vbs", ".vbe", ".js", ".jse", ".wsf", ".wsh", ".msc", ".cpl",
            ".scr", ".pif", ".msi", ".msp", ".mst", ".hta", ".ps1", ".psm1", ".reg", ".inf", ".lnk", ".url",
            ".jar", ".appref-ms", ".application", ".settingcontent-ms", ".library-ms", ".search-ms",
            ".chm", ".py", ".pyw", ".desktop", ".appimage", ".run");

    /**
     * Whether opening a file named {@code name} would run it rather than show its text.
     *
     * @param pathExt the {@code PATHEXT} variable on Windows ({@code ;}-separated extensions), or null
     */
    static boolean isRunnable(String name, String pathExt) {
        String lower = name.toLowerCase(Locale.ROOT).strip();
        // Windows ignores trailing dots and spaces: "setup.cmd." runs as "setup.cmd"
        while (lower.endsWith(".") || lower.endsWith(" ")) {
            lower = lower.substring(0, lower.length() - 1);
        }
        int dot = lower.lastIndexOf('.');
        if (dot < 0) {
            return false;
        }
        String extension = lower.substring(dot);
        if (RUNNABLE_EXTENSIONS.contains(extension)) {
            return true;
        }
        if (pathExt != null) {
            for (String entry : pathExt.split(";")) {
                if (entry.strip().equalsIgnoreCase(extension)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Opens a terminal window in {@code dir}. Call off the EDT. */
    public static void openTerminal(Path dir) throws IOException {
        String path = System.getenv("PATH");
        if (isWindows()) {
            Optional<List<String>> wsl = wslTerminal(dir.toString());
            if (wsl.isPresent()) {
                start(wsl.get(), Path.of(System.getProperty("user.home"))); // cmd.exe cannot start in a UNC folder
                return;
            }
            Optional<Path> gitBash = findOnPath("git.exe", path).flatMap(SystemShell::gitBashFor);
            if (gitBash.isPresent()) {
                start(List.of(gitBash.get().toString(), "--cd=" + dir), dir);
            } else if (findOnPath("wt.exe", path).isPresent()) {
                start(List.of("wt.exe", "-d", dir.toString()), dir);
            } else {
                // "start" opens a console window of its own (WinGit itself has none)
                start(List.of("cmd.exe", "/c", "start", "powershell.exe", "-NoExit"), dir);
            }
            return;
        }
        for (String[] terminal : LINUX_TERMINALS) {
            if (findOnPath(terminal[0], path).isPresent()) {
                List<String> command = new ArrayList<>(List.of(terminal[0]));
                if (terminal[1] != null) {
                    command.add(terminal[1] + dir);
                }
                start(command, dir);
                return;
            }
        }
        throw new IOException("No terminal program found (tried x-terminal-emulator, gnome-terminal, konsole, "
                + "xfce4-terminal, xterm)");
    }

    /** Characters that {@code cmd.exe} reads as its own syntax, also inside an argument without spaces. */
    private static final String CMD_SPECIAL = "&|<>^%!\"()";

    /**
     * For a folder inside WSL ({@code \\wsl.localhost\<distro>\...}): a shell of that distribution in the
     * folder, in a console window of its own. Empty for other folders, and for names with characters that
     * {@code cmd.exe} would read (then the usual terminal opens).
     */
    static Optional<List<String>> wslTerminal(String dir) {
        Optional<WslPath> wsl = WslPath.parse(dir);
        if (wsl.isEmpty() || (wsl.get().distro() + wsl.get().linuxPath()).chars()
                .anyMatch(ch -> CMD_SPECIAL.indexOf(ch) >= 0)) {
            return Optional.empty();
        }
        return Optional.of(List.of(WindowsPrograms.system32("cmd.exe"), "/c", "start",
                WindowsPrograms.system32("wsl.exe"), "-d", wsl.get().distro(), "--cd", wsl.get().linuxPath()));
    }

    /**
     * Git Bash of the Git for Windows installation that {@code gitExe} belongs to ({@code Git\cmd\git.exe},
     * {@code Git\bin\git.exe} or {@code Git\mingw64\bin\git.exe} next to {@code Git\git-bash.exe}).
     */
    static Optional<Path> gitBashFor(Path gitExe) {
        Path dir = gitExe.toAbsolutePath().getParent();
        for (int up = 0; up < 3 && dir != null; up++) {
            Path bash = dir.resolve("git-bash.exe");
            if (Files.isRegularFile(bash)) {
                return Optional.of(bash);
            }
            dir = dir.getParent();
        }
        return Optional.empty();
    }

    /** The first {@code name} in the folders of {@code pathVariable}. */
    static Optional<Path> findOnPath(String name, String pathVariable) {
        if (pathVariable == null) {
            return Optional.empty();
        }
        for (String entry : pathVariable.split(File.pathSeparator)) {
            String trimmed = entry.strip().replace("\"", "");
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                Path candidate = Path.of(trimmed, name);
                // NOFOLLOW_LINKS: wt.exe is an app execution alias that cannot be followed
                if (Files.exists(candidate, LinkOption.NOFOLLOW_LINKS) && !Files.isDirectory(candidate)) {
                    return Optional.of(candidate);
                }
            } catch (RuntimeException e) {
                // not a valid folder name: skip it
            }
        }
        return Optional.empty();
    }

    /** Starts {@code command} detached: its output is discarded, nobody waits for it. */
    private static void start(List<String> command, Path dir) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(command)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD);
        if (dir != null) {
            builder.directory(dir.toFile());
        }
        builder.start().getOutputStream().close();
    }
}
