package cz.wingit.ui.revert;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import cz.wingit.core.log.CommitInfo;
import cz.wingit.ui.Messages;

class RevertActionTest {

    private static final CommitInfo COMMIT = new CommitInfo("51c63d751c63d751c63d751c63d751c63d751c6",
            List.of(), "update #2\n\nbody", "Test", Instant.EPOCH, List.of(), false);

    @Test
    void questionNamesTheCommitAndExplainsAMerge() {
        String plain = RevertAction.question(COMMIT, false);
        String merge = RevertAction.question(COMMIT, true);

        assertThat(plain).startsWith(Messages.format("revert.question", "51c63d7", "update #2"))
                .endsWith(Messages.get("revert.safe"))
                .doesNotContain(Messages.get("revert.merge"));
        assertThat(merge).contains(Messages.get("revert.merge"));
    }
}
