package cz.wingit.core.merge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import cz.wingit.core.merge.ConflictText.Choice;
import cz.wingit.core.merge.ConflictText.Segment;

class ConflictTextTest {

    private static final String TEXT = "a\r\n"
            + "<<<<<<< HEAD\r\n"
            + "timeout = 30\r\n"
            + "=======\r\n"
            + "timeout = 60\r\n"
            + ">>>>>>> feature\r\n"
            + "b\r\n"
            + "<<<<<<< HEAD\r\n"
            + "name = app\r\n"
            + "||||||| base\r\n"
            + "name = old\r\n"
            + "=======\r\n"
            + "name = service\r\n"
            + "extra\r\n"
            + ">>>>>>> feature\r\n";

    @Test
    void splitsCommonPartsAndConflicts() {
        List<Segment> segments = ConflictText.parse(TEXT);

        assertThat(segments).extracting(Segment::conflict).containsExactly(false, true, false, true);
        assertThat(segments.get(1).ours()).containsExactly("timeout = 30\r\n");
        assertThat(segments.get(1).theirs()).containsExactly("timeout = 60\r\n");
        assertThat(segments.get(3).base()).containsExactly("name = old\r\n");
        assertThat(segments.get(3).theirs()).containsExactly("name = service\r\n", "extra\r\n");
        assertThat(ConflictText.conflictCount(segments)).isEqualTo(2);
    }

    @Test
    void resolvesOneConflictAndKeepsLineEndings() {
        String first = ConflictText.resolve(TEXT, 0, Choice.THEIRS);
        assertThat(first).startsWith("a\r\ntimeout = 60\r\nb\r\n<<<<<<< HEAD\r\n");
        assertThat(ConflictText.conflictCount(ConflictText.parse(first))).isEqualTo(1);

        String both = ConflictText.resolve(first, 0, Choice.BOTH);
        assertThat(both).isEqualTo("a\r\ntimeout = 60\r\nb\r\nname = app\r\nname = service\r\nextra\r\n");

        assertThat(ConflictText.resolve(TEXT, 1, Choice.OURS)).endsWith("b\r\nname = app\r\n");
        assertThatThrownBy(() -> ConflictText.resolve(TEXT, 2, Choice.OURS))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void unfinishedOrLookalikeMarkersAreText() {
        String text = "<<<<<<<< eight\n<<<<<<< HEAD\nonly start\n=======\nno end\n";
        List<Segment> segments = ConflictText.parse(text);
        assertThat(ConflictText.conflictCount(segments)).isZero();
        assertThat(String.join("", segments.get(0).raw())).isEqualTo(text);
    }

    @Test
    void keepsTheBytesOfAnyEncodingAndDecodesUtf8ForDisplay() {
        byte[] bytes = "<<<<<<< HEAD\nŽluťoučký\n=======\nkůň\n>>>>>>> x\n".getBytes(StandardCharsets.UTF_8);
        String text = ConflictText.fromBytes(bytes);

        assertThat(ConflictText.toBytes(ConflictText.resolve(text, 0, Choice.OURS)))
                .isEqualTo("Žluťoučký\n".getBytes(StandardCharsets.UTF_8));
        Segment shown = ConflictText.forDisplay(ConflictText.parse(text)).get(0);
        assertThat(shown.ours()).containsExactly("Žluťoučký");
        assertThat(shown.theirs()).containsExactly("kůň");
    }

    @Test
    void namesTheMergedBranchFromTheMessage() {
        assertThat(MergeState.sourceFromMessage("Merge branch 'feature' into main\n\n# Conflicts:"))
                .contains("feature");
        assertThat(MergeState.sourceFromMessage("Merge branch 'main' of github.com:a/b")).contains("main");
        assertThat(MergeState.sourceFromMessage("Merge remote-tracking branch 'origin/x'")).contains("origin/x");
        assertThat(MergeState.sourceFromMessage("Merge tag 'v1.0'")).contains("v1.0");
        assertThat(MergeState.sourceFromMessage("Merge commit '0123456789abcdef'")).contains("0123456");
        assertThat(MergeState.sourceFromMessage("Something else")).isEmpty();
        assertThat(MergeState.sourceFromMessage(null)).isEmpty();
    }
}
