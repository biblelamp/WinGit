package cz.wingit.ui.history;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import javax.swing.table.AbstractTableModel;

import cz.wingit.core.graph.GraphRow;
import cz.wingit.core.log.CommitInfo;
import cz.wingit.core.log.RefLabel;
import cz.wingit.ui.Messages;

/**
 * Rows of the History table: message (painted with graph and labels), author, date.
 * <p>
 * With a {@link #setFilter filter} or a {@link #setPathCommits path filter}, only the matching commits are
 * rows. They are no longer neighbours in the history, so their graph is just a node each, without lines.
 */
final class CommitTableModel extends AbstractTableModel {

    private static final long serialVersionUID = 1L;

    static final int MESSAGE = 0;
    static final int AUTHOR = 1;
    static final int DATE = 2;

    private static final String[] COLUMNS = {
            Messages.get("history.column.message"),
            Messages.get("history.column.author"),
            Messages.get("history.column.date"),
    };

    private final transient CommitDates dates;
    /** Shown commits and their graph rows (same order); appended to while a long history is read. */
    private transient List<CommitInfo> commits = new ArrayList<>();
    private transient List<GraphRow> graph = new ArrayList<>();
    private int maxLaneCount;
    /** Lower-case filter text; {@code null} = all commits are rows. */
    private String filter;
    /** Ids of the commits that changed the filtered path; {@code null} = no path filter. */
    private transient Set<String> pathCommits;
    /** With a filter: indexes into {@link #commits} of the rows, in order. */
    private final List<Integer> matches = new ArrayList<>();

    /** Graph of a row while filtering: the node only. */
    private static final GraphRow LONE_NODE = new GraphRow(0, List.of(), List.of(), 1);

    CommitTableModel(CommitDates dates) {
        this.dates = dates;
    }

    void setData(HistoryData newData) {
        commits = new ArrayList<>(newData.commits());
        graph = new ArrayList<>(newData.graph());
        maxLaneCount = newData.maxLaneCount();
        rebuildMatches();
        fireTableDataChanged();
    }

    /**
     * Shows only the commits whose message, author, branch or tag names contain {@code text}, or whose id
     * starts with it (case-insensitive); blank shows all. Returns whether the rows changed.
     */
    boolean setFilter(String text) {
        String normalized = text == null || text.isBlank() ? null : text.strip().toLowerCase(Locale.ROOT);
        if (Objects.equals(normalized, filter)) {
            return false;
        }
        filter = normalized;
        rebuildMatches();
        fireTableDataChanged();
        return true;
    }

    /**
     * Shows only the commits among {@code ids} (those that changed a path), together with the text filter;
     * {@code null} shows all again. Returns whether the rows changed.
     */
    boolean setPathCommits(Set<String> ids) {
        if (Objects.equals(ids, pathCommits)) {
            return false;
        }
        pathCommits = ids == null ? null : Set.copyOf(ids);
        rebuildMatches();
        fireTableDataChanged();
        return true;
    }

    boolean isFiltered() {
        return filter != null || pathCommits != null;
    }

    private boolean accepts(CommitInfo commit) {
        return (filter == null || matches(commit, filter))
                && (pathCommits == null || pathCommits.contains(commit.id()));
    }

    /** Number of all commits, also those the filter hides. */
    int totalCount() {
        return commits.size();
    }

    private void rebuildMatches() {
        matches.clear();
        if (isFiltered()) {
            for (int i = 0; i < commits.size(); i++) {
                if (accepts(commits.get(i))) {
                    matches.add(i);
                }
            }
        }
    }

    static boolean matches(CommitInfo commit, String lowerCaseText) {
        if (commit.id().startsWith(lowerCaseText)
                || commit.message().toLowerCase(Locale.ROOT).contains(lowerCaseText)
                || commit.author().toLowerCase(Locale.ROOT).contains(lowerCaseText)) {
            return true;
        }
        for (RefLabel ref : commit.refs()) {
            if (ref.name().toLowerCase(Locale.ROOT).contains(lowerCaseText)) {
                return true;
            }
        }
        return false;
    }

    /** Adds older commits below the shown ones; selection and scroll position stay. */
    void append(HistoryData older) {
        if (older.commits().isEmpty()) {
            return;
        }
        int first = commits.size();
        commits.addAll(older.commits());
        graph.addAll(older.graph());
        maxLaneCount = Math.max(maxLaneCount, older.maxLaneCount());
        if (!isFiltered()) {
            fireTableRowsInserted(first, commits.size() - 1);
            return;
        }
        int firstRow = matches.size();
        for (int i = first; i < commits.size(); i++) {
            if (accepts(commits.get(i))) {
                matches.add(i);
            }
        }
        if (matches.size() > firstRow) {
            fireTableRowsInserted(firstRow, matches.size() - 1);
        }
    }

    /** A copy of all commits (also those the filter hides). */
    HistoryData data() {
        return new HistoryData(commits, graph);
    }

    /** Whether all commits are exactly {@code other} (without copying them). */
    boolean shows(HistoryData other) {
        return commits.equals(other.commits()) && graph.equals(other.graph());
    }

    CommitInfo getCommit(int row) {
        return commits.get(index(row));
    }

    GraphRow getGraphRow(int row) {
        return isFiltered() ? LONE_NODE : graph.get(row);
    }

    /** Widest graph of all rows, so messages line up. */
    int maxLaneCount() {
        return isFiltered() ? 1 : maxLaneCount;
    }

    private int index(int row) {
        return isFiltered() ? matches.get(row) : row;
    }

    @Override
    public int getRowCount() {
        return isFiltered() ? matches.size() : commits.size();
    }

    @Override
    public int getColumnCount() {
        return COLUMNS.length;
    }

    @Override
    public String getColumnName(int column) {
        return COLUMNS[column];
    }

    @Override
    public Object getValueAt(int row, int column) {
        CommitInfo commit = getCommit(row);
        switch (column) {
            case MESSAGE:
                return commit.message();
            case AUTHOR:
                return commit.author();
            case DATE:
                return dates.format(commit.authorTime());
            default:
                throw new IllegalArgumentException("column " + column);
        }
    }
}
