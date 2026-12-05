package cz.wingit.core.cli;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WindowsProgramsTest {

    @Test
    void programsComeFromSystem32() {
        assertThat(WindowsPrograms.system32("wsl.exe", "C:\\WINDOWS")).isEqualTo("C:\\WINDOWS\\System32\\wsl.exe");
        assertThat(WindowsPrograms.system32("cmd.exe", "D:\\Win\\")).isEqualTo("D:\\Win\\System32\\cmd.exe");
        assertThat(WindowsPrograms.system32("wsl.exe", null)).isEqualTo("C:\\Windows\\System32\\wsl.exe");
        assertThat(WindowsPrograms.system32("wsl.exe", " ")).isEqualTo("C:\\Windows\\System32\\wsl.exe");
    }
}
