package cz.wingit.core.cli;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * A folder inside a WSL distribution, as Windows shows it ({@code \\wsl.localhost\<distro>\home\me} or
 * {@code \\wsl$\<distro>\home\me}), and the same folder as Linux sees it ({@code /home/me}).
 * <p>
 * Pure text operations on path strings: they give the same result on every operating system, so the tests
 * run on Linux too.
 *
 * @param distro    the name of the WSL distribution, e.g. {@code Ubuntu}
 * @param linuxPath the absolute path inside the distribution, e.g. {@code /home/me/project}
 */
public record WslPath(String distro, String linuxPath) {

    /** Host names of the WSL file share, in lower case. */
    private static final List<String> HOSTS = List.of("wsl.localhost", "wsl$");

    /** Where WSL mounts the Windows drives by default ({@code automount.root} in {@code /etc/wsl.conf}). */
    private static final String DRIVE_ROOT = "/mnt/";

    /**
     * The WSL folder of {@code windowsPath}; empty if the path is not on the WSL file share.
     * Accepts {@code \} and {@code /} as separators, the long form {@code \\?\UNC\wsl.localhost\...} and any
     * case of the host name.
     */
    public static Optional<WslPath> parse(String windowsPath) {
        if (windowsPath == null) {
            return Optional.empty();
        }
        String path = windowsPath.replace('/', '\\');
        String rest;
        if (startsWithIgnoreCase(path, "\\\\?\\UNC\\")) {
            rest = path.substring("\\\\?\\UNC\\".length());
        } else if (path.startsWith("\\\\")) {
            rest = path.substring(2);
        } else {
            return Optional.empty();
        }
        List<String> parts = segments(rest);
        if (parts.size() < 2 || !HOSTS.contains(parts.get(0).toLowerCase(Locale.ROOT))) {
            return Optional.empty();
        }
        return Optional.of(new WslPath(parts.get(1), linux(parts.subList(2, parts.size()))));
    }

    /** Whether {@code windowsPath} is on the WSL file share. */
    public static boolean isWsl(String windowsPath) {
        return parse(windowsPath).isPresent();
    }

    /**
     * {@code windowsPath} as the Linux programs of {@code distro} see it: a folder of the same distribution
     * becomes its Linux path, a drive path ({@code C:\x}) becomes {@code /mnt/c/x}. Empty for other paths
     * (another distribution, a network share, a relative path).
     * <p>
     * A custom {@code automount.root} in {@code /etc/wsl.conf} is not known here: drives are expected under
     * {@code /mnt}.
     */
    public static Optional<String> toLinux(String windowsPath, String distro) {
        Optional<WslPath> wsl = parse(windowsPath);
        if (wsl.isPresent()) {
            return wsl.get().distro().equalsIgnoreCase(distro) ? Optional.of(wsl.get().linuxPath())
                    : Optional.empty();
        }
        return driveToLinux(windowsPath);
    }

    /** {@code C:\x\y} → {@code /mnt/c/x/y}; empty if {@code windowsPath} does not start with a drive. */
    static Optional<String> driveToLinux(String windowsPath) {
        if (windowsPath == null || windowsPath.length() < 2 || windowsPath.charAt(1) != ':'
                || !isAsciiLetter(windowsPath.charAt(0))) {
            return Optional.empty();
        }
        String rest = windowsPath.substring(2).replace('/', '\\');
        if (!rest.isEmpty() && !rest.startsWith("\\")) {
            return Optional.empty(); // "C:x" is relative to the current folder of drive C
        }
        String drive = DRIVE_ROOT + Character.toLowerCase(windowsPath.charAt(0));
        List<String> parts = segments(rest);
        return Optional.of(parts.isEmpty() ? drive : drive + linux(parts));
    }

    private static String linux(List<String> parts) {
        return "/" + String.join("/", parts);
    }

    /** The names between separators, without empty ones (from doubled or trailing separators). */
    private static List<String> segments(String path) {
        List<String> parts = new ArrayList<>();
        for (String part : path.split("\\\\")) {
            if (!part.isEmpty()) {
                parts.add(part);
            }
        }
        return parts;
    }

    private static boolean startsWithIgnoreCase(String text, String prefix) {
        return text.regionMatches(true, 0, prefix, 0, prefix.length());
    }

    private static boolean isAsciiLetter(char ch) {
        return (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z');
    }
}
