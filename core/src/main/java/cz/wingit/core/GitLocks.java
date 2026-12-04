package cz.wingit.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Lock files Git leaves behind when one of its processes crashed or was killed ({@code index.lock},
 * {@code HEAD.lock}, ...). While such a file exists, Git refuses to change the repository.
 */
public final class GitLocks {

    private GitLocks() {
    }

    /**
     * {@code true} if any Git process runs on this computer (it may be the one holding the lock). Processes
     * of other users may not be visible, so {@code false} is only a good guess.
     */
    public static boolean gitRunning() {
        return ProcessHandle.allProcesses().anyMatch(process -> process.info().command()
                .map(command -> {
                    Path name = Path.of(command).getFileName();
                    String file = name == null ? "" : name.toString().toLowerCase(Locale.ROOT);
                    return file.equals("git") || file.equals("git.exe");
                })
                .orElse(false));
    }

    /**
     * Deletes the lock file {@code lock} as Git named it in its error. Only a regular file named
     * {@code *.lock} inside a {@code .git} folder is deleted; a missing one is fine (gone meanwhile).
     *
     * @throws IllegalArgumentException if {@code lock} is not such a file
     * @throws GitException             if it cannot be deleted
     */
    public static void remove(Path lock) {
        Path file = lock.toAbsolutePath().normalize();
        if (!isGitLock(file)) {
            throw new IllegalArgumentException("Not a Git lock file: " + lock);
        }
        if (Files.isSymbolicLink(file) || Files.isDirectory(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new IllegalArgumentException("Not a Git lock file: " + lock);
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new GitException("Cannot delete " + file + ": " + e.getMessage(), e);
        }
    }

    /** A file named {@code *.lock} with a {@code .git} folder among its parents. */
    static boolean isGitLock(Path file) {
        Path name = file.getFileName();
        if (name == null || !name.toString().endsWith(".lock") || name.toString().equals(".lock")) {
            return false;
        }
        for (Path dir = file.getParent(); dir != null; dir = dir.getParent()) {
            Path dirName = dir.getFileName();
            if (dirName != null && dirName.toString().equalsIgnoreCase(".git")) {
                return true;
            }
        }
        return false;
    }
}
