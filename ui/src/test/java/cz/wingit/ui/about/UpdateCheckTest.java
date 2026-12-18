package cz.wingit.ui.about;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class UpdateCheckTest {

    @Test
    void versionIsReadFromTheReleaseAddress() {
        String url = "https://github.com/biblelamp/WinGit/releases/tag/v0.5.0";
        assertThat(UpdateCheck.release(url)).contains(new UpdateCheck.Release("0.5.0", url));
        assertThat(UpdateCheck.release("https://github.com/biblelamp/WinGit/releases/tag/v1.2.3-rc1"))
                .map(UpdateCheck.Release::version).contains("1.2.3-rc1");
        assertThat(UpdateCheck.release("https://github.com/biblelamp/WinGit/releases")).isEmpty();
    }

    @Test
    void versionsAreComparedByNumbers() {
        assertThat(UpdateCheck.isNewer("0.5.1", "0.5.0")).isTrue();
        assertThat(UpdateCheck.isNewer("0.10.0", "0.9.9")).isTrue();
        assertThat(UpdateCheck.isNewer("1.0", "0.99.0")).isTrue();
        assertThat(UpdateCheck.isNewer("0.5.0", "0.5.0")).isFalse();
        assertThat(UpdateCheck.isNewer("0.5.0", "0.5.1")).isFalse();
        assertThat(UpdateCheck.isNewer("0.5.0", "0.5")).isFalse();
    }

    @Test
    void betaIsOfferedItsReleaseButNotAnOlderOne() {
        assertThat(UpdateCheck.isNewer("0.7.0", "0.7.0-beta.1")).isTrue();
        assertThat(UpdateCheck.isNewer("0.7.1", "0.7.0-beta.1")).isTrue();
        assertThat(UpdateCheck.isNewer("0.6.7", "0.7.0-beta.1")).isFalse();
    }

    @Test
    void releaseIsNewerThanItsSnapshotOrADevelopmentBuild() {
        assertThat(UpdateCheck.isNewer("0.5.0", "0.5.0-SNAPSHOT")).isTrue();
        assertThat(UpdateCheck.isNewer("0.5.0", "0.6.0-SNAPSHOT")).isFalse();
        assertThat(UpdateCheck.isNewer("0.5.0", null)).isTrue();
    }
}
