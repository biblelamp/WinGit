package cz.wingit.ui.settings;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import cz.wingit.ui.Language;
import cz.wingit.ui.Messages;
import cz.wingit.ui.history.AuthorDisplay;

class AppearancePageTest {

    @Test
    void circlesAreOffUntilChosen() {
        AppearancePage page = new AppearancePage(Preferences.DEFAULT);
        assertThat(page.initialsBox().isSelected()).isFalse();
        assertThat(page.picturesBox().isSelected()).isFalse();
        assertThat(page.picturesBox().isEnabled()).isFalse();
        assertThat(page.applyTo(Preferences.DEFAULT)).isEqualTo(Preferences.DEFAULT);
    }

    @Test
    void picturesNeedTheCircles() {
        AppearancePage page = new AppearancePage(Preferences.DEFAULT);
        page.initialsBox().doClick();
        assertThat(page.applyTo(Preferences.DEFAULT).authorDisplay()).isEqualTo(AuthorDisplay.INITIALS);
        page.picturesBox().doClick();
        assertThat(page.applyTo(Preferences.DEFAULT).authorDisplay()).isEqualTo(AuthorDisplay.PICTURES);

        page.initialsBox().doClick();
        assertThat(page.picturesBox().isEnabled()).isFalse();
        assertThat(page.picturesBox().isSelected()).isFalse();
        assertThat(page.applyTo(Preferences.DEFAULT).authorDisplay()).isEqualTo(AuthorDisplay.NAME_ONLY);

        page.initialsBox().doClick(); // the pictures have to be chosen again
        assertThat(page.picturesBox().isEnabled()).isTrue();
        assertThat(page.applyTo(Preferences.DEFAULT).authorDisplay()).isEqualTo(AuthorDisplay.INITIALS);
    }

    @Test
    void savedChoiceIsShown() {
        for (AuthorDisplay display : AuthorDisplay.values()) {
            Preferences saved = Preferences.DEFAULT.withAuthorDisplay(display);
            assertThat(new AppearancePage(saved).applyTo(Preferences.DEFAULT)).isEqualTo(saved);
        }
    }

    /** A label does not wrap: a long line would stretch the whole Settings dialog. */
    @Test
    void noteHasShortLinesInAllLanguages() {
        for (Language language : List.of(Language.ENGLISH, Language.RUSSIAN, Language.CZECH)) {
            assertThat(Messages.get(language, "settings.authors.note").split("\n")).as(language.toString())
                    .allSatisfy(line -> assertThat(line.length()).isLessThanOrEqualTo(95));
        }
    }
}
