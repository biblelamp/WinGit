package cz.wingit.ui.lostwork;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import cz.wingit.core.reflog.LostWorkEvent;
import cz.wingit.core.reflog.LostWorkEvent.Kind;

class EventsPaneTest {

    private static final String A = "a".repeat(40);
    private static final String B = "b".repeat(40);
    private static final String C = "c".repeat(40);

    @Test
    void onlyLostShowsTheEventsThatLostCommitsEachCommitOnce() throws Exception {
        LostWorkEvent reset = event(3, Kind.RESET, A, 2, true);
        LostWorkEvent commitBeforeReset = event(2, Kind.COMMIT, B, 1, false);
        LostWorkEvent newestSwitch = event(1, Kind.SWITCH, C, 1, true);
        LostWorkEvent olderSwitch = event(0, Kind.SWITCH, C, 1, true);
        List<LostWorkEvent> all = List.of(reset, commitBeforeReset, newestSwitch, olderSwitch);

        SwingUtilities.invokeAndWait(() -> {
            EventsPane pane = new EventsPane();
            pane.showEvents(all);

            assertThat(pane.shown()).containsExactly(reset, newestSwitch);
            assertThat(pane.selected()).contains(reset);

            pane.onlyLostBox().doClick();
            assertThat(pane.shown()).containsExactlyElementsOf(all);

            pane.filterField().setText("aaaaaaa");
            assertThat(pane.shown()).containsExactly(reset);
        });
    }

    private static LostWorkEvent event(int second, Kind kind, String before, int lost, boolean dropped) {
        return new LostWorkEvent(Instant.ofEpochSecond(1_000 - second), kind, kind == Kind.SWITCH ? null : "main",
                kind == Kind.SWITCH ? "spike" : null, kind == Kind.SWITCH ? "main" : null, "message", before,
                "subject", lost, dropped);
    }
}
