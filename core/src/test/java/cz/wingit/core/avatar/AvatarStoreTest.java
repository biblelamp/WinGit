package cz.wingit.core.avatar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AvatarStoreTest {

    private static final URI ADDRESS = URI.create("https://example.invalid/a.png");
    private static final byte[] PICTURE = {1, 2, 3};

    @TempDir
    Path temp;

    private int downloads;
    private Optional<byte[]> answer = Optional.of(PICTURE);
    private boolean offline;

    @Test
    void downloadsAPictureOnce() throws Exception {
        assertThat(store(Duration.ZERO).load(ADDRESS)).contains(PICTURE);
        assertThat(store(Duration.ZERO).load(ADDRESS)).contains(PICTURE); // a new start of WinGit
        assertThat(downloads).isEqualTo(1);

        assertThat(store(AvatarStore.PICTURE_AGE.plusDays(1)).load(ADDRESS)).contains(PICTURE);
        assertThat(downloads).isEqualTo(2);
        try (var files = Files.list(folder())) {
            assertThat(files).hasSize(1); // no temporary files left
        }
    }

    @Test
    void remembersThatThereIsNoPicture() throws Exception {
        answer = Optional.empty();
        assertThat(store(Duration.ZERO).load(ADDRESS)).isEmpty();
        assertThat(store(Duration.ZERO).load(ADDRESS)).isEmpty();
        assertThat(downloads).isEqualTo(1);

        answer = Optional.of(PICTURE);
        assertThat(store(AvatarStore.MISSING_AGE.plusDays(1)).load(ADDRESS)).contains(PICTURE);
    }

    @Test
    void withoutConnectionAnOldPictureIsUsedAndAFailureIsNotRemembered() throws Exception {
        offline = true;
        assertThatThrownBy(() -> store(Duration.ZERO).load(ADDRESS)).isInstanceOf(IOException.class);

        offline = false;
        assertThat(store(Duration.ZERO).load(ADDRESS)).contains(PICTURE);

        offline = true;
        assertThat(store(AvatarStore.PICTURE_AGE.plusDays(1)).load(ADDRESS)).contains(PICTURE);
    }

    @Test
    void onlyAPictureOrNotFoundIsAnAnswer() throws Exception {
        assertThat(AvatarDownload.picture(200, "image/png", PICTURE)).contains(PICTURE);
        assertThat(AvatarDownload.picture(404, "text/html", PICTURE)).isEmpty();
        assertThatThrownBy(() -> AvatarDownload.picture(200, "text/html", PICTURE)).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> AvatarDownload.picture(429, "image/png", PICTURE)).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> AvatarDownload.picture(200, "image/png", new byte[0]))
                .isInstanceOf(IOException.class);
    }

    private Path folder() {
        return temp.resolve("avatars");
    }

    /** A store whose clock is {@code later} than now. */
    private AvatarStore store(Duration later) {
        return new AvatarStore(folder(), address -> {
            downloads++;
            if (offline) {
                throw new IOException("offline");
            }
            return answer;
        }, Clock.offset(Clock.system(ZoneOffset.UTC), later));
    }
}
