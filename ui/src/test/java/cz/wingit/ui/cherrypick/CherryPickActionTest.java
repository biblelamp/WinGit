package cz.wingit.ui.cherrypick;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import cz.wingit.core.log.CommitInfo;
import cz.wingit.core.merge.CherryPickCheck;
import cz.wingit.core.merge.CherryPickCheck.State;

class CherryPickActionTest {

    private static final CommitInfo COMMIT = new CommitInfo("51c63d751c63d751c63d751c63d751c63d751c6",
            List.of(), "update #2\n\nbody", "Test", Instant.EPOCH, List.of(), false);

    @Test
    void questionNamesTheCommitAndTheBranch() {
        assertThat(CherryPickAction.question(COMMIT, "release"))
                .startsWith("Copy commit 51c63d7 \"update #2\" to the current branch \"release\"?");
        assertThat(CherryPickAction.question(COMMIT, null)).contains("51c63d7").doesNotContain("null");
    }

    @Test
    void everyObstacleIsExplained() {
        for (State state : State.values()) {
            String obstacle = CherryPickAction.obstacle(new CherryPickCheck(state, "main"), COMMIT);
            if (state == State.POSSIBLE) {
                assertThat(obstacle).isNull();
            } else {
                assertThat(obstacle).as(state.name()).isNotBlank();
            }
        }
    }
}
