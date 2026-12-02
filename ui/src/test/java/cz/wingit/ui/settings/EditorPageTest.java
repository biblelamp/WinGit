package cz.wingit.ui.settings;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Font;

import org.junit.jupiter.api.Test;

import cz.wingit.ui.EditorFont;

class EditorPageTest {

    @Test
    void savedFontIsPreselectedAndDefaultSizeStaysDefault() {
        EditorPage page = new EditorPage(new EditorFont(Font.MONOSPACED, 17));
        assertThat(page.familyBox().getSelectedItem()).isEqualTo(Font.MONOSPACED);
        assertThat(page.sizeSpinner().getValue()).isEqualTo(17);
        assertThat(page.applyTo(Preferences.DEFAULT).editorFont()).isEqualTo(new EditorFont(Font.MONOSPACED, 17));

        page.resetButton().doClick();
        assertThat(page.selection()).isEqualTo(EditorFont.DEFAULT);
    }

    @Test
    void choosingTheDefaultSizeStoresNoSize() {
        EditorPage page = new EditorPage(EditorFont.DEFAULT);
        page.sizeSpinner().setValue(EditorFont.DEFAULT.effectiveSize() + 2);
        assertThat(page.selection().size()).isEqualTo(EditorFont.DEFAULT.effectiveSize() + 2);
        page.sizeSpinner().setValue(EditorFont.DEFAULT.effectiveSize());
        assertThat(page.selection()).isEqualTo(EditorFont.DEFAULT);
    }

    @Test
    void tellsMonospacedFonts() {
        assertThat(EditorPage.monospaced(Font.MONOSPACED)).isTrue();
        assertThat(EditorPage.monospaced(Font.SANS_SERIF)).isFalse();
    }
}
