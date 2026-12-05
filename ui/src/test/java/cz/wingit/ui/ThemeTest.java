package cz.wingit.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;

import javax.swing.UIManager;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

class ThemeTest {

    @AfterAll
    static void restoreLightTheme() {
        Theme.install(Theme.Mode.LIGHT);
    }

    @Test
    void everyModeParsesBackFromItsCode() {
        for (Theme.Mode mode : Theme.Mode.values()) {
            assertThat(Theme.Mode.fromCode(mode.code())).isEqualTo(mode);
        }
        assertThat(Theme.Mode.fromCode("dark_contrast")).isEqualTo(Theme.Mode.DARK_CONTRAST);
        assertThat(Theme.Mode.fromCode(" DARK ")).isEqualTo(Theme.Mode.DARK);
        assertThat(Theme.Mode.fromCode("purple")).isEqualTo(Theme.Mode.LIGHT);
        assertThat(Theme.Mode.fromCode(null)).isEqualTo(Theme.Mode.LIGHT);
    }

    @Test
    void onlyTheDarkModesAreDark() {
        assertThat(Theme.Mode.SYSTEM.isDark()).isFalse(); // unknown until resolved
        assertThat(Theme.Mode.LIGHT.isDark()).isFalse();
        assertThat(Theme.Mode.DARK.isDark()).isTrue();
        assertThat(Theme.Mode.DARK_CONTRAST.isDark()).isTrue();
    }

    @Test
    void onlySystemIsResolved() {
        assertThat(Theme.resolve(Theme.Mode.LIGHT)).isEqualTo(Theme.Mode.LIGHT);
        assertThat(Theme.resolve(Theme.Mode.DARK)).isEqualTo(Theme.Mode.DARK);
        assertThat(Theme.resolve(Theme.Mode.DARK_CONTRAST)).isEqualTo(Theme.Mode.DARK_CONTRAST);
        assertThat(Theme.resolve(Theme.Mode.SYSTEM)).isIn(Theme.Mode.LIGHT, Theme.Mode.DARK);
    }

    @Test
    void installedSystemModeIsLightOrDark() {
        Theme.install(Theme.Mode.SYSTEM);

        assertThat(Theme.current()).isIn(Theme.Mode.LIGHT, Theme.Mode.DARK);
    }

    @Test
    void highContrastThemeHasNearBlackListsAndBrightText() {
        Theme.install(Theme.Mode.DARK_CONTRAST);

        assertThat(UIManager.getLookAndFeel()).isInstanceOf(WinGitDarkContrastLaf.class);
        assertThat(rgb("List.background")).isEqualTo(0x1E1E1E);
        assertThat(rgb("Table.background")).isEqualTo(0x1E1E1E);
        assertThat(rgb("Panel.background")).isEqualTo(0x252526);
        assertThat(rgb("Label.foreground")).isEqualTo(0xE6E6E6);
        assertThat(UIManager.getColor("Table.selectionInactiveBackground"))
                .isEqualTo(Theme.SELECTION_INACTIVE_DARK_CONTRAST);
    }

    @Test
    void everyModeHasAName() {
        for (Theme.Mode mode : Theme.Mode.values()) {
            assertThat(Messages.get("settings.theme." + mode.code())).isNotBlank();
        }
    }

    private static int rgb(String key) {
        Color color = UIManager.getColor(key);
        return color.getRGB() & 0xFFFFFF;
    }
}
