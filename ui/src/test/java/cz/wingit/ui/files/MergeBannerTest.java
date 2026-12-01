package cz.wingit.ui.files;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import cz.wingit.core.DefaultGitService;
import cz.wingit.core.GitService;
import cz.wingit.core.cli.GitCli;
import cz.wingit.core.merge.MergeState;

class MergeBannerTest {

    private final GitService git = new DefaultGitService(new GitCli());
    private final MergeBanner banner = new MergeBanner(git, new FilesPane(git), () -> { }, () -> { });

    @Test
    void mergeWithConflictsCannotBeFinishedYet() {
        banner.show(Optional.of(new MergeState(MergeState.Kind.MERGE, "main", "feature")), 2);

        assertThat(banner.isVisible()).isTrue();
        assertThat(banner.titleLabel().getText()).isEqualTo("Merging \"feature\" into \"main\"");
        assertThat(banner.hintLabel().getText()).contains("2");
        assertThat(banner.finishButton().isEnabled()).isFalse();
        assertThat(banner.abortButton().getText()).isEqualTo("Abort Merge");
    }

    @Test
    void resolvedRebaseCanContinueAndNothingInProgressHides() {
        banner.show(Optional.of(new MergeState(MergeState.Kind.REBASE, "origin/main", "feature")), 0);

        assertThat(banner.titleLabel().getText()).isEqualTo("Rebasing \"feature\" onto \"origin/main\"");
        assertThat(banner.finishButton().getText()).isEqualTo("Continue");
        assertThat(banner.finishButton().isEnabled()).isTrue();

        for (MergeState.Kind kind : MergeState.Kind.values()) {
            banner.show(Optional.of(new MergeState(kind, "main", "abc1234")), 1);
            assertThat(banner.titleLabel().getText()).doesNotContain("banner.").doesNotContain("{");
            assertThat(banner.abortButton().getText()).doesNotContain("banner.");
        }

        banner.show(Optional.empty(), 0);
        assertThat(banner.isVisible()).isFalse();
    }
}
