package cz.wingit.ui.diff;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import cz.wingit.ui.EditorFont;

class DiffSideFontTest {

    @AfterEach
    void restoreDefault() {
        EditorFont.setCurrent(EditorFont.DEFAULT);
    }

    @Test
    void newSideUsesTheChosenFont() {
        EditorFont.setCurrent(new EditorFont("", 21));
        assertThat(new DiffSide(true).textFont().getSize()).isEqualTo(21);
    }
}
