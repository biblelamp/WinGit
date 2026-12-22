package cz.wingit.ui.stash;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import cz.wingit.core.status.ChangeType;
import cz.wingit.core.status.FileChange;

class StashSelectedActionTest {

    private static final FileChange EDITED = new FileChange("edited.txt", null, ChangeType.MODIFIED);
    private static final FileChange STAGED = new FileChange("staged.txt", ChangeType.MODIFIED, null);
    private static final FileChange NEW = new FileChange("new.txt", null, ChangeType.UNTRACKED);

    @Test
    void isOffWithoutFilesAndForConflicts() {
        FileChange conflict = new FileChange("c.txt", null, ChangeType.CONFLICTED);

        assertThat(StashSelectedAction.canStash(List.of())).isFalse();
        assertThat(StashSelectedAction.canStash(List.of(EDITED, NEW))).isTrue();
        assertThat(StashSelectedAction.canStash(List.of(EDITED, conflict))).isFalse();
    }

    @Test
    void otherStagedFilesAreNamedInsteadOfStashedAlong() {
        List<FileChange> all = List.of(EDITED, STAGED, NEW);

        assertThat(StashSelectedAction.problem(all, List.of(EDITED, NEW))).hasValueSatisfying(
                text -> assertThat(text).contains("staged.txt").doesNotContain("edited.txt"));
        assertThat(StashSelectedAction.problem(all, List.of(EDITED, STAGED))).isEmpty(); // selected with it
        assertThat(StashSelectedAction.problem(List.of(EDITED, NEW), List.of(EDITED))).isEmpty();
    }

    @Test
    void renameByLetterCaseOnlyIsRefused() {
        FileChange caseOnly = FileChange.renamed("notes.txt", "Notes.txt", null);
        FileChange renamed = FileChange.renamed("a.txt", "b.txt", null);

        assertThat(StashSelectedAction.problem(List.of(caseOnly), List.of(caseOnly))).hasValueSatisfying(
                text -> assertThat(text).contains("Notes.txt"));
        assertThat(StashSelectedAction.problem(List.of(renamed), List.of(renamed))).isEmpty();
    }

    @Test
    void theStateNowCountsNotTheOneInTheList() {
        FileChange stagedMeanwhile = new FileChange("edited.txt", ChangeType.MODIFIED, null);
        List<FileChange> all = List.of(stagedMeanwhile, NEW);

        assertThat(StashSelectedAction.current(all, List.of(EDITED))).containsExactly(stagedMeanwhile);
        assertThat(StashSelectedAction.problem(List.of(), List.of())).isPresent(); // changed back meanwhile
    }
}
