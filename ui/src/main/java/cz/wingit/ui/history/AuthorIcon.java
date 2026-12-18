package cz.wingit.ui.history;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;

import javax.swing.Icon;

import cz.wingit.core.log.CommitInfo;

/** A circle with the picture of a commit author, or with the initials. One instance paints all rows. */
final class AuthorIcon implements Icon {

    private static final float DIMMED_ALPHA = 0.5f;

    private final AuthorPictures pictures;
    private CommitInfo commit;
    private Font font;
    private int size;

    AuthorIcon(AuthorPictures pictures) {
        this.pictures = pictures;
    }

    /** What to paint next: {@code newSize} is the diameter, {@code base} the font of the table. */
    void set(CommitInfo newCommit, Font base, int newSize) {
        commit = newCommit;
        size = newSize;
        font = base.deriveFont(Font.BOLD, newSize * 0.45f);
    }

    @Override
    public int getIconWidth() {
        return size;
    }

    @Override
    public int getIconHeight() {
        return size;
    }

    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (commit.unpulled()) { // like the text of the row
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, DIMMED_ALPHA));
            }
            AuthorPicture picture = pictures.get(commit.authorEmail());
            if (picture != null) {
                int pixels = Math.max(1, (int) Math.round(size * g2.getTransform().getScaleX()));
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g2.drawImage(picture.circle(pixels), x, y, size, size, null);
            } else {
                paintInitials(g2, x, y);
            }
        } finally {
            g2.dispose();
        }
    }

    private void paintInitials(Graphics2D g2, int x, int y) {
        g2.setColor(Initials.color(commit.author(), commit.authorEmail()));
        g2.fill(new Ellipse2D.Double(x, y, size, size));
        g2.setColor(Color.WHITE);
        FontRenderContext context = new FontRenderContext(null, true, true);
        GlyphVector letters = font.createGlyphVector(context, Initials.of(commit.author(), commit.authorEmail()));
        Rectangle2D bounds = letters.getVisualBounds();
        // all letters on one line: centered by the height of "H", not by their own (accents, descenders)
        double capHeight = font.createGlyphVector(context, "H").getVisualBounds().getHeight();
        double left = x + (size - bounds.getWidth()) / 2 - bounds.getX();
        double baseline = y + (size + capHeight) / 2;
        g2.fill(letters.getOutline((float) left, (float) baseline));
    }
}
