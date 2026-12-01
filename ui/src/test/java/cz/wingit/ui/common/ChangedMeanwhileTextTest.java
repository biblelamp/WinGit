package cz.wingit.ui.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;

import org.junit.jupiter.api.Test;

import cz.wingit.core.GitChangedMeanwhileException;

class ChangedMeanwhileTextTest {

    @Test
    void namesTheChangedFileWithoutMissingTexts() {
        String text = Dialogs.describe(GitChangedMeanwhileException.file("dir/a.txt"));
        assertThat(text).contains("dir" + File.separatorChar + "a.txt")
                .doesNotContain("error.changedMeanwhile").doesNotContain("{0}");
    }

    @Test
    void explainsAChangedListOfStashes() {
        assertThat(Dialogs.describe(GitChangedMeanwhileException.stashes()))
                .isNotBlank().doesNotContain("error.changedMeanwhile");
    }
}
