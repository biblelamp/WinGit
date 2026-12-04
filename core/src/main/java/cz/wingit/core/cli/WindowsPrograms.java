package cz.wingit.core.cli;

/**
 * Full paths of the Windows programs in {@code System32} that WinGit starts ({@code wsl.exe}, {@code cmd.exe}).
 * Windows looks for a program given only by name also in the current folder, so a file with the same name
 * there could run instead.
 */
public final class WindowsPrograms {

    private WindowsPrograms() {
    }

    /** {@code name} in {@code %SystemRoot%\System32}. */
    public static String system32(String name) {
        return system32(name, System.getenv("SystemRoot"));
    }

    /**
     * {@code name} in the {@code System32} folder of {@code systemRoot}.
     *
     * @param systemRoot the {@code SystemRoot} variable; {@code null} or blank: {@code C:\Windows}
     */
    static String system32(String name, String systemRoot) {
        String root = systemRoot == null || systemRoot.isBlank() ? "C:\\Windows" : systemRoot.strip();
        if (root.endsWith("\\")) {
            root = root.substring(0, root.length() - 1);
        }
        return root + "\\System32\\" + name;
    }
}
