package cz.wingit.ui.common;

import javax.swing.Action;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;

/** Builds context menus from a plain list of items. */
public final class PopupMenus {

    /**
     * Action value: {@link Boolean#TRUE} hides the action's item in a context menu while it is disabled
     * (actions that fit only some of the selected objects).
     */
    public static final String HIDE_WHEN_DISABLED = "wingit.hideWhenDisabled";

    private PopupMenus() {
    }

    /**
     * A context menu with {@code items} in order: an {@link Action}, a {@link JMenuItem} (e.g. a submenu)
     * or {@code null} for a separator.
     */
    public static JPopupMenu of(Object... items) {
        JPopupMenu popup = new JPopupMenu();
        for (Object item : items) {
            if (item == null) {
                popup.addSeparator();
            } else if (item instanceof JMenuItem menuItem) {
                popup.add(menuItem);
            } else {
                add(popup, (Action) item);
            }
        }
        return popup;
    }

    private static void add(JPopupMenu popup, Action action) {
        JMenuItem item = popup.add(action);
        if (Boolean.TRUE.equals(action.getValue(HIDE_WHEN_DISABLED))) {
            item.setVisible(action.isEnabled());
            action.addPropertyChangeListener(e -> {
                if ("enabled".equals(e.getPropertyName())) {
                    item.setVisible(action.isEnabled());
                }
            });
        }
    }
}
