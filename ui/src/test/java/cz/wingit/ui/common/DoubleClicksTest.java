package cz.wingit.ui.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JPanel;

import org.junit.jupiter.api.Test;

class DoubleClicksTest {

    private final JPanel source = new JPanel();
    private final List<Integer> opened = new ArrayList<>();

    /** Item = row of 20 px height; no item below 100 px. */
    private final DoubleClicks.Detector<Integer> detector = new DoubleClicks.Detector<>(
            e -> e.getY() < 100 ? e.getY() / 20 : null, e -> opened.add(e.getY() / 20), 500);

    @Test
    void twoTapsOnTheSameRowAtDifferentPointsOpenIt() {
        release(1000, 5, 21, InputEvent.BUTTON1_DOWN_MASK);
        release(1300, 14, 38, InputEvent.BUTTON1_DOWN_MASK); // moved 9 px and 17 px, still row 1
        assertThat(opened).containsExactly(1);
    }

    @Test
    void tapsOnDifferentRowsOrTooSlowDoNotOpen() {
        release(1000, 5, 21, InputEvent.BUTTON1_DOWN_MASK);
        release(1200, 5, 45, InputEvent.BUTTON1_DOWN_MASK); // row 2
        release(1800, 5, 45, InputEvent.BUTTON1_DOWN_MASK); // 600 ms later
        assertThat(opened).isEmpty();
    }

    @Test
    void thirdTapDoesNotOpenAgainAndEmptyAreaNeverOpens() {
        release(1000, 5, 21, InputEvent.BUTTON1_DOWN_MASK);
        release(1100, 5, 21, InputEvent.BUTTON1_DOWN_MASK);
        release(1200, 5, 21, InputEvent.BUTTON1_DOWN_MASK);
        release(2000, 5, 150, InputEvent.BUTTON1_DOWN_MASK);
        release(2100, 5, 150, InputEvent.BUTTON1_DOWN_MASK);
        assertThat(opened).containsExactly(1);
    }

    @Test
    void rightButtonDoesNotCount() {
        release(1000, 5, 21, InputEvent.BUTTON1_DOWN_MASK);
        release(1100, 5, 21, InputEvent.BUTTON3_DOWN_MASK);
        release(1200, 5, 21, InputEvent.BUTTON1_DOWN_MASK);
        assertThat(opened).isEmpty();
    }

    private void release(long when, int x, int y, int buttonMask) {
        int button = buttonMask == InputEvent.BUTTON1_DOWN_MASK ? MouseEvent.BUTTON1 : MouseEvent.BUTTON3;
        detector.mouseReleased(new MouseEvent(source, MouseEvent.MOUSE_RELEASED, when, buttonMask, x, y, 1, false, button));
    }
}
