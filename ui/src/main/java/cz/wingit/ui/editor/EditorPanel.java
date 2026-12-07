package cz.wingit.ui.editor;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.KeyStroke;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import javax.swing.text.BadLocationException;

import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rtextarea.RTextScrollPane;

import com.formdev.flatlaf.util.UIScale;

import cz.wingit.core.text.TextDocument;
import cz.wingit.core.text.UnencodableTextException;
import cz.wingit.ui.EditorFont;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.CodeAreas;
import cz.wingit.ui.common.Dialogs;
import cz.wingit.ui.common.SeparatorBorder;

/**
 * The content of an {@link EditorWindow}: the text of one file with syntax highlighting, line numbers,
 * undo, search, a menu bar and a status line (cursor position, line endings, encoding). Saving writes the
 * file as it was written: the same encoding and line endings (see {@link TextDocument}).
 */
final class EditorPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private final transient Path file;
    private transient TextDocument document;
    /** When the file was last read or written here; null if unknown. */
    private transient FileTime written;
    private boolean dirty;
    private final transient Runnable onDirtyChange;
    private final RSyntaxTextArea area = new RSyntaxTextArea();
    private final RTextScrollPane scroll = new RTextScrollPane(area);
    private final EditorSearchBar searchBar = new EditorSearchBar(area);
    private final JLabel encodingLabel = statusLabel("editor.status.encoding.tooltip");
    private final JLabel endingsLabel = statusLabel("editor.status.endings.tooltip");
    private final JLabel positionLabel = statusLabel(null);
    private final transient Runnable fontListener = this::applyEditorFont;
    private final Action undo = action("editor.undo", () -> area.undoLastAction());
    private final Action redo = action("editor.redo", () -> area.redoLastAction());
    private final Action cut = action("editor.cut", () -> area.cut());
    private final Action copy = action("editor.copy", () -> area.copy());
    private final Action paste = action("editor.paste", () -> area.paste());
    private final Action delete = action("editor.delete", () -> area.replaceSelection(""));
    private final Action selectAll = action("editor.selectAll", () -> area.selectAll());
    private final Action save = action("editor.save", this::save);
    private final Action find = action("editor.find", () -> searchBar.open());
    private final Action findNext = action("editor.findNext", () -> searchBar.find(true));
    private final Action findPrevious = action("editor.findPrevious", () -> searchBar.find(false));
    private final Action close;
    private final JMenuBar menuBar;

    /**
     * @param written       when the file was read (to notice a change by another program before saving)
     * @param close         closes the window (asking first, see {@link #askToClose()})
     * @param onDirtyChange runs when unsaved changes appear or are saved
     */
    EditorPanel(Path file, TextDocument document, FileTime written, Runnable close, Runnable onDirtyChange) {
        super(new BorderLayout());
        this.file = file;
        this.document = document;
        this.written = written;
        this.onDirtyChange = onDirtyChange;
        this.close = action("editor.close", close);

        CodeAreas.applyThemeColors(area, scroll.getGutter());
        applyEditorFont(); // after the dark scheme, which sets its own base font
        area.setSyntaxEditingStyle(CodeAreas.syntaxStyle(file.getFileName().toString()));
        area.setHighlightSecondaryLanguages(false);
        area.setCodeFoldingEnabled(false);
        area.setText(document.text());
        area.setCaretPosition(0);
        area.discardAllEdits(); // loading the text is not an edit to undo
        area.setPopupMenu(createPopupMenu());
        area.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                setDirty(true);
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                setDirty(true);
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                // attributes only (highlighting)
            }
        });
        area.addCaretListener(e -> updatePosition());
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setLineNumbersEnabled(true);

        JPanel center = new JPanel(new BorderLayout());
        center.add(searchBar, BorderLayout.NORTH);
        center.add(scroll, BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);
        add(createStatusLine(), BorderLayout.SOUTH);
        menuBar = createMenuBar();
        updateStatus();
    }

    @Override
    public void addNotify() {
        super.addNotify();
        EditorFont.addChangeListener(fontListener);
        applyEditorFont(); // may have changed while not shown
    }

    @Override
    public void removeNotify() {
        EditorFont.removeChangeListener(fontListener);
        super.removeNotify();
    }

    JMenuBar menuBar() {
        return menuBar;
    }

    Path file() {
        return file;
    }

    boolean isDirty() {
        return dirty;
    }

    /** "name – folder" of the window title, with "*" in front while there are unsaved changes. */
    String title() {
        Path folder = file.getParent();
        String title = Messages.format("editor.title", file.getFileName().toString(),
                folder == null ? "" : folder.toString());
        return dirty ? "*" + title : title;
    }

    void focusText() {
        area.requestFocusInWindow();
    }

    /** Whether the text differs from the file as last read or saved. */
    boolean hasUnsavedChanges() {
        return dirty && !text().equals(document.text());
    }

    /**
     * Whether the window may close: no unsaved changes, or the user saved them or chose to drop them.
     */
    boolean askToClose() {
        if (!hasUnsavedChanges()) {
            return true;
        }
        String yes = Messages.get("editor.unsaved.save");
        String no = Messages.get("editor.unsaved.discard");
        String cancel = Messages.get("editor.unsaved.cancel");
        int choice = Dialogs.showOptionDialog(this,
                Dialogs.wrapped(Messages.format("editor.unsaved.message", file.getFileName().toString())),
                Messages.get("editor.unsaved.title"), JOptionPane.YES_NO_CANCEL_OPTION,
                JOptionPane.WARNING_MESSAGE, null, new Object[] {yes, no, cancel}, yes);
        if (choice == 0) {
            return save();
        }
        return choice == 1;
    }

    /** Writes the text to the file; false (after telling why) if it was not written. */
    boolean save() {
        try {
            FileTime now = Files.exists(file) ? Files.getLastModifiedTime(file) : null;
            if (written != null && now != null && !now.equals(written)
                    && !Dialogs.confirmWarning(this, Messages.get("editor.changedOnDisk.title"),
                            Dialogs.wrapped(Messages.format("editor.changedOnDisk.message", file.toString())))) {
                return false;
            }
            writeFile();
            return true;
        } catch (UnencodableTextException e) {
            selectAt(e.line(), e.column(), e.character().length());
            Dialogs.showError(this, Messages.get("editor.error.save.title"), Messages.format(
                    "editor.error.unencodable", e.character(), String.valueOf(e.line()), String.valueOf(e.column()),
                    e.encoding()));
            return false;
        } catch (IOException e) {
            Dialogs.showError(this, Messages.get("editor.error.save.title"), e);
            return false;
        }
    }

    /** Writes the text to the file without asking. */
    void writeFile() throws IOException {
        document = document.write(file, text());
        written = Files.getLastModifiedTime(file);
        setDirty(false);
        updateStatus();
    }

    /** The text with {@code \n} only: a pasted {@code \r} would end up doubled before the line ending of the file. */
    private String text() {
        return area.getText().replace("\r\n", "\n").replace('\r', '\n');
    }

    /** Selects {@code length} characters at {@code line}:{@code column} (both from 1). */
    private void selectAt(int line, int column, int length) {
        try {
            int start = area.getLineStartOffset(line - 1) + column - 1;
            area.select(start, start + length);
        } catch (BadLocationException e) {
            // the text changed meanwhile: nothing to point at
        }
    }

    private void setDirty(boolean value) {
        if (dirty != value) {
            dirty = value;
            onDirtyChange.run();
        }
    }

    private void updateStatus() {
        encodingLabel.setText(document.encodingName());
        endingsLabel.setText(Messages.get("editor.status.endings." + document.lineEndings().name()));
        updatePosition();
    }

    private void updatePosition() {
        int line = area.getCaretLineNumber();
        int column = 1;
        try {
            column = area.getCaretPosition() - area.getLineStartOffset(line) + 1;
        } catch (BadLocationException e) {
            // keep 1
        }
        positionLabel.setText(Messages.format("editor.status.position", String.valueOf(line + 1), String.valueOf(column)));
    }

    private void applyEditorFont() {
        Font font = EditorFont.current().toFont();
        if (!font.equals(area.getFont())) {
            area.setFont(font);
            scroll.getGutter().setLineNumberFont(font);
        }
    }

    private JComponent createStatusLine() {
        JPanel line = new JPanel(new FlowLayout(FlowLayout.RIGHT, UIScale.scale(16), UIScale.scale(3)));
        line.setBorder(SeparatorBorder.top(0, 0));
        line.add(positionLabel);
        line.add(endingsLabel);
        line.add(encodingLabel);
        return line;
    }

    private static JLabel statusLabel(String tooltipKey) {
        JLabel label = new JLabel(" ");
        label.putClientProperty("FlatLaf.styleClass", "small");
        if (tooltipKey != null) {
            label.setToolTipText(Messages.get(tooltipKey));
        }
        return label;
    }

    /**
     * File and Edit menus. Their shortcuts work in the whole window; while the text has the focus, its own
     * keys (undo, copy, ...) come first, so each key acts once.
     */
    private JMenuBar createMenuBar() {
        int mask = menuMask();
        JMenu fileMenu = new JMenu(Messages.get("editor.menu.file"));
        fileMenu.add(item(save, KeyStroke.getKeyStroke(KeyEvent.VK_S, mask)));
        fileMenu.addSeparator();
        fileMenu.add(item(close, KeyStroke.getKeyStroke(KeyEvent.VK_W, mask)));

        JMenu editMenu = new JMenu(Messages.get("editor.menu.edit"));
        editMenu.add(item(undo, KeyStroke.getKeyStroke(KeyEvent.VK_Z, mask)));
        editMenu.add(item(redo, KeyStroke.getKeyStroke(KeyEvent.VK_Y, mask)));
        editMenu.addSeparator();
        editMenu.add(item(cut, KeyStroke.getKeyStroke(KeyEvent.VK_X, mask)));
        editMenu.add(item(copy, KeyStroke.getKeyStroke(KeyEvent.VK_C, mask)));
        editMenu.add(item(paste, KeyStroke.getKeyStroke(KeyEvent.VK_V, mask)));
        editMenu.add(item(delete, KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0)));
        editMenu.addSeparator();
        editMenu.add(item(selectAll, KeyStroke.getKeyStroke(KeyEvent.VK_A, mask)));
        editMenu.addSeparator();
        editMenu.add(item(find, KeyStroke.getKeyStroke(KeyEvent.VK_F, mask)));
        editMenu.add(item(findNext, KeyStroke.getKeyStroke(KeyEvent.VK_F3, 0)));
        editMenu.add(item(findPrevious, KeyStroke.getKeyStroke(KeyEvent.VK_F3, InputEvent.SHIFT_DOWN_MASK)));
        editMenu.addMenuListener(new MenuListener() {
            @Override
            public void menuSelected(MenuEvent e) {
                updateEditActions();
            }

            @Override
            public void menuDeselected(MenuEvent e) {
                enableEditActions(); // the keys work whenever the text area can do it
            }

            @Override
            public void menuCanceled(MenuEvent e) {
                enableEditActions();
            }
        });
        // The text area has its own meaning for some of these keys (or none): ours win there.
        for (Action action : new Action[] {save, close, find, findNext, findPrevious}) {
            KeyStroke key = (KeyStroke) action.getValue(Action.ACCELERATOR_KEY);
            String name = (String) action.getValue(Action.NAME);
            area.getInputMap().put(key, name);
            area.getActionMap().put(name, action);
        }

        JMenuBar bar = new JMenuBar();
        bar.add(fileMenu);
        bar.add(editMenu);
        return bar;
    }

    /**
     * Our own menu instead of RSyntaxTextArea's, which follows the system language rather than WinGit's.
     */
    private JPopupMenu createPopupMenu() {
        JPopupMenu menu = new JPopupMenu();
        for (Action action : new Action[] {undo, redo, null, cut, copy, paste, delete, null, selectAll}) {
            if (action == null) {
                menu.addSeparator();
            } else {
                menu.add(new JMenuItem(action));
            }
        }
        menu.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                updateEditActions();
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
                enableEditActions();
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e) {
                enableEditActions();
            }
        });
        return menu;
    }

    /** While a menu is open: only what can be done now is enabled. */
    private void updateEditActions() {
        boolean selection = area.getSelectionStart() != area.getSelectionEnd();
        undo.setEnabled(area.canUndo());
        redo.setEnabled(area.canRedo());
        cut.setEnabled(selection);
        copy.setEnabled(selection);
        delete.setEnabled(selection);
    }

    /** Closed menus: all enabled, so their shortcuts work (doing nothing where there is nothing to do). */
    private void enableEditActions() {
        for (Action action : new Action[] {undo, redo, cut, copy, delete}) {
            action.setEnabled(true);
        }
    }

    private static JMenuItem item(Action action, KeyStroke key) {
        action.putValue(Action.ACCELERATOR_KEY, key);
        return new JMenuItem(action);
    }

    private static Action action(String nameKey, Runnable run) {
        return new AbstractAction(Messages.get(nameKey)) {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                run.run();
            }
        };
    }

    /** Ctrl (Cmd on macOS); there is no toolkit without a display (tests). */
    private static int menuMask() {
        return GraphicsEnvironment.isHeadless() ? InputEvent.CTRL_DOWN_MASK
                : Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
    }

    // For tests.
    RSyntaxTextArea textArea() {
        return area;
    }

    EditorSearchBar searchBar() {
        return searchBar;
    }

    String statusText() {
        return positionLabel.getText() + " | " + endingsLabel.getText() + " | " + encodingLabel.getText();
    }
}
