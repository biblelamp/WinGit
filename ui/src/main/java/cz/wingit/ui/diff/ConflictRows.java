package cz.wingit.ui.diff;

import java.util.ArrayList;
import java.util.List;

import cz.wingit.core.diff.DiffRow;
import cz.wingit.core.merge.ConflictText;

/**
 * Side-by-side rows of a file with conflicts: the target version on the left, the source version on the right.
 * Common parts are the same on both sides; each conflict starts with an empty row (where its buttons go)
 * followed by the lines of each side, aligned.
 */
final class ConflictRows {

    /**
     * @param rows    the rows to show
     * @param headers per conflict (in file order), the row of its buttons
     */
    record Built(List<DiffRow> rows, List<Integer> headers) {
    }

    private ConflictRows() {
    }

    /** @param segments display segments ({@link ConflictText#forDisplay}) */
    static Built build(List<ConflictText.Segment> segments) {
        List<DiffRow> rows = new ArrayList<>();
        List<Integer> headers = new ArrayList<>();
        int left = 0;
        int right = 0;
        for (ConflictText.Segment segment : segments) {
            if (!segment.conflict()) {
                for (String line : segment.ours()) {
                    rows.add(new DiffRow(DiffRow.Type.SAME, ++left, line, ++right, line));
                }
                continue;
            }
            headers.add(rows.size());
            rows.add(new DiffRow(DiffRow.Type.SAME, 0, null, 0, null));
            List<String> ours = segment.ours();
            List<String> theirs = segment.theirs();
            for (int i = 0; i < Math.max(ours.size(), theirs.size()); i++) {
                String o = i < ours.size() ? ours.get(i) : null;
                String t = i < theirs.size() ? theirs.get(i) : null;
                DiffRow.Type type = o != null && t != null ? DiffRow.Type.CHANGED
                        : o != null ? DiffRow.Type.DELETED : DiffRow.Type.ADDED;
                rows.add(new DiffRow(type, o != null ? ++left : 0, o, t != null ? ++right : 0, t));
            }
        }
        return new Built(rows, headers);
    }
}
