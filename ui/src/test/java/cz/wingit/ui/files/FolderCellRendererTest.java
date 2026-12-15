package cz.wingit.ui.files;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

class FolderCellRendererTest {

    /** One unit per character keeps the widths easy to count. */
    private static final ToIntFunction<String> CHARS = String::length;

    private static final String FOLDER = "zaf-core\\src\\main\\java\\cz\\zaf\\sipvalidator\\nsesss2017\\pravidla02";

    @Test
    void folderThatFitsIsShownWhole() {
        assertThat(FolderCellRenderer.shorten(FOLDER, '\\', FOLDER.length(), CHARS)).isEqualTo(FOLDER);
        assertThat(FolderCellRenderer.shorten("", '\\', 0, CHARS)).isEmpty();
    }

    @Test
    void longFolderKeepsItsFirstAndLastFolders() {
        assertThat(FolderCellRenderer.shorten(FOLDER, '\\', 45, CHARS))
                .isEqualTo("zaf-core\\…\\sipvalidator\\nsesss2017\\pravidla02");
        assertThat(FolderCellRenderer.shorten(FOLDER, '\\', 33, CHARS))
                .isEqualTo("zaf-core\\…\\nsesss2017\\pravidla02");
    }

    @Test
    void narrowColumnKeepsTheLastFolder() {
        assertThat(FolderCellRenderer.shorten(FOLDER, '\\', 21, CHARS)).isEqualTo("zaf-core\\…\\pravidla02");
        assertThat(FolderCellRenderer.shorten(FOLDER, '\\', 20, CHARS)).isEqualTo("…\\pravidla02");
    }

    @Test
    void whenNotEvenTheLastFolderFitsTheCellCutsTheEnd() {
        assertThat(FolderCellRenderer.shorten(FOLDER, '\\', 5, CHARS)).isEqualTo(FOLDER);
        assertThat(FolderCellRenderer.shorten("averyveryverylongfolder", '\\', 10, CHARS))
                .isEqualTo("averyveryverylongfolder");
    }

    @Test
    void sameNamesInDifferentFoldersStayApart() {
        String other = FOLDER.replace("nsesss2017", "nsesss2024");
        assertThat(FolderCellRenderer.shorten(FOLDER, '\\', 33, CHARS))
                .isNotEqualTo(FolderCellRenderer.shorten(other, '\\', 33, CHARS));
    }
}
