package cz.wingit.ui.reset;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.GraphicsEnvironment;
import java.time.Instant;
import java.util.List;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import cz.wingit.core.log.CommitInfo;
import cz.wingit.core.reflog.BranchMove;
import cz.wingit.core.reflog.ResetMode;
import cz.wingit.ui.Messages;

class ResetDialogTest {

    private static final CommitInfo TARGET = new CommitInfo("b2dd0d8b2dd0d8b2dd0d8b2dd0d8b2dd0d8b2dd",
            List.of(), "update 1\n\nbody", "Test", Instant.EPOCH, List.of(), false);

    @Test
    void summarySaysWhereTheBranchGoesAndWarnsAboutThePushedBranch() {
        String pushed = ResetDialog.summary(new BranchMove("master", BranchMove.State.POSSIBLE, 2, 0, true), TARGET);
        String local = ResetDialog.summary(new BranchMove("master", BranchMove.State.POSSIBLE, 1, 0, false), TARGET);
        String same = ResetDialog.summary(new BranchMove("master", BranchMove.State.ALREADY_THERE, 0, 0, true),
                TARGET);

        assertThat(pushed).startsWith(Messages.format("reset.summary", "master", "b2dd0d8", "update 1"))
                .contains(Messages.format("reset.leaving", "2"))
                .endsWith(Messages.get("reset.pushed"));
        assertThat(local).doesNotContain(Messages.get("reset.pushed"));
        assertThat(same).isEqualTo(Messages.format("reset.summary.same", "master", "b2dd0d8", "update 1"));
    }

    @Test
    void hardNeedsTheConfirmationOnlyWhenEditsWouldBeLost() throws Exception {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
        BranchMove move = new BranchMove("master", BranchMove.State.POSSIBLE, 1, 0, false);
        SwingUtilities.invokeAndWait(() -> {
            ResetDialog withEdits = new ResetDialog(null, move, TARGET, List.of("file1.txt"));
            assertThat(withEdits.mode()).isEqualTo(ResetMode.MIXED);
            assertThat(withEdits.willRunCommand()).isEqualTo("git reset --mixed " + TARGET.shortId());
            assertThat(withEdits.resetButton().isEnabled()).isTrue();
            withEdits.hardButton().doClick();
            assertThat(withEdits.willRunCommand()).isEqualTo("git reset --hard " + TARGET.shortId());
            assertThat(withEdits.resetButton().isEnabled()).isFalse();
            withEdits.understoodBox().doClick();
            assertThat(withEdits.resetButton().isEnabled()).isTrue();
            assertThat(withEdits.mode()).isEqualTo(ResetMode.HARD);
            withEdits.dispose();

            ResetDialog clean = new ResetDialog(null, move, TARGET, List.of());
            clean.hardButton().doClick();
            assertThat(clean.resetButton().isEnabled()).isTrue();
            clean.dispose();
        });
    }
}
