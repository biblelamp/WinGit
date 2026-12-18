package cz.wingit.ui.history;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import cz.wingit.core.log.CommitInfo;

class AuthorIconTest {

    private static final String EMAIL = "jan@example.invalid";

    private final AuthorIcon icon = new AuthorIcon(new AuthorPictures(Runnable::run, Runnable::run));

    @Test
    void paintsWhiteInitialsOnTheColorOfTheAuthor() {
        BufferedImage image = paint(false);

        assertThat(new Color(image.getRGB(20, 4), true)).isEqualTo(Initials.color("Jan Novák", EMAIL));
        assertThat(pixels(image)).contains(Color.WHITE.getRGB());
        assertThat(image.getRGB(0, 0) >>> 24).isZero(); // outside the circle
    }

    @Test
    void authorOfACommitNotPulledYetIsDimmed() {
        assertThat(paint(true).getRGB(20, 4) >>> 24).isBetween(120, 135);
    }

    private BufferedImage paint(boolean unpulled) {
        BufferedImage image = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        icon.set(new CommitInfo("a".repeat(40), List.of(), "Message", "Jan Novák", Instant.EPOCH, List.of(), false,
                unpulled, EMAIL), new Font(Font.DIALOG, Font.PLAIN, 12), 40);
        icon.paintIcon(null, g, 0, 0);
        g.dispose();
        return image;
    }

    private static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }
}
