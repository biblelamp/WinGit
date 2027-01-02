package cz.wingit.ui.common;

import java.awt.Component;
import java.awt.Toolkit;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

import javax.swing.JTable;
import javax.swing.SwingUtilities;

/**
 * Double click (and double tap) on an item of a list, tree or table.
 * <p>
 * AWT counts a double click only when the pointer stays within a few pixels and does not move between
 * press and release. A finger moves more than that, so a double tap on a touch screen often gives no
 * {@code mouseClicked} with {@code getClickCount() == 2}. This helper counts two left-button releases on
 * the same item within the system double-click interval, at any distance.
 */
public final class DoubleClicks {

    private static final int DEFAULT_INTERVAL_MS = 500;

    private DoubleClicks() {
    }

    /**
     * Runs {@code action} when the user double-clicks or double-taps the same item.
     *
     * @param itemAt the item under the event point, or {@code null} for a point on no item
     * @param action receives the second release event
     */
    public static <T> void install(Component component, Function<MouseEvent, T> itemAt, Consumer<MouseEvent> action) {
        component.addMouseListener(new Detector<>(itemAt, action, systemInterval()));
    }

    /**
     * Item finder for a {@link JTable}: the view row under the event point, or {@code null} below the last row.
     */
    public static Integer tableRow(MouseEvent e) {
        JTable table = (JTable) e.getComponent();
        int row = table.rowAtPoint(e.getPoint());
        return row >= 0 && row < table.getRowCount() ? row : null;
    }

    static int systemInterval() {
        Object value = Toolkit.getDefaultToolkit().getDesktopProperty("awt.multiClickInterval");
        return value instanceof Integer && (Integer) value > 0 ? (Integer) value : DEFAULT_INTERVAL_MS;
    }

    /** Finds a double click from the time ({@link MouseEvent#getWhen()}) and item of two releases. */
    static final class Detector<T> extends MouseAdapter {

        private final Function<MouseEvent, T> itemAt;
        private final Consumer<MouseEvent> action;
        private final long intervalMs;
        private T lastItem;
        private long lastWhen;

        Detector(Function<MouseEvent, T> itemAt, Consumer<MouseEvent> action, long intervalMs) {
            this.itemAt = itemAt;
            this.action = action;
            this.intervalMs = intervalMs;
        }

        @Override
        public void mouseReleased(MouseEvent e) {
            if (!SwingUtilities.isLeftMouseButton(e) || e.isPopupTrigger()) {
                lastItem = null;
                return;
            }
            T item = itemAt.apply(e);
            if (item != null && Objects.equals(item, lastItem) && e.getWhen() - lastWhen <= intervalMs) {
                lastItem = null; // a third tap starts a new double click
                action.accept(e);
                return;
            }
            lastItem = item;
            lastWhen = e.getWhen();
        }
    }
}
