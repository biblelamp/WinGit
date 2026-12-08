package cz.wingit.ui.splash;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.EventQueue;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Window;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.net.URL;

import com.formdev.flatlaf.extras.FlatSVGUtils;

/**
 * The start window: the app icon, "WinGit" and the version, shown at once while the main window is being
 * built, so a click on the app's icon shows at once that it is starting. Plain AWT, without the look and
 * feel (not installed yet); a light card in both themes. The icon is rendered for the display's scaling, so it stays sharp.
 */
public final class SplashWindow {

    static final int WIDTH = 420;
    static final int HEIGHT = 200;
    private static final int ARC = 16;
    private static final int ICON_SIZE = 104;
    private static final int ICON_X = 36;
    private static final int TEXT_X = ICON_X + ICON_SIZE + 28;
    private static final int ACCENT_HEIGHT = 6;

    /** The blue of the app icon. */
    static final Color ACCENT = new Color(0x1F5FBF);
    static final Color BACKGROUND = Color.WHITE;
    private static final Color BORDER = new Color(0xC9D3E0);
    private static final Color NAME = new Color(0x1B2430);
    private static final Color VERSION = new Color(0x6B7686);

    private static final String ICON = "/cz/wingit/ui/icons/app/wingit.svg";

    private final Window window;

    private SplashWindow(Window window) {
        this.window = window;
    }

    /**
     * Shows the start window (on the event thread, so this returns at once). Nothing is shown without a
     * display.
     *
     * @param version the app version, {@code null} if unknown (then only the name)
     */
    public static SplashWindow show(String version) {
        if (GraphicsEnvironment.isHeadless()) {
            return new SplashWindow(null);
        }
        Window window = new Window(null) {
            private Image icon;
            private boolean iconLoaded;

            @Override
            public void paint(Graphics g) {
                Graphics2D g2 = (Graphics2D) g;
                if (!iconLoaded) {
                    icon = loadIcon(g2.getTransform().getScaleX());
                    iconLoaded = true;
                }
                SplashWindow.paint(g2, icon, version, isOpaque());
            }
        };
        SplashWindow splash = new SplashWindow(window);
        EventQueue.invokeLater(() -> {
            GraphicsDevice screen = window.getGraphicsConfiguration().getDevice();
            if (screen.isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT)) {
                window.setBackground(new Color(0, 0, 0, 0)); // rounded corners
            }
            window.setSize(WIDTH, HEIGHT);
            window.setLocationRelativeTo(null);
            window.setVisible(true);
        });
        return splash;
    }

    /** Closes the start window; call on the event thread, once the main window is shown. */
    public void close() {
        if (window != null) {
            window.dispose();
        }
    }

    /** Whether the window is showing; for tests. */
    boolean isShowing() {
        return window != null && window.isShowing();
    }

    /** The icon in device pixels for the display {@code scale}, so it stays sharp. */
    private static BufferedImage loadIcon(double scale) {
        URL url = SplashWindow.class.getResource(ICON);
        int size = (int) Math.ceil(ICON_SIZE * Math.max(1, scale));
        try {
            return url == null ? null : FlatSVGUtils.svg2image(url, size, size);
        } catch (RuntimeException e) {
            return null; // the card without the icon: still shows that WinGit starts
        }
    }

    /** Paints the card in {@link #WIDTH} x {@link #HEIGHT}; {@code square} without the rounded corners. */
    static void paint(Graphics2D g, Image icon, String version, boolean square) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        Shape card = square
                ? new Rectangle2D.Float(0, 0, WIDTH, HEIGHT)
                : new RoundRectangle2D.Float(0, 0, WIDTH, HEIGHT, ARC, ARC);
        g.setColor(BACKGROUND);
        g.fill(card);

        // the accent strip along the bottom edge, inside the card's shape
        Shape clip = g.getClip();
        g.clip(card);
        g.setColor(ACCENT);
        g.fillRect(0, HEIGHT - ACCENT_HEIGHT, WIDTH, ACCENT_HEIGHT);
        g.setClip(clip);

        g.setColor(BORDER);
        g.setStroke(new BasicStroke(1f));
        g.draw(square
                ? new Rectangle2D.Float(0.5f, 0.5f, WIDTH - 1, HEIGHT - 1)
                : new RoundRectangle2D.Float(0.5f, 0.5f, WIDTH - 1, HEIGHT - 1, ARC, ARC));

        int middle = (HEIGHT - ACCENT_HEIGHT) / 2;
        if (icon != null) {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(icon, ICON_X, middle - ICON_SIZE / 2, ICON_SIZE, ICON_SIZE, null);
        }

        Font nameFont = font(Font.BOLD, 36);
        g.setFont(nameFont);
        g.setColor(NAME);
        boolean hasVersion = version != null && !version.isBlank();
        int nameBaseline = hasVersion ? middle + 6 : middle + g.getFontMetrics().getAscent() / 2 - 4;
        g.drawString("WinGit", TEXT_X, nameBaseline);
        if (hasVersion) {
            g.setFont(font(Font.PLAIN, 15));
            g.setColor(VERSION);
            g.drawString(version, TEXT_X + 2, nameBaseline + 28);
        }
    }

    /** Segoe UI as FlatLaf uses it on Windows, else the system's sans serif. */
    private static Font font(int style, int size) {
        Font font = new Font("Segoe UI", style, size);
        return "Segoe UI".equals(font.getFamily()) ? font : new Font(Font.SANS_SERIF, style, size);
    }
}
