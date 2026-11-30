package cz.wingit.ui.history;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import cz.wingit.core.log.CommitInfo;
import cz.wingit.ui.Messages;

class CopyCommitActionTest {

    private final CommitInfo commit = new CommitInfo("0123456789abcdef0123456789abcdef01234567", List.of(),
            "Fix login page", "Jan", Instant.EPOCH, List.of(), false);

    @Test
    void copiesIdShortIdOrFirstLine() {
        assertThat(CopyCommitAction.text(CopyCommitAction.What.ID, commit))
                .isEqualTo("0123456789abcdef0123456789abcdef01234567");
        assertThat(CopyCommitAction.text(CopyCommitAction.What.SHORT_ID, commit)).isEqualTo("0123456");
        assertThat(CopyCommitAction.text(CopyCommitAction.What.MESSAGE, commit)).isEqualTo("Fix login page");
    }

    @Test
    void labelsAreTranslated() {
        assertThat(CopyCommitAction.id(Optional::empty).getValue(javax.swing.Action.NAME))
                .isEqualTo(Messages.get("history.menu.copyId"));
        assertThat(CopyCommitAction.shortId(Optional::empty).getValue(javax.swing.Action.NAME))
                .isEqualTo(Messages.get("history.menu.copyShortId"));
    }
}
