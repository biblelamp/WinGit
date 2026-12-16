package cz.wingit.ui.main;

import java.awt.Insets;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JToolBar;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;

import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Icons;

/**
 * Main toolbar: icon above label. Buttons without an action are placeholders (disabled) until
 * their Git operation is implemented.
 */
public final class MainToolBar extends JToolBar {

    private static final long serialVersionUID = 1L;

    /**
     * Inner padding of every toolbar button: top, left, bottom, right (FlatLaf scales it for HiDPI).
     * The left/right values make a button wider than its label; increase them for wider buttons.
     * FlatLaf's own default for toolbar buttons is 3 on every side.
     */
    static final Insets BUTTON_MARGIN = new Insets(3, 7, 3, 7);

    /**
     * Button ids; each maps to {@code toolbar.<id>} text, {@code toolbar.<id>.tooltip} and
     * {@code icons/toolbar/<id>.svg}.
     */
    static final String[][] GROUPS = {
            {"fetch", "pull", "push"},
            {"merge", "commit"},
            {"stage", "unstage"},
            {"discard", "delete"}, // apart from Unstage: Discard is not "undo the staging"
            {"stash", "history"},
    };

    private final transient Map<String, Action> actions;
    private final Map<String, JButton> buttons = new HashMap<>();

    /** @param actions button id to action; the button follows the action's enabled state */
    public MainToolBar(Map<String, Action> actions) {
        this.actions = actions;
        setFloatable(false);
        for (int i = 0; i < GROUPS.length; i++) {
            if (i > 0) {
                addSeparator();
            }
            for (String id : GROUPS[i]) {
                JButton button = createButton(id, actions.get(id));
                buttons.put(id, button);
                add(button);
            }
        }
    }

    /**
     * What Push would send: the label becomes e.g. "Push ↑3" and the tooltip names the commits, so the next
     * step after a commit or a merge is visible where it is taken. Empty: the plain label.
     *
     * @param count  the number of commits as shown (e.g. "3" or "99+")
     * @param branch the current branch
     */
    public void showPushCount(Optional<String> count, String branch) {
        JButton button = buttons.get("push");
        String label = Messages.get("toolbar.push");
        String tooltip = tooltip("push", actions.get("push"));
        if (count.isPresent()) {
            label = Messages.format("toolbar.push.count", label, count.get());
            tooltip += " \u2013 " + Messages.format("toolbar.push.pending", count.get(), branch);
        }
        button.setText(label);
        button.setToolTipText(tooltip);
    }

    JButton button(String id) {
        return buttons.get(id);
    }

    private static JButton createButton(String id, Action action) {
        JButton button = new JButton();
        if (action != null) {
            button.setAction(action);
        } else {
            button.setEnabled(false);
        }
        button.setToolTipText(tooltip(id, action));
        // Short toolbar label and icon instead of the menu text ("Commit...").
        button.setText(Messages.get("toolbar." + id));
        button.setIcon(Icons.toolbar(id));
        button.setVerticalTextPosition(SwingConstants.BOTTOM);
        button.setHorizontalTextPosition(SwingConstants.CENTER);
        button.setMargin(BUTTON_MARGIN); // width beyond the label: see BUTTON_MARGIN
        button.setFocusable(false);
        return button;
    }

    /** What the button does, its shortcut, or that it is not available yet. */
    static String tooltip(String id, Action action) {
        String text = Messages.get("toolbar." + id + ".tooltip");
        return action == null ? Messages.format("toolbar.notAvailable", text) : text + acceleratorHint(action);
    }

    private static String acceleratorHint(Action action) {
        Object key = action.getValue(Action.ACCELERATOR_KEY);
        if (!(key instanceof KeyStroke stroke)) {
            return "";
        }
        String modifiers = InputEvent.getModifiersExText(stroke.getModifiers());
        String keyText = KeyEvent.getKeyText(stroke.getKeyCode());
        return " (" + (modifiers.isEmpty() ? keyText : modifiers + "+" + keyText) + ")";
    }
}
