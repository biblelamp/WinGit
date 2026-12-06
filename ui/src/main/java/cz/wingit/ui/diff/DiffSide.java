package cz.wingit.ui.diff;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.Rectangle;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.KeyStroke;
import javax.swing.UIManager;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultHighlighter;
import javax.swing.text.Highlighter;

import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.fife.ui.rtextarea.LineNumberFormatter;
import org.fife.ui.rtextarea.RTextScrollPane;

import cz.wingit.core.diff.DiffRow;
import cz.wingit.core.diff.InlineDiff;
import cz.wingit.ui.EditorFont;
import cz.wingit.ui.Messages;
import cz.wingit.ui.Theme;

/**
 * One side of the side-by-side view: caption, read-only text with syntax highlighting, change
 * highlights and the real line numbers of this side (filler lines have none).
 */
final class DiffSide extends JPanel {

    private static final long serialVersionUID = 1L;

    // Line backgrounds (translucent, so they follow the background of the theme): a deleted or added line
    // in full color, a changed line lighter, with its changed words (InlineDiff) in full color on top.
    // The dark themes need stronger colors: mixed with a near-black background the light ones fade away.
    static final LineColors LIGHT_COLORS = new LineColors(90, 36, 40, 80, 85); // deleted about #F7C5C8 on white
    static final LineColors DARK_COLORS = new LineColors(140, 80, 80, 150, 150);
    static final Color FILLER = new Color(128, 128, 128, 28);
    static final Color MATCH = new Color(0xFF, 0xC8, 0x00, 110);
    static final Color CURRENT_MATCH = new Color(0xFF, 0x80, 0x00, 190);
    private static final Highlighter.HighlightPainter MATCH_PAINTER =
            new DefaultHighlighter.DefaultHighlightPainter(MATCH);
    private static final Highlighter.HighlightPainter CURRENT_MATCH_PAINTER =
            new DefaultHighlighter.DefaultHighlightPainter(CURRENT_MATCH);


    private static final String DARK_SCHEME = "/org/fife/ui/rsyntaxtextarea/themes/dark.xml";

    private final boolean leftSide;
    /** Line and word backgrounds for the installed theme. */
    private final LineColors colors = Theme.current().isDark() ? DARK_COLORS : LIGHT_COLORS;
    private final JLabel caption = new JLabel(" ");
    private final DiffTextArea area = new DiffTextArea();
    /** The other side, as wide as this one ({@link #pairWith}); {@code null} if alone. */
    private DiffSide partner;
    private final RTextScrollPane scroll = new RTextScrollPane(area);
    /** Real line number per visual line (index = visual line - 1); 0 for fillers. */
    private int[] lineNumbers = new int[0];
    private int maxLineNumber;
    /** Highlights of the search matches on this side. */
    private final List<Object> matchHighlights = new ArrayList<>();
    /** Highlights of the changed words of changed lines on this side. */
    private final List<Object> wordHighlights = new ArrayList<>();
    private final JMenuItem copyItem = new JMenuItem(Messages.get("diff.menu.copy"));
    private final JMenuItem findItem = new JMenuItem(Messages.get("diff.menu.find"));
    private final JPopupMenu.Separator findSeparator = new JPopupMenu.Separator();
    private Runnable findAction;
    /** Follows the font chosen in the Settings dialog while this side is shown. */
    private final transient Runnable fontListener = this::applyEditorFont;

    DiffSide(boolean leftSide) {
        super(new BorderLayout());
        this.leftSide = leftSide;
        if (Theme.current().isDark()) {
            applyDarkColors();
        }
        applyEditorFont(); // after the dark scheme, which sets its own base font
        area.setEditable(false);
        area.setHighlightCurrentLine(false);
        area.setCodeFoldingEnabled(false);
        // No background behind embedded languages (PHP in HTML, <script>, <style>): it looks like a change.
        area.setHighlightSecondaryLanguages(false);
        // Read-only, yet the caret shows where keyboard selection (Shift+arrows) starts: Swing hides the
        // caret of a non-editable field on focus, so it is shown again right after.
        area.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                area.getCaret().setVisible(true);
            }
        });
        area.setSyntaxEditingStyle(SyntaxConstants.SYNTAX_STYLE_NONE);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getGutter().setLineNumberFormatter(new LineNumberFormatter() {
            @Override
            public String format(int lineNumber) {
                int index = lineNumber - 1;
                return index >= 0 && index < lineNumbers.length && lineNumbers[index] > 0
                        ? Integer.toString(lineNumbers[index]) : "";
            }

            @Override
            public int getMaxLength(int maxLineNumberInDocument) {
                return Math.max(2, Integer.toString(Math.max(1, maxLineNumber)).length());
            }
        });
        area.setPopupMenu(createPopupMenu());
        caption.putClientProperty("FlatLaf.styleClass", "small");
        caption.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));
        add(caption, BorderLayout.NORTH);
        add(scroll, BorderLayout.CENTER);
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

    /** The text and the line numbers in the font chosen in the Settings dialog. */
    private void applyEditorFont() {
        Font font = EditorFont.current().toFont();
        if (!font.equals(area.getFont())) {
            area.setFont(font);
            scroll.getGutter().setLineNumberFont(font);
        }
    }

    // For tests.
    Font textFont() {
        return area.getFont();
    }

    /** RSyntaxTextArea's own dark scheme (text, syntax colors, gutter); the scroll pane must exist already. */
    private void applyDarkColors() {
        try (InputStream in = RSyntaxTextArea.class.getResourceAsStream(DARK_SCHEME)) {
            if (in != null) {
                org.fife.ui.rsyntaxtextarea.Theme.load(in, area.getFont()).apply(area);
            }
        } catch (IOException e) {
            // keep the default colors; the diff stays readable
        }
        if (Theme.current() == Theme.Mode.DARK_CONTRAST) {
            // the scheme's gray-blue background would stand out from the near-black lists around it
            Color background = UIManager.getColor("TextArea.background");
            area.setBackground(background);
            scroll.getGutter().setBackground(background);
        }
    }

    /**
     * Our own context menu instead of RSyntaxTextArea's: that one follows the system language rather than
     * WinGit's (and has no Czech), and offers editing and folding that a read-only diff does not need.
     * The shortcuts are only shown here; the keys work through the text area and the diff pane.
     */
    private JPopupMenu createPopupMenu() {
        // Ctrl (Cmd on macOS); there is no toolkit without a display (tests)
        int menuMask = GraphicsEnvironment.isHeadless() ? KeyEvent.CTRL_DOWN_MASK
                : Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        copyItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_C, menuMask));
        copyItem.addActionListener(e -> area.copy());
        JMenuItem selectAll = new JMenuItem(Messages.get("diff.menu.selectAll"));
        selectAll.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_A, menuMask));
        selectAll.addActionListener(e -> {
            area.requestFocusInWindow();
            area.selectAll();
        });
        findItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F, menuMask));
        findItem.addActionListener(e -> {
            if (findAction != null) {
                findAction.run();
            }
        });

        JPopupMenu menu = new JPopupMenu();
        menu.add(copyItem);
        menu.add(selectAll);
        menu.add(findSeparator);
        menu.add(findItem);
        menu.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                updatePopupMenu();
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
                // nothing to do
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e) {
                // nothing to do
            }
        });
        updatePopupMenu();
        return menu;
    }

    /** Copy only with a selection; Find only when the pane offers a search. */
    void updatePopupMenu() {
        copyItem.setEnabled(area.getSelectionStart() != area.getSelectionEnd());
        findItem.setVisible(findAction != null);
        findSeparator.setVisible(findAction != null);
    }

    /** What the context menu's Find item does (opens the search bar); {@code null} hides the item. */
    void setFindAction(Runnable action) {
        findAction = action;
        updatePopupMenu();
    }

    RTextScrollPane scrollPane() {
        return scroll;
    }

    /**
     * Makes both sides as wide as the wider text, so they get the same horizontal scroll range (and both
     * show a horizontal scroll bar or neither, which keeps their rows aligned).
     */
    void pairWith(DiffSide other) {
        partner = other;
        other.partner = this;
    }

    RSyntaxTextArea textArea() {
        return area;
    }

    void setCaption(String text) {
        caption.setText(text);
    }

    /**
     * Shows this side of the rows; keeps the scroll position when the same file is refreshed.
     *
     * @param changedWords per row, the changed words of a {@link DiffRow.Type#CHANGED} row, else null
     */
    void setRows(List<DiffRow> rows, List<InlineDiff.Result> changedWords, String syntaxStyle) {
        StringBuilder text = new StringBuilder();
        int[] numbers = new int[rows.size()];
        int max = 0;
        for (int i = 0; i < rows.size(); i++) {
            DiffRow row = rows.get(i);
            String line = leftSide ? row.leftText() : row.rightText();
            numbers[i] = leftSide ? row.leftLine() : row.rightLine();
            max = Math.max(max, numbers[i]);
            if (i > 0) {
                text.append('\n');
            }
            text.append(line == null ? "" : line);
        }
        lineNumbers = numbers;
        maxLineNumber = max;
        clearMatches();
        clearHighlights(wordHighlights);

        area.setSyntaxEditingStyle(syntaxStyle);
        area.removeAllLineHighlights();
        area.setText(text.toString());
        area.setCaretPosition(0);
        if (partner != null) {
            partner.area.revalidate(); // its width follows this text too
        }
        for (int i = 0; i < rows.size(); i++) {
            Color color = highlight(rows.get(i));
            if (color != null) {
                try {
                    area.addLineHighlight(i, color);
                } catch (BadLocationException e) {
                    // cannot happen: the text has exactly rows.size() lines
                }
            }
            InlineDiff.Result words = changedWords.get(i);
            if (words != null) {
                highlightWords(i, leftSide ? words.left() : words.right());
            }
        }
        scroll.getGutter().repaint();
    }

    private void highlightWords(int row, List<InlineDiff.Range> ranges) {
        Highlighter.HighlightPainter painter = leftSide ? colors.wordsLeftPainter : colors.wordsRightPainter;
        try {
            int offset = area.getLineStartOffset(row);
            for (InlineDiff.Range range : ranges) {
                wordHighlights.add(area.getHighlighter().addHighlight(offset + range.start(),
                        offset + range.end(), painter));
            }
        } catch (BadLocationException e) {
            // cannot happen: the ranges are within the line of this row
        }
    }

    /** Number of changed-word highlights shown (tests). */
    int changedWordCount() {
        return wordHighlights.size();
    }

    private Color highlight(DiffRow row) {
        switch (row.type()) {
            case CHANGED:
                return leftSide ? colors.changedLeft : colors.changedRight;
            case DELETED:
                return leftSide ? colors.deleted : FILLER;
            case ADDED:
                return leftSide ? FILLER : colors.added;
            case SAME:
            default:
                return null;
        }
    }

    /** Highlights the matches of this side; {@code current} (of either side, or null) stands out. */
    void showMatches(List<DiffSearch.Match> matches, DiffSearch.Match current) {
        clearMatches();
        for (DiffSearch.Match match : matches) {
            if (match.left() != leftSide) {
                continue;
            }
            try {
                int offset = area.getLineStartOffset(match.row());
                matchHighlights.add(area.getHighlighter().addHighlight(offset + match.start(),
                        offset + match.end(), match.equals(current) ? CURRENT_MATCH_PAINTER : MATCH_PAINTER));
            } catch (BadLocationException e) {
                // the match belongs to rows not shown (any more); skip it
            }
        }
    }

    private void clearMatches() {
        clearHighlights(matchHighlights);
    }

    private void clearHighlights(List<Object> highlights) {
        for (Object highlight : highlights) {
            area.getHighlighter().removeHighlight(highlight);
        }
        highlights.clear();
    }

    /** Scrolls a match of this side into view, with {@code contextLines} lines above and below it. */
    void scrollToMatch(DiffSearch.Match match, int contextLines) {
        try {
            int offset = area.getLineStartOffset(match.row());
            Rectangle2D start = area.modelToView2D(offset + match.start());
            Rectangle2D end = area.modelToView2D(offset + match.end());
            if (start == null || end == null) {
                return; // not laid out yet
            }
            Rectangle bounds = start.createUnion(end).getBounds();
            int context = contextLines * area.getLineHeight();
            bounds.y -= context;
            bounds.height += 2 * context;
            area.scrollRectToVisible(bounds);
        } catch (BadLocationException e) {
            // the match belongs to rows not shown (any more)
        }
    }

    /** Real line number shown in the gutter for a visual line (1-based), "" for fillers (tests). */
    String gutterText(int visualLine) {
        return scroll.getGutter().getLineNumberFormatter().format(visualLine);
    }

    /** Text area at least as wide as the text of the {@link #partner}. */
    private final class DiffTextArea extends RSyntaxTextArea {

        private static final long serialVersionUID = 1L;

        @Override
        public Dimension getPreferredSize() {
            Dimension size = super.getPreferredSize();
            if (partner != null) {
                size.width = Math.max(size.width, partner.area.ownWidth());
            }
            return size;
        }

        /** Preferred width of its own text. */
        int ownWidth() {
            return super.getPreferredSize().width;
        }
    }

    /** Translucent backgrounds of changed lines and words; the alphas are out of 255. */
    static final class LineColors {
        private static final int RED = 0xE85C64;
        private static final int GREEN = 0x5CC85C;

        final Color deleted;
        final Color added;
        final Color changedLeft;
        final Color changedRight;
        final Color wordsLeft;
        final Color wordsRight;
        final Highlighter.HighlightPainter wordsLeftPainter;
        final Highlighter.HighlightPainter wordsRightPainter;

        LineColors(int line, int changedLeftAlpha, int changedRightAlpha, int wordsLeftAlpha, int wordsRightAlpha) {
            deleted = translucent(RED, line);
            added = translucent(GREEN, line);
            changedLeft = translucent(RED, changedLeftAlpha);
            changedRight = translucent(GREEN, changedRightAlpha);
            wordsLeft = translucent(RED, wordsLeftAlpha);
            wordsRight = translucent(GREEN, wordsRightAlpha);
            wordsLeftPainter = new DefaultHighlighter.DefaultHighlightPainter(wordsLeft);
            wordsRightPainter = new DefaultHighlighter.DefaultHighlightPainter(wordsRight);
        }

        private static Color translucent(int rgb, int alpha) {
            return new Color((alpha << 24) | rgb, true);
        }
    }
}
