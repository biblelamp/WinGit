package cz.wingit.ui.lostwork;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import cz.wingit.core.reflog.BranchMove;
import cz.wingit.core.reflog.LostWorkEvent;
import cz.wingit.core.reflog.LostWorkEvent.Kind;
import cz.wingit.ui.Messages;

class LostWorkTextTest {

    private static final String ID = "0123456789abcdef0123456789abcdef01234567";

    @Test
    void everyKindHasItsOwnText() {
        for (Kind kind : Kind.values()) {
            String text = LostWorkText.event(event(kind, "main", 0));
            assertThat(text).as(kind.name()).isNotBlank().doesNotStartWith("!").doesNotContain("{");
        }
    }

    @Test
    void textsNameTheBranchAndShortenCommitIds() {
        LostWorkEvent reset = new LostWorkEvent(Instant.EPOCH, Kind.RESET, "main", null, ID, "", ID, "work", 2, true);

        assertThat(LostWorkText.event(reset)).isEqualTo(Messages.format("lostWork.event.reset", "main", "0123456"));
        assertThat(LostWorkText.eventWithLost(reset))
                .isEqualTo(Messages.format("lostWork.lost", LostWorkText.event(reset), "2"));
        assertThat(LostWorkText.before(reset)).isEqualTo("0123456  work");
        assertThat(LostWorkText.shortTarget("HEAD~2")).isEqualTo("HEAD~2");

        LostWorkEvent detached = event(Kind.COMMIT, null, 0);
        assertThat(LostWorkText.event(detached)).contains(Messages.get("lostWork.detached"));
        assertThat(LostWorkText.eventWithLost(detached)).isEqualTo(LostWorkText.event(detached));
    }

    @Test
    void manyLostCommitsAreShownAsAtLeast() {
        assertThat(LostWorkText.count(3)).isEqualTo("3");
        assertThat(LostWorkText.count(100)).isEqualTo("100+");
    }

    @Test
    void todayAndYesterdayAreNamed() {
        ZoneId zone = ZoneOffset.UTC;
        Instant now = Instant.parse("2026-12-04T15:00:00Z");

        assertThat(LostWorkText.when(Instant.parse("2026-12-04T09:30:00Z"), zone, now))
                .startsWith(Messages.format("lostWork.today", "").strip());
        assertThat(LostWorkText.when(Instant.parse("2026-12-03T23:59:00Z"), zone, now))
                .startsWith(Messages.format("lostWork.yesterday", "").strip());
        assertThat(LostWorkText.when(Instant.parse("2026-11-20T10:00:00Z"), zone, now))
                .doesNotStartWith(Messages.format("lostWork.yesterday", "").strip());
    }

    @Test
    void confirmationWarnsAboutCommitsLeavingAPushedBranch() {
        LostWorkEvent event = event(Kind.RESET, "main", 2);

        String safe = MoveText.confirmation(new BranchMove("main", BranchMove.State.POSSIBLE, 0, 2, true), event);
        String risky = MoveText.confirmation(new BranchMove("main", BranchMove.State.POSSIBLE, 1, 2, true), event);

        assertThat(safe).contains(Messages.format("lostWork.move.coming", "2"))
                .doesNotContain(Messages.get("lostWork.move.pushed"))
                .endsWith(Messages.get("lostWork.move.keep"));
        assertThat(risky).contains(Messages.format("lostWork.move.leaving", "1"))
                .contains(Messages.get("lostWork.move.pushed"));
    }

    @Test
    void statusSaysWhetherCommitsAreLost() {
        assertThat(LostWorkWindow.statusText(event(Kind.AMEND, "main", 1)))
                .isEqualTo(Messages.format("lostWork.selected.lost", "0123456", "1"));
        assertThat(LostWorkWindow.statusText(event(Kind.COMMIT, "main", 0)))
                .isEqualTo(Messages.format("lostWork.selected.kept", "0123456"));
    }

    private static LostWorkEvent event(Kind kind, String branch, int lost) {
        return new LostWorkEvent(Instant.EPOCH, kind, branch, kind == Kind.SWITCH ? "main" : null,
                kind == Kind.SWITCH || kind == Kind.RESET || kind == Kind.MERGE ? "feature" : null,
                "message", ID, "subject", lost, true);
    }
}
