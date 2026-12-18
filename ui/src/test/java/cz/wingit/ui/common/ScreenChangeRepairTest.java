package cz.wingit.ui.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Rectangle;
import java.awt.geom.AffineTransform;

import org.junit.jupiter.api.Test;

import cz.wingit.ui.common.ScreenChangeRepair.ScreenState;

class ScreenChangeRepairTest {

    private static final Rectangle MONITOR = new Rectangle(0, 0, 2560, 1440);

    @Test
    void sameScreenIsNoChange() {
        assertThat(ScreenState.of(MONITOR, AffineTransform.getScaleInstance(1.25, 1.25), 2))
                .isEqualTo(ScreenState.of(new Rectangle(MONITOR), AffineTransform.getScaleInstance(1.25, 1.25), 2));
    }

    @Test
    void otherScalingResolutionOrMonitorCountIsAChange() {
        ScreenState before = ScreenState.of(MONITOR, AffineTransform.getScaleInstance(1.0, 1.0), 2);

        assertThat(ScreenState.of(MONITOR, AffineTransform.getScaleInstance(1.5, 1.5), 2)).isNotEqualTo(before);
        assertThat(ScreenState.of(new Rectangle(0, 0, 1920, 1080), new AffineTransform(), 2)).isNotEqualTo(before);
        assertThat(ScreenState.of(MONITOR, new AffineTransform(), 1)).isNotEqualTo(before);
    }

    @Test
    void stateKeepsItsOwnCopyOfTheBounds() {
        Rectangle bounds = new Rectangle(MONITOR);
        ScreenState state = ScreenState.of(bounds, new AffineTransform(), 1);
        bounds.width = 100;

        assertThat(state.bounds().width).isEqualTo(2560);
    }
}
