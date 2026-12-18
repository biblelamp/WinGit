package cz.wingit.ui.history;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** The downloaded picture of a commit author, cut to a circle of the size it is painted in. */
final class AuthorPicture {

    /** A server asked for a small picture should not send a huge one. */
    private static final int MAX_SIDE = 2048;

    private final BufferedImage square;
    /** The circle painted last: all rows have the same size. */
    private BufferedImage circle;

    AuthorPicture(BufferedImage image) {
        int side = Math.min(image.getWidth(), image.getHeight());
        this.square = image.getSubimage((image.getWidth() - side) / 2, (image.getHeight() - side) / 2, side, side);
    }

    /** Reads a PNG, JPEG or GIF; slow, call off the EDT. */
    static AuthorPicture read(byte[] content) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw new IOException("Unknown image format");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                if (reader.getWidth(0) > MAX_SIDE || reader.getHeight(0) > MAX_SIDE) {
                    throw new IOException("Image too large");
                }
                return new AuthorPicture(reader.read(0));
            } finally {
                reader.dispose();
            }
        }
    }

    /** The picture as a circle with a diameter of {@code size} pixels of the screen. Call on the EDT. */
    BufferedImage circle(int size) {
        if (circle == null || circle.getWidth() != size) {
            circle = createCircle(size);
        }
        return circle;
    }

    private BufferedImage createCircle(int size) {
        // halved step by step: scaling far down at once would skip pixels
        BufferedImage scaled = square;
        while (scaled.getWidth() >= 2 * size) {
            scaled = scale(scaled, scaled.getWidth() / 2);
        }
        BufferedImage result = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = result.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setColor(Color.WHITE); // under logos with a transparent background, also in the dark theme
            g.fill(new Ellipse2D.Double(0, 0, size, size));
            g.setComposite(AlphaComposite.SrcAtop);
            g.drawImage(scaled, 0, 0, size, size, null);
        } finally {
            g.dispose();
        }
        return result;
    }

    private static BufferedImage scale(BufferedImage image, int size) {
        BufferedImage result = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = result.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(image, 0, 0, size, size, null);
        } finally {
            g.dispose();
        }
        return result;
    }
}
