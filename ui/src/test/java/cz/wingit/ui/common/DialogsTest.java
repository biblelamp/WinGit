package cz.wingit.ui.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Dimension;

import javax.swing.JTextArea;

import org.junit.jupiter.api.Test;

import com.formdev.flatlaf.util.UIScale;

class DialogsTest {

    @Test
    void wrappedTextIsNoWiderThanNeededAndWrapsVeryLongNames() {
        JTextArea shortText = Dialogs.wrapped("Delete?");
        Dimension shortSize = shortText.getPreferredSize();
        assertThat(shortSize.width).isLessThan(UIScale.scale(200));

        JTextArea longText = Dialogs.wrapped("Delete the local branch \"#9979_-_" + "x_".repeat(150) + "\"?");
        Dimension longSize = longText.getPreferredSize();
        assertThat(longSize.width).isEqualTo(UIScale.scale(520));
        assertThat(longSize.height).isGreaterThan(2 * shortSize.height); // several lines
    }
}
