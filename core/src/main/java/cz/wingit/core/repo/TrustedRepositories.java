package cz.wingit.core.repo;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Repositories the user trusts: WinGit lets Git run the programs their own settings name (e.g. the
 * {@code filter.*} commands of {@code .git/config}) and fetches them in the background. Persisted as one
 * absolute path per line (UTF-8); paths are compared like {@link RepositoryList#samePath}. Thread-safe.
 */
public final class TrustedRepositories {

    /** {@code null} keeps the list in memory only. */
    private final Path storeFile;
    private final List<Path> paths = new ArrayList<>();

    private TrustedRepositories(Path storeFile) {
        this.storeFile = storeFile;
    }

    /** An empty list kept in memory only (tests, or when the file cannot be read). */
    public static TrustedRepositories inMemory() {
        return new TrustedRepositories(null);
    }

    /** Loads the list from {@code storeFile}; a missing file gives an empty list. */
    public static TrustedRepositories load(Path storeFile) {
        TrustedRepositories list = new TrustedRepositories(Objects.requireNonNull(storeFile, "storeFile"));
        if (Files.exists(storeFile)) {
            try {
                for (String line : Files.readAllLines(storeFile, StandardCharsets.UTF_8)) {
                    if (!line.isBlank()) {
                        list.paths.add(normalize(Path.of(line.strip())));
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException("Cannot read " + storeFile, e);
            }
        }
        return list;
    }

    public synchronized boolean isTrusted(Path workTree) {
        return paths.stream().anyMatch(p -> RepositoryList.samePath(p, workTree));
    }

    /**
     * Trusts {@code workTree} from now on and saves the list.
     *
     * @throws UncheckedIOException if the list cannot be saved; the repository stays trusted in memory
     */
    public synchronized void trust(Path workTree) {
        if (!isTrusted(workTree)) {
            paths.add(normalize(workTree));
            save();
        }
    }

    /**
     * No longer trusts {@code workTree} (e.g. it was removed from the list: another repository may appear
     * in its folder later) and saves the list.
     *
     * @throws UncheckedIOException if the list cannot be saved
     */
    public synchronized void forget(Path workTree) {
        if (paths.removeIf(p -> RepositoryList.samePath(p, workTree))) {
            save();
        }
    }

    private void save() {
        if (storeFile == null) {
            return;
        }
        try {
            Path parent = storeFile.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            List<String> lines = paths.stream().map(Path::toString).toList();
            Path temp = storeFile.resolveSibling(storeFile.getFileName() + ".tmp");
            Files.write(temp, lines, StandardCharsets.UTF_8);
            Files.move(temp, storeFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot save " + storeFile, e);
        }
    }

    private static Path normalize(Path path) {
        return path.toAbsolutePath().normalize();
    }
}
