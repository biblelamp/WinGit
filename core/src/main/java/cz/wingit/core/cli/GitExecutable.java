package cz.wingit.core.cli;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Where the {@code git} command comes from when no executable is chosen: the first {@code git} on
 * {@code PATH} ({@code git.exe}, {@code git.cmd}, ... on Windows), as the operating system would find it.
 */
public final class GitExecutable {

    private GitExecutable() {
    }

    /** The {@code git} the system finds on {@code PATH}; empty if there is none. */
    public static Optional<Path> findOnPath() {
        return findOnPath(System.getenv("PATH"), isWindows() ? System.getenv("PATHEXT") : null);
    }

    /**
     * The first {@code git} in the folders of {@code path}.
     *
     * @param pathExt the Windows {@code PATHEXT} (e.g. {@code .COM;.EXE;.BAT;.CMD}); {@code null}: names
     *                without extension (Linux, macOS)
     */
    static Optional<Path> findOnPath(String path, String pathExt) {
        if (path == null) {
            return Optional.empty();
        }
        List<String> names = pathExt == null ? List.of("git")
                : List.of(pathExt.split(";")).stream().map(String::strip).filter(ext -> !ext.isEmpty())
                        .map(ext -> "git" + ext.toLowerCase(Locale.ROOT)).toList();
        for (String entry : path.split(File.pathSeparator)) {
            String folder = entry.strip().replace("\"", "");
            if (folder.isEmpty()) {
                continue;
            }
            for (String name : names) {
                try {
                    Path candidate = Path.of(folder, name);
                    if (Files.isRegularFile(candidate)) {
                        return Optional.of(candidate);
                    }
                } catch (RuntimeException e) {
                    // not a valid folder name: skip it
                }
            }
        }
        return Optional.empty();
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }
}
