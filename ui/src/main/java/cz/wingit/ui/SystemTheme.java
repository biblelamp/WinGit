package cz.wingit.ui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Whether the operating system asks applications for a dark look:
 * <ul>
 *   <li>Windows: {@code AppsUseLightTheme} in the registry ({@code 0}: dark);</li>
 *   <li>Linux: the GNOME {@code color-scheme} setting ({@code 'prefer-dark'});</li>
 *   <li>macOS: {@code AppleInterfaceStyle} ({@code Dark}).</li>
 * </ul>
 * A setting that cannot be read means light. The system is asked once, at start.
 */
public final class SystemTheme {

    private static final long TIMEOUT_SECONDS = 3;

    private static final Pattern WINDOWS_LIGHT =
            Pattern.compile("AppsUseLightTheme\\s+REG_DWORD\\s+0x([0-9a-fA-F]+)");

    private SystemTheme() {
    }

    /** Asks the system. Runs a short process: call it once, before the window opens. */
    public static boolean prefersDark() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.startsWith("windows")) {
            return windowsDark(output(List.of(windowsProgram("reg.exe", System.getenv("SystemRoot")), "query",
                    "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
                    "/v", "AppsUseLightTheme")));
        }
        if (os.startsWith("mac")) {
            return macDark(output(List.of("defaults", "read", "-g", "AppleInterfaceStyle")));
        }
        return gnomeDark(output(List.of("gsettings", "get", "org.gnome.desktop.interface", "color-scheme")));
    }

    /**
     * The full path of a program in {@code System32}. Windows looks for a program given only by name also in
     * the current folder, so a file with the same name there could run instead.
     *
     * @param systemRoot the {@code SystemRoot} variable; {@code null} or blank: {@code C:\Windows}
     */
    static String windowsProgram(String name, String systemRoot) {
        String root = systemRoot == null || systemRoot.isBlank() ? "C:\\Windows" : systemRoot.strip();
        if (root.endsWith("\\")) {
            root = root.substring(0, root.length() - 1);
        }
        return root + "\\System32\\" + name;
    }

    /** {@code true} if the output of {@code reg query ... /v AppsUseLightTheme} has the value 0. */
    static boolean windowsDark(String regOutput) {
        if (regOutput == null) {
            return false;
        }
        Matcher matcher = WINDOWS_LIGHT.matcher(regOutput);
        return matcher.find() && Long.parseLong(matcher.group(1), 16) == 0;
    }

    /** {@code true} for the output {@code 'prefer-dark'} of {@code gsettings get ... color-scheme}. */
    static boolean gnomeDark(String gsettingsOutput) {
        return gsettingsOutput != null && gsettingsOutput.strip().replace("'", "").equals("prefer-dark");
    }

    /** {@code true} for the output {@code Dark} of {@code defaults read -g AppleInterfaceStyle}. */
    static boolean macDark(String defaultsOutput) {
        return defaultsOutput != null && defaultsOutput.strip().equalsIgnoreCase("Dark");
    }

    /** The standard output of {@code command}, or {@code null} if it fails, is missing or takes too long. */
    private static String output(List<String> command) {
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            process.getOutputStream().close();
            CompletableFuture<byte[]> out = CompletableFuture.supplyAsync(() -> {
                try {
                    return process.getInputStream().readAllBytes();
                } catch (IOException e) {
                    return new byte[0];
                }
            });
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return null;
            }
            return process.exitValue() == 0
                    ? new String(out.get(TIMEOUT_SECONDS, TimeUnit.SECONDS), StandardCharsets.UTF_8) : null;
        } catch (IOException | ExecutionException | TimeoutException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }
}
