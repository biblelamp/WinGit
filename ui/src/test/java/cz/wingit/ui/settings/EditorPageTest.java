package cz.wingit.ui.settings;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Font;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cz.wingit.ui.EditorFont;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.SystemShell;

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
    void textEditorIsBuiltInOrAnExistingProgram(@TempDir Path dir) throws Exception {
        int[] changes = {0};
        EditorPage page = new EditorPage(EditorFont.DEFAULT, Optional.empty(), () -> changes[0]++);
        TextEditorChoice choice = page.textEditor();
        assertThat(choice.builtInButton().isSelected()).isTrue();
        assertThat(choice.field().isEnabled()).isFalse();
        assertThat(page.acceptable()).isTrue();
        assertThat(page.applyTo(Preferences.DEFAULT).textEditor()).isEmpty();

        choice.otherButton().doClick();
        assertThat(choice.field().isEnabled()).isTrue();
        assertThat(page.acceptable()).isFalse(); // no program yet
        assertThat(choice.problemLabel().getText()).isEqualTo(Messages.get("settings.textEditor.missing"));

        choice.field().setText(dir.resolve("missing.exe").toString());
        assertThat(page.acceptable()).isFalse();
        assertThat(choice.problemLabel().getText()).isEqualTo(Messages.get("settings.textEditor.notFound"));

        if (SystemShell.isWindows()) {
            Path script = Files.createFile(dir.resolve("editor.cmd"));
            choice.field().setText(script.toString());
            assertThat(page.acceptable()).isFalse(); // cmd.exe would read the file name as commands
            assertThat(choice.problemLabel().getText()).isEqualTo(Messages.get("settings.textEditor.notExe"));
        }

        Path program = Files.createFile(dir.resolve("editor.exe"));
        choice.field().setText("\"" + program + "\"");
        assertThat(page.acceptable()).isTrue();
        assertThat(page.applyTo(Preferences.DEFAULT).textEditor()).contains(program);
        assertThat(changes[0]).isPositive();

        choice.builtInButton().doClick();
        assertThat(page.applyTo(Preferences.DEFAULT).textEditor()).isEmpty();
    }

    @Test
    void savedProgramIsPreselected(@TempDir Path dir) throws Exception {
        Path program = Files.createFile(dir.resolve("editor.exe"));
        EditorPage page = new EditorPage(EditorFont.DEFAULT, Optional.of(program), () -> { });
        assertThat(page.textEditor().otherButton().isSelected()).isTrue();
        assertThat(page.textEditor().field().getText()).isEqualTo(program.toString());
        assertThat(page.applyTo(Preferences.DEFAULT).textEditor()).contains(program);
    }

    @Test
    void tellsMonospacedFonts() {
        assertThat(EditorPage.monospaced(Font.MONOSPACED)).isTrue();
        assertThat(EditorPage.monospaced(Font.SANS_SERIF)).isFalse();
    }
}
