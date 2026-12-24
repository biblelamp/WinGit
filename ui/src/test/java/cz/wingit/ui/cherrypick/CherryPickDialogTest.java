package cz.wingit.ui.cherrypick;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import cz.wingit.core.log.CommitInfo;
import cz.wingit.core.merge.CherryPickCandidates;

class CherryPickDialogTest {

    private static CommitInfo commit(String id) {
        return new CommitInfo(id.repeat(40), List.of(), "message " + id, "Test", Instant.EPOCH, List.of(), false);
    }

    @Test
    void theNewestCommitNotCopiedYetIsChosenFirst() {
        CommitInfo a = commit("a");
        CommitInfo b = commit("b");
        assertThat(CherryPickDialog.firstCopyable(new CherryPickCandidates(List.of(a, b), Set.of(), false)))
                .isZero();
        assertThat(CherryPickDialog.firstCopyable(new CherryPickCandidates(List.of(a, b), Set.of(a.id()), false)))
                .isEqualTo(1);
        assertThat(CherryPickDialog.firstCopyable(
                new CherryPickCandidates(List.of(a, b), Set.of(a.id(), b.id()), false))).isEqualTo(-1);
        assertThat(CherryPickDialog.firstCopyable(new CherryPickCandidates(List.of(), Set.of(), false))).isEqualTo(-1);
    }

    @Test
    void captionCountsTheCommitsAndSaysWhenOnlyTheNewestAreListed() {
        CherryPickCandidates two = new CherryPickCandidates(List.of(commit("a"), commit("b")), Set.of(), false);
        CherryPickCandidates newest = new CherryPickCandidates(List.of(commit("a"), commit("b")), Set.of(), true);
        CherryPickCandidates none = new CherryPickCandidates(List.of(), Set.of(), false);

        assertThat(CherryPickDialog.captionText(two, "feature", "main"))
                .isEqualTo("Commits of \"feature\" that are not in \"main\" (2)");
        assertThat(CherryPickDialog.captionText(newest, "feature", "main")).endsWith("(the newest 2)");
        assertThat(CherryPickDialog.captionText(none, "feature", "main"))
                .isEqualTo("Commits of \"feature\" that are not in \"main\"");
    }
}
