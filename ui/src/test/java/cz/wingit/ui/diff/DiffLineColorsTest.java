package cz.wingit.ui.diff;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DiffLineColorsTest {

    @Test
    void darkThemesGetStrongerHighlightsInTheSameHues() {
        DiffSide.LineColors light = DiffSide.LIGHT_COLORS;
        DiffSide.LineColors dark = DiffSide.DARK_COLORS;

        assertThat(dark.deleted.getAlpha()).isGreaterThan(light.deleted.getAlpha());
        assertThat(dark.added.getAlpha()).isGreaterThan(light.added.getAlpha());
        assertThat(dark.changedLeft.getAlpha()).isGreaterThan(light.changedLeft.getAlpha());
        assertThat(dark.changedRight.getAlpha()).isGreaterThan(light.changedRight.getAlpha());
        assertThat(dark.wordsLeft.getAlpha()).isGreaterThan(light.wordsLeft.getAlpha());
        assertThat(dark.wordsRight.getAlpha()).isGreaterThan(light.wordsRight.getAlpha());

        assertThat(dark.deleted.getRGB() & 0xFFFFFF).isEqualTo(light.deleted.getRGB() & 0xFFFFFF);
        assertThat(dark.added.getRGB() & 0xFFFFFF).isEqualTo(light.added.getRGB() & 0xFFFFFF);
    }

    @Test
    void lightColorsStayAsBefore() {
        assertThat(DiffSide.LIGHT_COLORS.deleted.getAlpha()).isEqualTo(90);
        assertThat(DiffSide.LIGHT_COLORS.changedLeft.getAlpha()).isEqualTo(36);
        assertThat(DiffSide.LIGHT_COLORS.wordsRight.getAlpha()).isEqualTo(85);
    }
}
