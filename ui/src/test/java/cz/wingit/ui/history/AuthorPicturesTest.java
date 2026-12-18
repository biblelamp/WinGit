package cz.wingit.ui.history;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Queue;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

class AuthorPicturesTest {

    private static final String EMAIL = "jan@example.invalid";

    private final Queue<Runnable> background = new ArrayDeque<>();
    private final AuthorPictures pictures = new AuthorPictures(background::add, Runnable::run);
    private final List<URI> asked = new ArrayList<>();
    private int repaints;

    @Test
    void asksNobodyUntilChosen() throws Exception {
        use(Optional.of(png(10, 10, Color.RED)));

        assertThat(pictures.get(EMAIL)).isNull();
        assertThat(background).isEmpty();
    }

    @Test
    void loadsAPictureOnceInTheBackground() throws Exception {
        use(Optional.of(png(10, 10, Color.RED)));
        pictures.setDisplay(AuthorDisplay.PICTURES);
        pictures.addChangeListener(() -> repaints++);

        assertThat(pictures.get(EMAIL)).isNull(); // not here yet: the initials are shown
        assertThat(pictures.get("JAN@example.invalid")).isNull();
        runBackground();

        assertThat(repaints).isEqualTo(1);
        assertThat(pictures.get(EMAIL)).isNotNull();
        runBackground();
        assertThat(asked).hasSize(1);
    }

    @Test
    void noPictureAndAFailureKeepTheInitialsWithoutAskingAgain() {
        use(Optional.empty());
        pictures.setDisplay(AuthorDisplay.PICTURES);
        pictures.get(EMAIL);
        runBackground();
        assertThat(pictures.get(EMAIL)).isNull();
        assertThat(background).isEmpty();

        use(Optional.of(new byte[] {1, 2, 3})); // not an image
        pictures.get("eva@example.invalid");
        runBackground();
        assertThat(pictures.get("eva@example.invalid")).isNull();
        assertThat(background).isEmpty();

        pictures.get("no address");
        assertThat(background).isEmpty();
    }

    @Test
    void turningOffStopsWhatWaitsAndHidesWhatIsLoaded() throws Exception {
        use(Optional.of(png(10, 10, Color.RED)));
        pictures.setDisplay(AuthorDisplay.PICTURES);
        pictures.get(EMAIL);
        runBackground();
        pictures.get("eva@example.invalid");

        pictures.setDisplay(AuthorDisplay.INITIALS);
        runBackground();

        assertThat(asked).hasSize(1);
        assertThat(pictures.get(EMAIL)).isNull();
    }

    @Test
    void pictureIsCutToACircleFromItsMiddle() throws Exception {
        BufferedImage circle = AuthorPicture.read(png(200, 96, Color.RED)).circle(18);

        assertThat(circle.getWidth()).isEqualTo(18);
        assertThat(circle.getHeight()).isEqualTo(18);
        assertThat(new Color(circle.getRGB(9, 9), true)).isEqualTo(Color.RED);
        assertThat(circle.getRGB(0, 0) >>> 24).isZero();
    }

    @Test
    void transparentLogoGetsAWhiteBackground() throws Exception {
        BufferedImage circle = AuthorPicture.read(png(96, 96, new Color(0, 0, 0, 0))).circle(27);

        assertThat(new Color(circle.getRGB(13, 13), true)).isEqualTo(Color.WHITE);
    }

    private void use(Optional<byte[]> answer) {
        pictures.setSource(address -> {
            asked.add(address);
            return answer;
        });
    }

    private void runBackground() {
        while (!background.isEmpty()) {
            background.remove().run();
        }
    }

    private static byte[] png(int width, int height, Color color) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                image.setRGB(x, y, color.getRGB());
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }
}
