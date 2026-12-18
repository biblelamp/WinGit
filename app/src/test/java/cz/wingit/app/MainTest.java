package cz.wingit.app;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MainTest {

    @Test
    void versionComesFromMavenWhenNotLaunchedByJpackage() {
        assertThat(System.getProperty("wingit.version")).isNull();
        assertThat(Main.version()).matches("\\d+\\.\\d+\\.\\d+.*");
    }

    @Test
    void packagedAppKeepsTheBetaSuffix() {
        System.setProperty("wingit.version", "0.7.0-beta.1");
        try {
            assertThat(Main.version()).isEqualTo("0.7.0-beta.1");
        } finally {
            System.clearProperty("wingit.version");
        }
    }
}
