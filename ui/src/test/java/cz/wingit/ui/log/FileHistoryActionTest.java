package cz.wingit.ui.log;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import cz.wingit.core.status.ChangeType;
import cz.wingit.core.status.FileChange;

class FileHistoryActionTest {

    @Test
    void theHistoryIsLookedForUnderTheNameTheLastCommitHas() {
        assertThat(FileHistoryAction.historyPath(new FileChange("a.txt", null, ChangeType.MODIFIED)))
                .isEqualTo("a.txt");
        assertThat(FileHistoryAction.historyPath(new FileChange("a.txt", ChangeType.DELETED, null)))
                .isEqualTo("a.txt");
        assertThat(FileHistoryAction.historyPath(FileChange.renamed("old.txt", "new.txt", null)))
                .isEqualTo("old.txt");
        assertThat(FileHistoryAction.historyPath(FileChange.renamedInWorkingTree("old.txt", "new.txt")))
                .isEqualTo("old.txt");
        // a new file has no history yet
        assertThat(FileHistoryAction.historyPath(new FileChange("n.txt", null, ChangeType.UNTRACKED))).isNull();
        assertThat(FileHistoryAction.historyPath(new FileChange("n.txt", ChangeType.ADDED, null))).isNull();
    }
}
