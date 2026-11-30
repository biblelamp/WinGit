package cz.wingit.ui.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import cz.wingit.core.GitMergeConflictException;
import cz.wingit.core.GitRemoteSetupException;
import cz.wingit.core.GitRemoteSetupException.Problem;

class RemoteSetupTextTest {

    @Test
    void everySetupProblemIsExplainedWithoutMissingTexts() {
        for (Problem problem : Problem.values()) {
            String text = Dialogs.describe(new GitRemoteSetupException(problem, "feature", "origin", "English"));
            assertThat(text).isNotEqualTo("English").doesNotContain("remote.setup.").doesNotContain("{0}");
        }
    }

    @Test
    void namesTheBranchThatHasNoUpstream() {
        assertThat(Dialogs.describe(new GitRemoteSetupException(Problem.NO_UPSTREAM, "feature", null, "x")))
                .contains("\"feature\"");
    }

    @Test
    void pullConflictsListTheirFiles() {
        String text = Dialogs.describe(new GitMergeConflictException(List.of("a.txt", "b/c.txt"), false, null));
        assertThat(text).contains("2 file(s)").contains("a.txt").doesNotContain("{1}");
    }
}
