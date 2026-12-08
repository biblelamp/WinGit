package cz.wingit.ui.splash;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import org.junit.jupiter.api.Test;

class SplashWindowTest {

    @Test
    void withoutDisplayNothingIsShownAndCloseIsHarmless() {
        SplashWindow splash = SplashWindow.show("1.2.3");

        assertThat(splash.isShowing()).isFalse();
        splash.close();
    }

    @Test
    void paintsWhiteCardWithAccentStripAndRoundedCorners() {
        BufferedImage image = paint("1.2.3", false);

        assertThat(argb(image, 0, 0) >>> 24).as("transparent corner").isZero();
        assertThat(argb(image, SplashWindow.WIDTH - 8, 10)).isEqualTo(SplashWindow.BACKGROUND.getRGB());
        assertThat(argb(image, SplashWindow.WIDTH / 2, SplashWindow.HEIGHT - 3))
                .isEqualTo(SplashWindow.ACCENT.getRGB());
    }

    @Test
    void squareCardWhereTranslucencyIsMissing() {
        BufferedImage image = paint(null, true);

        assertThat(argb(image, 0, 0) >>> 24).isEqualTo(0xFF);
    }

    private static BufferedImage paint(String version, boolean square) {
        BufferedImage image = new BufferedImage(SplashWindow.WIDTH, SplashWindow.HEIGHT,
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        SplashWindow.paint(g, null, version, square);
        g.dispose();
        return image;
    }

    private static int argb(BufferedImage image, int x, int y) {
        return image.getRGB(x, y);
    }
}
