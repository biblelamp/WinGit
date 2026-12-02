package cz.wingit.ui.diff;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.GridBagLayout;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.text.BadLocationException;

import org.fife.ui.rsyntaxtextarea.FileTypeUtil;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;

import cz.wingit.core.diff.DiffReader;
import cz.wingit.core.diff.DiffRow;
import cz.wingit.core.diff.InlineDiff;
import cz.wingit.core.diff.FileDiff;
import cz.wingit.core.diff.FileVersion;
import cz.wingit.core.merge.ConflictText;
import cz.wingit.ui.Messages;

/**
 * Side-by-side display of a {@link FileDiff}, or a centered message (no file, loading, binary...).
 * Both sides scroll vertically together; their lines are aligned by filler lines. "Next/previous change"
 * scroll a changed fragment to the top, with a few lines of context above it.
 */
final class DiffView extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final String MESSAGE = "message";
    private static final String DIFF = "diff";

    private final CardLayout cards = new CardLayout();
    private final JLabel message = new JLabel();
    private final DiffSide left = new DiffSide(true);
    private final DiffSide right = new DiffSide(false);
    /** Marks of the changes along the right edge, like a map of the whole file. */
    private final DiffOverview overview = new DiffOverview(this::scrollToRow);
    private String shownPath;

    /** Lines of context shown above a fragment that "next/previous change" scrolled to. */
    static final int CONTEXT_LINES = 3;
    /** First row of each changed fragment of the shown diff. */
    private List<Integer> changes = List.of();
    /** Fragment the user navigated to last, -1 for none. */
    private int current = -1;
    /** Top line after that navigation; if the view is scrolled elsewhere, navigation starts from there. */
    private int navigatedTop = -1;
    private final List<Runnable> navigationListeners = new ArrayList<>();
    /** The sides, with the buttons of each conflict above them while a conflict is shown. */
    private final JLayeredPane layers = new JLayeredPane() {
        private static final long serialVersionUID = 1L;

        @Override
        public void doLayout() {
            split.setBounds(0, 0, getWidth(), getHeight());
            positionChoosers();
        }
    };
    private final HalfSplitPane split = new HalfSplitPane(left, right);
    /** While a file with conflicts is shown: per conflict, the row of its buttons; else empty. */
    private List<Integer> conflictHeaders = List.of();
    private final List<ConflictChooser> choosers = new ArrayList<>();
    private ConflictChoiceListener conflictChoiceListener = (index, choice) -> { };

    /** What the buttons of a conflict do: resolve conflict number {@code index} with {@code choice}. */
    @FunctionalInterface
    interface ConflictChoiceListener {
        void choose(int index, ConflictText.Choice choice);
    }
    /** Rows of the shown diff, for the search. */
    private List<DiffRow> rows = List.of();
    private String query = "";
    private boolean matchCase;
    private List<DiffSearch.Match> matches = List.of();
    /** Match the user went to last (or the search jumped to), -1 for none. */
    private int currentMatch = -1;

    DiffView() {
        setLayout(cards);

        JPanel messagePanel = new JPanel(new GridBagLayout());
        message.setForeground(UIManager.getColor("Label.disabledForeground"));
        messagePanel.add(message);
        add(messagePanel, MESSAGE);

        layers.add(split, JLayeredPane.DEFAULT_LAYER);
        add(layers, DIFF);
        right.add(overview, BorderLayout.EAST); // beside the scroll pane, below the caption

        // aligned sides have the same number of lines, so they can share the vertical scroll model
        right.scrollPane().getVerticalScrollBar().setModel(left.scrollPane().getVerticalScrollBar().getModel());
        left.scrollPane().getVerticalScrollBar().getModel().addChangeListener(e -> {
            positionChoosers();
            fireNavigation();
        });
        left.pairWith(right);
        syncHorizontalScrolling(left.scrollPane().getHorizontalScrollBar(),
                right.scrollPane().getHorizontalScrollBar());
        showMessage("");
    }

    /**
     * Scrolling one side sideways scrolls the other by the same amount. The sides can be of different
     * widths, so they keep their own models and copy the position; the narrower side stops at its end.
     */
    static void syncHorizontalScrolling(JScrollBar first, JScrollBar second) {
        boolean[] syncing = { false };
        follow(first, second, syncing);
        follow(second, first, syncing);
    }

    private static void follow(JScrollBar source, JScrollBar target, boolean[] syncing) {
        source.getModel().addChangeListener(e -> {
            if (syncing[0]) {
                return; // the change copied from the other side
            }
            syncing[0] = true;
            try {
                target.setValue(source.getValue());
            } finally {
                syncing[0] = false;
            }
        });
    }

    void showMessage(String text) {
        clearChoosers();
        shownPath = null;
        changes = List.of();
        current = -1;
        rows = List.of();
        matches = List.of();
        currentMatch = -1;
        overview.setFragments(List.of(), 0);
        message.setText(text);
        cards.show(this, MESSAGE);
        fireNavigation();
    }

    void showDiff(FileDiff diff) {
        clearChoosers();
        display(diff, caption(diff.left()), caption(diff.right()));
    }

    /** Called with the conflict and the side chosen by its buttons ({@link #showConflict}). */
    void setConflictChoiceListener(ConflictChoiceListener listener) {
        conflictChoiceListener = listener;
    }

    /**
     * Shows a file with conflicts: {@code target} lines on the left, {@code source} lines on the right, and
     * above each conflict buttons to keep one side or both. "Next/previous change" go from conflict to conflict.
     */
    void showConflict(String path, List<ConflictText.Segment> segments, String target, String source) {
        ConflictRows.Built built = ConflictRows.build(segments);
        FileVersion version = new FileVersion(FileVersion.Source.WORKING_TREE, true, "", false, false);
        boolean sameFile = path.equals(shownPath) && !conflictHeaders.isEmpty();
        clearChoosers();
        conflictHeaders = built.headers();
        for (int i = 0; i < built.headers().size(); i++) {
            ConflictChooser chooser = new ConflictChooser(i, target, source,
                    (index, choice) -> conflictChoiceListener.choose(index, choice));
            choosers.add(chooser);
            layers.add(chooser, JLayeredPane.PALETTE_LAYER);
        }
        if (!sameFile) {
            shownPath = null; // opens at the first conflict
        }
        display(new FileDiff(path, version, version, built.rows()),
                Messages.format("diff.conflict.side", target), Messages.format("diff.conflict.side", source));
        layers.revalidate();
        SwingUtilities.invokeLater(this::positionChoosers); // once the new text is laid out
    }

    /** {@code true} while a file with conflicts is shown. */
    boolean showsConflict() {
        return !conflictHeaders.isEmpty();
    }

    private void clearChoosers() {
        for (ConflictChooser chooser : choosers) {
            layers.remove(chooser);
        }
        choosers.clear();
        conflictHeaders = List.of();
        layers.repaint();
    }

    /** Puts the buttons of each conflict on its empty row, in the middle; hides those scrolled out of view. */
    private void positionChoosers() {
        if (choosers.isEmpty()) {
            return;
        }
        Rectangle view = SwingUtilities.convertRectangle(left.scrollPane().getViewport(),
                left.scrollPane().getViewport().getBounds(), layers);
        view.x = 0;
        view.y = SwingUtilities.convertPoint(left.scrollPane().getViewport(), 0, 0, layers).y;
        int lineHeight = Math.max(1, left.textArea().getLineHeight());
        for (int i = 0; i < choosers.size(); i++) {
            ConflictChooser chooser = choosers.get(i);
            Dimension size = chooser.getPreferredSize();
            int lineY;
            try {
                lineY = left.textArea().yForLine(conflictHeaders.get(i));
            } catch (BadLocationException e) {
                lineY = -1;
            }
            if (lineY < 0) {
                chooser.setVisible(false);
                continue;
            }
            int y = SwingUtilities.convertPoint(left.textArea(), 0, lineY, layers).y + (lineHeight - size.height) / 2;
            int x = (layers.getWidth() - size.width) / 2;
            chooser.setBounds(x, y, size.width, size.height);
            chooser.setVisible(y >= view.y && y + size.height <= view.y + view.height);
        }
    }

    /** The buttons of conflict number {@code index} (tests). */
    ConflictChooser chooser(int index) {
        return choosers.get(index);
    }

    private void display(FileDiff diff, String leftCaption, String rightCaption) {
        if (diff.isBinary()) {
            showMessage(Messages.get("diff.placeholder.binary"));
            return;
        }
        if (diff.isTooLarge()) {
            showMessage(Messages.format("diff.placeholder.tooLarge",
                    String.valueOf(DiffReader.MAX_BYTES / (1024 * 1024))));
            return;
        }
        boolean sameFile = diff.path().equals(shownPath);
        int scrollValue = left.scrollPane().getVerticalScrollBar().getValue();

        String style = syntaxStyle(diff.path());
        left.setCaption(leftCaption);
        right.setCaption(rightCaption);
        List<InlineDiff.Result> changedWords = changedWords(diff.rows());
        left.setRows(diff.rows(), changedWords, style);
        right.setRows(diff.rows(), changedWords, style);
        overview.setFragments(DiffChanges.fragments(diff.rows()), diff.rows().size());
        shownPath = diff.path();
        changes = DiffChanges.starts(diff.rows());
        if (!sameFile || current >= changes.size()) {
            current = -1;
        }
        rows = diff.rows();
        matches = DiffSearch.find(rows, query, matchCase);
        if (!sameFile || currentMatch >= matches.size()) {
            currentMatch = -1;
        }
        showMatches();
        cards.show(this, DIFF);
        if (sameFile) {
            SwingUtilities.invokeLater(() -> left.scrollPane().getVerticalScrollBar().setValue(scrollValue));
        } else if (!changes.isEmpty()) {
            // a newly selected file opens at its first change; scroll again once the new text is laid out
            goTo(0);
            String path = shownPath;
            SwingUtilities.invokeLater(() -> {
                if (path.equals(shownPath) && current == 0) {
                    goTo(0);
                }
            });
        }
        fireNavigation();
    }

    /** Called when the shown diff, the scroll position or the navigated fragment changes. */
    void addNavigationListener(Runnable listener) {
        navigationListeners.add(listener);
    }

    boolean hasNextChange() {
        return DiffChanges.next(changes, reference(true)) >= 0;
    }

    boolean hasPreviousChange() {
        return DiffChanges.previous(changes, reference(false)) >= 0;
    }

    void nextChange() {
        goTo(DiffChanges.next(changes, reference(true)));
    }

    void previousChange() {
        goTo(DiffChanges.previous(changes, reference(false)));
    }

    /**
     * Searches both sides for {@code text} (plain text), highlights the matches and scrolls to the first one
     * at or below the top of the view; an empty text ends the search.
     */
    /** What Find in the context menu of both sides does; {@code null} hides it. */
    void setFindAction(Runnable action) {
        left.setFindAction(action);
        right.setFindAction(action);
    }

    void search(String text, boolean caseSensitive) {
        query = text == null ? "" : text;
        matchCase = caseSensitive;
        matches = DiffSearch.find(rows, query, matchCase);
        currentMatch = DiffSearch.firstFrom(matches, topLine());
        showMatches();
        scrollToMatch();
        fireNavigation();
    }

    /** Goes to the next match, after the last one back to the first. */
    void nextMatch() {
        if (matches.isEmpty()) {
            return;
        }
        currentMatch = currentMatch < 0 ? DiffSearch.firstFrom(matches, topLine())
                : (currentMatch + 1) % matches.size();
        showMatches();
        scrollToMatch();
        fireNavigation();
    }

    /** Goes to the previous match, before the first one to the last. */
    void previousMatch() {
        if (matches.isEmpty()) {
            return;
        }
        int from = currentMatch < 0 ? DiffSearch.firstFrom(matches, topLine()) : currentMatch;
        currentMatch = (from - 1 + matches.size()) % matches.size();
        showMatches();
        scrollToMatch();
        fireNavigation();
    }

    /** "2 of 5" at a match, "5 match(es)", "No matches"; empty without a search. */
    String matchesText() {
        if (query.isEmpty()) {
            return "";
        }
        if (matches.isEmpty()) {
            return Messages.get("diff.search.none");
        }
        String total = String.valueOf(matches.size());
        return currentMatch < 0 ? Messages.format("diff.search.count", total)
                : Messages.format("diff.changes.position", String.valueOf(currentMatch + 1), total);
    }

    /** The match gone to last, or null (tests). */
    DiffSearch.Match currentMatch() {
        return currentMatch < 0 ? null : matches.get(currentMatch);
    }

    private void showMatches() {
        DiffSearch.Match match = currentMatch();
        left.showMatches(matches, match);
        right.showMatches(matches, match);
    }

    private void scrollToMatch() {
        DiffSearch.Match match = currentMatch();
        if (match != null) {
            (match.left() ? left : right).scrollToMatch(match, CONTEXT_LINES);
        }
    }

    /** "3 of 7" after navigating, "7 change(s)" otherwise; empty without a diff or changes. */
    String changesText() {
        if (changes.isEmpty()) {
            return "";
        }
        String total = String.valueOf(changes.size());
        return navigated() ? Messages.format("diff.changes.position", String.valueOf(current + 1), total)
                : Messages.format(showsConflict() ? "diff.conflicts" : "diff.changes", total);
    }

    /** First row of the fragment navigated to last, -1 for none (tests). */
    int currentChangeRow() {
        return current < 0 ? -1 : changes.get(current);
    }

    private boolean navigated() {
        return current >= 0 && topLine() == navigatedTop;
    }

    /**
     * Row that "next/previous" counts from: the fragment navigated to last, or, after the user scrolled,
     * the rows at the top of the view.
     */
    private int reference(boolean forNext) {
        if (navigated()) {
            return changes.get(current);
        }
        int top = topLine();
        if (top == 0) {
            return forNext ? -1 : 0;
        }
        return forNext ? top + CONTEXT_LINES - 1 : top + CONTEXT_LINES;
    }

    private void goTo(int index) {
        if (index < 0) {
            return;
        }
        current = index;
        JScrollBar bar = left.scrollPane().getVerticalScrollBar();
        int lineHeight = Math.max(1, left.textArea().getLineHeight());
        bar.setValue(Math.max(0, changes.get(index) - CONTEXT_LINES) * lineHeight);
        navigatedTop = topLine();
        fireNavigation();
    }

    private int topLine() {
        int lineHeight = Math.max(1, left.textArea().getLineHeight());
        return left.scrollPane().getVerticalScrollBar().getValue() / lineHeight;
    }

    private void fireNavigation() {
        for (Runnable listener : navigationListeners) {
            listener.run();
        }
    }

    /** Per row, the changed words of a changed row, null for other rows. */
    static List<InlineDiff.Result> changedWords(List<DiffRow> rows) {
        List<InlineDiff.Result> words = new ArrayList<>(rows.size());
        for (DiffRow row : rows) {
            words.add(row.type() == DiffRow.Type.CHANGED ? InlineDiff.compute(row.leftText(), row.rightText()) : null);
        }
        return words;
    }

    /** Scrolls so that {@code row} is near the top, below a few lines of context (overview clicks). */
    void scrollToRow(int row) {
        JScrollBar bar = left.scrollPane().getVerticalScrollBar();
        int lineHeight = Math.max(1, left.textArea().getLineHeight());
        bar.setValue(Math.max(0, row - CONTEXT_LINES) * lineHeight);
    }

    DiffOverview overview() {
        return overview;
    }

    /** Path of the file currently displayed, or null when a message is shown. */
    String shownPath() {
        return shownPath;
    }

    DiffSide left() {
        return left;
    }

    DiffSide right() {
        return right;
    }

    static String caption(FileVersion version) {
        String source;
        switch (version.source()) {
            case HEAD:
                source = Messages.get("diff.source.head");
                break;
            case INDEX:
                source = Messages.get("diff.source.index");
                break;
            case COMMIT:
                source = Messages.format("diff.source.commit", shortId(version.revision()));
                break;
            case PARENT:
                source = version.revision() == null ? Messages.get("diff.source.noParent")
                        : Messages.format("diff.source.parent", shortId(version.revision()));
                break;
            case WORKING_TREE:
            default:
                source = Messages.get("diff.source.workingTree");
                break;
        }
        return version.exists() ? source : Messages.format("diff.source.missing", source);
    }

    private static String shortId(String id) {
        return id == null ? "" : id.substring(0, Math.min(7, id.length()));
    }

    /** Syntax highlighting by file name (extension); plain text if unknown. */
    static String syntaxStyle(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        String style = FileTypeUtil.get().guessContentType(new File(name), true);
        return style != null ? style : SyntaxConstants.SYNTAX_STYLE_NONE;
    }
}
