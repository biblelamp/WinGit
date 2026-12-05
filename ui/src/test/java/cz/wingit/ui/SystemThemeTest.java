package cz.wingit.ui;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SystemThemeTest {

    @Test
    void windowsRegistryValueZeroMeansDark() {
        String dark = "\r\nHKEY_CURRENT_USER\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize\r\n"
                + "    AppsUseLightTheme    REG_DWORD    0x0\r\n\r\n";
        assertThat(SystemTheme.windowsDark(dark)).isTrue();
        assertThat(SystemTheme.windowsDark(dark.replace("0x0", "0x1"))).isFalse();
        assertThat(SystemTheme.windowsDark("ERROR: The system was unable to find the specified registry key")).isFalse();
        assertThat(SystemTheme.windowsDark(null)).isFalse();
    }

    @Test
    void gnomePreferDarkMeansDark() {
        assertThat(SystemTheme.gnomeDark("'prefer-dark'\n")).isTrue();
        assertThat(SystemTheme.gnomeDark("'default'\n")).isFalse();
        assertThat(SystemTheme.gnomeDark("'prefer-light'")).isFalse();
        assertThat(SystemTheme.gnomeDark(null)).isFalse();
    }

    @Test
    void macDarkStyleMeansDark() {
        assertThat(SystemTheme.macDark("Dark\n")).isTrue();
        assertThat(SystemTheme.macDark("")).isFalse();
        assertThat(SystemTheme.macDark(null)).isFalse();
    }

    @Test
    void windowsProgramsComeFromSystem32() {
        assertThat(SystemTheme.windowsProgram("reg.exe", "C:\\WINDOWS")).isEqualTo("C:\\WINDOWS\\System32\\reg.exe");
        assertThat(SystemTheme.windowsProgram("reg.exe", "D:\\Win\\")).isEqualTo("D:\\Win\\System32\\reg.exe");
        assertThat(SystemTheme.windowsProgram("reg.exe", null)).isEqualTo("C:\\Windows\\System32\\reg.exe");
        assertThat(SystemTheme.windowsProgram("reg.exe", " ")).isEqualTo("C:\\Windows\\System32\\reg.exe");
    }

    @Test
    void askingTheSystemNeverFails() {
        // whatever this machine has (or lacks): an answer, no exception
        assertThat(SystemTheme.prefersDark()).isIn(true, false);
    }
}
