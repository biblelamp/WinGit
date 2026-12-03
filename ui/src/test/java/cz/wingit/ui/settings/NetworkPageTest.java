package cz.wingit.ui.settings;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class NetworkPageTest {

    @Test
    void updateCheckAtStartIsShownAndChosenOnThePage() {
        NetworkPage page = new NetworkPage(Preferences.DEFAULT);
        assertThat(page.updatesBox().isSelected()).isFalse();

        page.updatesBox().setSelected(true);
        assertThat(page.applyTo(Preferences.DEFAULT).checkForUpdates()).isTrue();

        assertThat(new NetworkPage(Preferences.DEFAULT.withCheckForUpdates(true)).updatesBox().isSelected()).isTrue();
    }
}
