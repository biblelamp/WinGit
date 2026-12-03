package cz.wingit.core.cli;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;

import org.junit.jupiter.api.Test;

class WslPathTest {

    @Test
    void readsBothHostNames() {
        assertThat(WslPath.parse("\\\\wsl.localhost\\Ubuntu\\home\\me\\project"))
                .contains(new WslPath("Ubuntu", "/home/me/project"));
        assertThat(WslPath.parse("\\\\wsl$\\Debian\\srv\\repo")).contains(new WslPath("Debian", "/srv/repo"));
    }

    @Test
    void hostNameIgnoresCaseButDistroKeepsIt() {
        assertThat(WslPath.parse("\\\\WSL.LocalHost\\Ubuntu-24.04\\tmp"))
                .contains(new WslPath("Ubuntu-24.04", "/tmp"));
        assertThat(WslPath.parse("\\\\WSL$\\ubuntu\\tmp")).contains(new WslPath("ubuntu", "/tmp"));
    }

    @Test
    void acceptsForwardSlashesTrailingSeparatorsAndTheLongForm() {
        assertThat(WslPath.parse("//wsl.localhost/Ubuntu/home/me/")).contains(new WslPath("Ubuntu", "/home/me"));
        assertThat(WslPath.parse("\\\\wsl.localhost\\Ubuntu\\home\\\\me\\\\"))
                .contains(new WslPath("Ubuntu", "/home/me"));
        assertThat(WslPath.parse("\\\\?\\UNC\\wsl.localhost\\Ubuntu\\home\\me"))
                .contains(new WslPath("Ubuntu", "/home/me"));
    }

    @Test
    void theDistroItselfIsItsRoot() {
        assertThat(WslPath.parse("\\\\wsl.localhost\\Ubuntu")).contains(new WslPath("Ubuntu", "/"));
        assertThat(WslPath.parse("\\\\wsl.localhost\\Ubuntu\\")).contains(new WslPath("Ubuntu", "/"));
    }

    @Test
    void keepsSpacesAndNonAsciiNames() {
        assertThat(WslPath.parse("\\\\wsl.localhost\\My Distro\\home\\Jan Novák\\čeština repo"))
                .contains(new WslPath("My Distro", "/home/Jan Novák/čeština repo"));
    }

    @Test
    void otherPathsAreNotWsl() {
        assertThat(WslPath.parse("C:\\Users\\me\\repo")).isEmpty();
        assertThat(WslPath.parse("\\\\server\\share\\repo")).isEmpty();
        assertThat(WslPath.parse("\\\\wsl.localhost")).isEmpty();
        assertThat(WslPath.parse("\\\\wsl.localhost\\")).isEmpty();
        assertThat(WslPath.parse("/home/me/repo")).isEmpty();
        assertThat(WslPath.parse("relative\\wsl.localhost\\x")).isEmpty();
        assertThat(WslPath.parse("")).isEmpty();
        assertThat(WslPath.parse(null)).isEmpty();
        assertThat(WslPath.isWsl("\\\\wsl.localhost\\Ubuntu\\x")).isTrue();
        assertThat(WslPath.isWsl("C:\\x")).isFalse();
    }

    @Test
    void drivePathsGoUnderMnt() {
        assertThat(WslPath.driveToLinux("C:\\Users\\me\\AppData\\Local\\Temp\\a b.sh"))
                .contains("/mnt/c/Users/me/AppData/Local/Temp/a b.sh");
        assertThat(WslPath.driveToLinux("d:/data/")).contains("/mnt/d/data");
        assertThat(WslPath.driveToLinux("E:\\")).contains("/mnt/e");
        assertThat(WslPath.driveToLinux("E:")).contains("/mnt/e");
        assertThat(WslPath.driveToLinux("C:relative")).isEmpty();
        assertThat(WslPath.driveToLinux("1:\\x")).isEmpty();
        assertThat(WslPath.driveToLinux("\\\\server\\share")).isEmpty();
    }

    @Test
    void toLinuxMapsTheSameDistroAndDrivesOnly() {
        assertThat(WslPath.toLinux("\\\\wsl$\\Ubuntu\\home\\me\\.ssh\\id_ed25519", "ubuntu"))
                .contains("/home/me/.ssh/id_ed25519");
        assertThat(WslPath.toLinux("\\\\wsl$\\Debian\\home\\me\\key", "Ubuntu")).isEmpty();
        assertThat(WslPath.toLinux("C:\\Users\\me\\key", "Ubuntu")).contains("/mnt/c/Users/me/key");
        assertThat(WslPath.toLinux("\\\\server\\share\\key", "Ubuntu")).isEqualTo(Optional.empty());
    }
}
