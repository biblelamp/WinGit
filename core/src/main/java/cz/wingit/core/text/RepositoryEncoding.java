package cz.wingit.core.text;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Path;
import java.util.Optional;

import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;

/**
 * The encoding chosen for the text files of a repository that are not UTF-8: Git's {@code gui.encoding}
 * (also used by git gui and gitk), read from the repository's configuration and, if it does not set it, from
 * the global and system ones. Without it (or with an unknown name) the system's encoding applies.
 */
public final class RepositoryEncoding {

    /** The configuration key. */
    public static final String KEY = "gui.encoding";

    private RepositoryEncoding() {
    }

    /** The chosen encoding of {@code repository}; empty if none (or an unknown one) is set. */
    public static Optional<Charset> of(Repository repository) {
        return TextDecoding.charset(repository.getConfig().getString("gui", null, "encoding"));
    }

    /** The encoding a text of {@code repository} that is not UTF-8 is read in. */
    public static Charset fallback(Repository repository) {
        return of(repository).orElseGet(TextDecoding::systemCharset);
    }

    /**
     * The encoding a text file that is not UTF-8 is read in: the one chosen for the repository that holds
     * {@code file}, the system's encoding outside a repository. Reads the disk: call off the EDT.
     */
    public static Charset fallbackFor(Path file) {
        FileRepositoryBuilder builder = new FileRepositoryBuilder().findGitDir(file.toAbsolutePath().toFile());
        if (builder.getGitDir() != null) {
            try (Repository repository = builder.setMustExist(true).build()) {
                return fallback(repository);
            } catch (IOException | IllegalArgumentException e) {
                // not a readable repository: as outside one
            }
        }
        return TextDecoding.systemCharset();
    }
}
