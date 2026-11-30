package cz.wingit.ui.files;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.util.List;

import org.junit.jupiter.api.Test;

import cz.wingit.core.ignore.IgnoreChoices;
import cz.wingit.core.status.ChangeType;
import cz.wingit.core.status.FileChange;

class IgnoreMenuTest {

    @Test
    void onlyNewFilesCanBeIgnored() {
        FileChange untracked = new FileChange("a.log", null, ChangeType.UNTRACKED);
        FileChange modified = new FileChange("b.txt", null, ChangeType.MODIFIED);

        assertThat(IgnoreMenu.ignorable(List.of(untracked))).isTrue();
        assertThat(IgnoreMenu.ignorable(List.of(untracked, modified))).isFalse();
        assertThat(IgnoreMenu.ignorable(List.of())).isFalse();
    }

    @Test
    void labelsNameWhatIsIgnored() {
        List<String> one = IgnoreChoices.forPaths(List.of("build/app.log")).stream().map(IgnoreMenu::label).toList();
        assertThat(one).containsExactly("This File: app.log", "All *.log Files",
                "Folder build" + File.separator);

        List<String> two = IgnoreChoices.forPaths(List.of("a.log", "b.log")).stream().map(IgnoreMenu::label).toList();
        assertThat(two).containsExactly("These Files (2)", "All *.log Files");
    }
}
