package cz.wingit.ui.editor;

import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;

import javax.swing.AbstractAction;
import javax.swing.AbstractButton;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rtextarea.SearchContext;
import org.fife.ui.rtextarea.SearchEngine;
import org.fife.ui.rtextarea.SearchResult;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.icons.FlatClearIcon;
import com.formdev.flatlaf.icons.FlatSearchIcon;

import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Icons;
import cz.wingit.ui.common.SeparatorBorder;

/**
 * Search line of the text editor, above the text: hidden until {@link #open()} (Ctrl+F), Esc closes it.
 * Searches as you type from the cursor, marks all matches; Enter / Shift+Enter (F3 / Shift+F3) go to the
 * next / previous one, wrapping around.
 */
final class EditorSearchBar extends JPanel {

    private static final long serialVersionUID = 1L;

    private final RSyntaxTextArea area;
    private final JTextField field = new JTextField(24);
    private final JToggleButton matchCase = new JToggleButton("Aa");
    private final JLabel count = new JLabel();
    private final JButton previous = new JButton();
    private final JButton next = new JButton();

    EditorSearchBar(RSyntaxTextArea area) {
        super(new FlowLayout(FlowLayout.LEFT, 4, 2));
        this.area = area;
        setBorder(SeparatorBorder.bottom(0, 2));
        field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, Messages.get("editor.search.placeholder"));
        field.putClientProperty(FlatClientProperties.TEXT_FIELD_LEADING_ICON, new FlatSearchIcon());
        field.putClientProperty(FlatClientProperties.TEXT_FIELD_SHOW_CLEAR_BUTTON, true);
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                searchFromSelectionStart();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                searchFromSelectionStart();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                searchFromSelectionStart();
            }
        });
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "nextMatch", () -> find(true));
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK), "previousMatch",
                () -> find(false));
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "close", this::close);

        count.setForeground(UIManager.getColor("Label.disabledForeground"));
        matchCase.addActionListener(e -> searchFromSelectionStart());
        add(field);
        add(count);
        add(toolButton(previous, Icons.diff("previous-change"), "diff.search.previous.tooltip", () -> find(false)));
        add(toolButton(next, Icons.diff("next-change"), "diff.search.next.tooltip", () -> find(true)));
        add(toolButton(matchCase, null, "diff.search.matchCase.tooltip", null));
        add(toolButton(new JButton(), new FlatClearIcon(), "diff.search.close.tooltip", this::close));
        updateArrows();
        setVisible(false);
    }

    /** Shows the search line with the selected text (of one line) to search for, the cursor in it. */
    void open() {
        String selected = area.getSelectedText();
        if (selected != null && !selected.isEmpty() && selected.indexOf('\n') < 0) {
            field.setText(selected);
        }
        setVisible(true);
        field.selectAll();
        field.requestFocusInWindow();
        revalidate();
    }

    /** Hides the search line, removes the marks and puts the cursor back into the text. */
    void close() {
        setVisible(false);
        SearchEngine.markAll(area, new SearchContext());
        count.setText("");
        area.requestFocusInWindow();
    }

    /** The next (or previous) match; opens the search line if there is nothing to search for yet. */
    void find(boolean forward) {
        if (field.getText().isEmpty()) {
            open();
            return;
        }
        if (!isVisible()) {
            setVisible(true);
            revalidate();
        }
        show(SearchEngine.find(area, context(forward)));
    }

    /** While typing: the first match at or after the start of the selection, so the text grows in place. */
    private void searchFromSelectionStart() {
        updateArrows();
        if (!isVisible()) {
            return;
        }
        if (field.getText().isEmpty()) {
            SearchEngine.markAll(area, new SearchContext());
            count.setText("");
            return;
        }
        area.setCaretPosition(Math.min(area.getSelectionStart(), area.getDocument().getLength()));
        show(SearchEngine.find(area, context(true)));
    }

    private SearchContext context(boolean forward) {
        SearchContext context = new SearchContext(field.getText(), matchCase.isSelected());
        context.setSearchForward(forward);
        context.setMarkAll(true);
        context.setSearchWrap(true);
        return context;
    }

    private void show(SearchResult result) {
        int marked = result.getMarkedCount();
        count.setText(marked == 0 ? Messages.get("diff.search.none") : Messages.format("diff.search.count", marked));
    }

    private void updateArrows() {
        boolean hasText = !field.getText().isEmpty();
        previous.setEnabled(hasText);
        next.setEnabled(hasText);
    }

    private void bind(KeyStroke key, String name, Runnable action) {
        field.getInputMap(JComponent.WHEN_FOCUSED).put(key, name);
        field.getActionMap().put(name, new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    private static AbstractButton toolButton(AbstractButton button, Icon icon, String tooltipKey, Runnable action) {
        if (icon != null) {
            button.setIcon(icon);
        }
        button.setToolTipText(Messages.get(tooltipKey));
        button.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
        button.setFocusable(false);
        if (action != null) {
            button.addActionListener(e -> action.run());
        }
        return button;
    }

    // For tests.
    JTextField field() {
        return field;
    }

    String countText() {
        return count.getText();
    }
}
