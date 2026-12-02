package cz.wingit.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Font;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class EditorFontTest {

    @AfterEach
    void restoreDefault() {
        EditorFont.setCurrent(EditorFont.DEFAULT);
    }

    @Test
    void defaultIsTheFontOfTheTextArea() {
        assertThat(EditorFont.DEFAULT.toFont()).isEqualTo(EditorFont.defaultFont());
        assertThat(EditorFont.DEFAULT.effectiveSize()).isEqualTo(EditorFont.defaultFont().getSize());
    }

    @Test
    void sizeOnlyKeepsTheDefaultFamily() {
        Font font = new EditorFont("", 20).toFont();
        assertThat(font.getFamily()).isEqualTo(EditorFont.defaultFont().getFamily());
        assertThat(font.getSize()).isEqualTo(20);
    }

    @Test
    void missingFamilyFallsBackToTheDefault() {
        String missing = "No Such Font 4711";
        assertThat(EditorFont.installed(missing)).isFalse();
        Font font = new EditorFont(missing, 15).toFont();
        assertThat(font.getFamily()).isEqualTo(EditorFont.defaultFont().getFamily());
        assertThat(font.getSize()).isEqualTo(15);
    }

    @Test
    void logicalMonospacedFamilyIsUsed() {
        assertThat(EditorFont.installed(Font.MONOSPACED)).isTrue();
        assertThat(new EditorFont(Font.MONOSPACED, 0).toFont().getName()).isEqualTo(Font.MONOSPACED);
    }

    @Test
    void sizeIsChecked() {
        assertThatThrownBy(() -> new EditorFont("", EditorFont.MAX_SIZE + 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(EditorFont.clamp(1)).isEqualTo(EditorFont.MIN_SIZE);
        assertThat(EditorFont.clamp(1000)).isEqualTo(EditorFont.MAX_SIZE);
        assertThat(new EditorFont("  Consolas ", 0).family()).isEqualTo("Consolas");
    }

    @Test
    void listenersHearOnlyRealChanges() {
        AtomicInteger calls = new AtomicInteger();
        Runnable listener = calls::incrementAndGet;
        EditorFont.addChangeListener(listener);
        try {
            EditorFont.setCurrent(EditorFont.DEFAULT);
            assertThat(calls).hasValue(0);
            EditorFont.setCurrent(new EditorFont("", 18));
            assertThat(calls).hasValue(1);
            assertThat(EditorFont.current()).isEqualTo(new EditorFont("", 18));
        } finally {
            EditorFont.removeChangeListener(listener);
        }
        EditorFont.setCurrent(EditorFont.DEFAULT);
        assertThat(calls).hasValue(1);
    }
}
