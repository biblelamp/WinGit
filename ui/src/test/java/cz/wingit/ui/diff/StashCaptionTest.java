package cz.wingit.ui.diff;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import cz.wingit.core.diff.FileVersion;
import cz.wingit.core.diff.FileVersion.Source;

class StashCaptionTest {

    @Test
    void stashSidesSayBeforeAndStashed() {
        String before = DiffView.caption(new FileVersion(Source.STASH_BASE, true, "", false, false,
                "abcdef0123456789abcdef0123456789abcdef01"));
        String stashed = DiffView.caption(new FileVersion(Source.STASH, true, "", false, false, null));
        String deleted = DiffView.caption(new FileVersion(Source.STASH, false, null, false, false, null));

        assertThat(before).contains("abcdef0").doesNotContain("abcdef01");
        assertThat(stashed).isNotBlank().isNotEqualTo(before);
        assertThat(deleted).contains(stashed).isNotEqualTo(stashed); // "(no file)"
    }
}
