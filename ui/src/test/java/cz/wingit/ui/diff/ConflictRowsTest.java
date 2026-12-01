package cz.wingit.ui.diff;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import cz.wingit.core.diff.DiffRow;
import cz.wingit.core.diff.DiffRow.Type;
import cz.wingit.core.merge.ConflictFile;
import cz.wingit.core.merge.ConflictText;
import cz.wingit.ui.Messages;

class ConflictRowsTest {

    private static List<ConflictText.Segment> segments() {
        return ConflictText.forDisplay(ConflictText.parse("a\n<<<<<<< HEAD\nmine\n=======\ntheirs\nmore\n>>>>>>> x\nb\n"));
    }

    @Test
    void conflictsGetAButtonRowAndAlignedSides() {
        ConflictRows.Built built = ConflictRows.build(segments());

        assertThat(built.headers()).containsExactly(1);
        assertThat(built.rows()).containsExactly(
                new DiffRow(Type.SAME, 1, "a", 1, "a"),
                new DiffRow(Type.SAME, 0, null, 0, null),
                new DiffRow(Type.CHANGED, 2, "mine", 2, "theirs"),
                new DiffRow(Type.ADDED, 0, null, 3, "more"),
                new DiffRow(Type.SAME, 3, "b", 4, "b"));
    }

    @Test
    void barExplainsEachKindOfConflict() {
        ConflictFile both = new ConflictFile("a.txt", true, true, true, false, false, segments());
        assertThat(ConflictBar.explanation(both, "main", "feature"))
                .isEqualTo(Messages.format("diff.conflict.places", 1, "main", "feature"));
        ConflictFile deleted = new ConflictFile("a.txt", false, true, true, false, false, List.of());
        assertThat(ConflictBar.explanation(deleted, "main", "feature")).contains("\"main\"").contains("\"feature\"");
        ConflictFile clean = new ConflictFile("a.txt", true, true, true, false, false, List.of());
        assertThat(ConflictBar.explanation(clean, "main", "feature")).isEqualTo(Messages.get("diff.conflict.noMarkers"));
    }
}
