package cz.wingit.ui.stash;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import cz.wingit.core.refs.Stash;

class StashWindowTest {

    @Test
    void titleNamesTheStashAndTheRepository() {
        Stash stash = new Stash(0, "0123456789012345678901234567890123456789", "On main: half-done");

        assertThat(StashWindow.title(Path.of("work", "project"), stash))
                .contains("On main: half-done").contains("project");
    }
}
