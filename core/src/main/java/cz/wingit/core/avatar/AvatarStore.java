package cz.wingit.core.avatar;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Pictures of commit authors, downloaded once and kept in a folder. Also "there is no picture" is kept (as an
 * empty file), so a server is asked about the same author again only after {@link #MISSING_AGE}.
 * <p>
 * Blocking; thread-safe.
 */
public final class AvatarStore {

    static final Duration PICTURE_AGE = Duration.ofDays(30);
    static final Duration MISSING_AGE = Duration.ofDays(7);

    /** Downloads a picture. */
    @FunctionalInterface
    interface Download {

        /** The picture; empty if the server has none. Fails if it cannot say. */
        Optional<byte[]> get(URI address) throws IOException, InterruptedException;
    }

    private final Path folder;
    private final Download download;
    private final Clock clock;

    /** @param folder where the pictures are kept; created when the first one is saved */
    public AvatarStore(Path folder) {
        this(folder, new AvatarDownload(), Clock.systemUTC());
    }

    AvatarStore(Path folder, Download download, Clock clock) {
        this.folder = folder;
        this.download = download;
        this.clock = clock;
    }

    /**
     * The picture at {@code address} (PNG, JPEG, ...), from the folder or the server; empty if there is none.
     * An old picture is better than none: it is returned when the server cannot be reached.
     *
     * @throws IOException if the picture is not in the folder and the server cannot be reached
     */
    public Optional<byte[]> load(URI address) throws IOException, InterruptedException {
        Path file = folder.resolve(AvatarAddress.sha256(address.toString()));
        Optional<byte[]> kept = read(file); // an empty array: no picture
        if (kept.isPresent() && isFresh(file, kept.get().length == 0 ? MISSING_AGE : PICTURE_AGE)) {
            return picture(kept);
        }
        Optional<byte[]> loaded;
        try {
            loaded = download.get(address);
        } catch (IOException e) {
            if (picture(kept).isPresent()) {
                return kept;
            }
            throw e;
        }
        save(file, loaded.orElse(new byte[0]));
        return picture(loaded);
    }

    private static Optional<byte[]> picture(Optional<byte[]> content) {
        return content.filter(bytes -> bytes.length > 0);
    }

    private static Optional<byte[]> read(Path file) {
        try {
            return Files.exists(file) ? Optional.of(Files.readAllBytes(file)) : Optional.empty();
        } catch (IOException e) {
            return Optional.empty(); // downloaded again
        }
    }

    private boolean isFresh(Path file, Duration maxAge) {
        try {
            Instant saved = Files.getLastModifiedTime(file).toInstant();
            return saved.plus(maxAge).isAfter(clock.instant());
        } catch (IOException e) {
            return false;
        }
    }

    /** Not critical: without the file the picture is only downloaded again next time. */
    private void save(Path file, byte[] content) {
        Path temp = null;
        try {
            Files.createDirectories(folder);
            temp = Files.createTempFile(folder, "new", ".tmp");
            Files.write(temp, content);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            deleteQuietly(temp);
        }
    }

    private static void deleteQuietly(Path file) {
        if (file != null) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException e) {
                // a small leftover file
            }
        }
    }
}
