package cz.wingit.ui.main;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.event.ActionEvent;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;

import javax.swing.AbstractAction;

import org.junit.jupiter.api.Test;

import cz.wingit.ui.common.Icons;

class MainToolBarTest {

    @Test
    void everyToolbarButtonHasTooltip() {
        Arrays.stream(MainToolBar.GROUPS).flatMap(Arrays::stream).forEach(id ->
                assertThat(MainToolBar.tooltip(id, null)).as("tooltip %s", id).endsWith("not available yet"));
        assertThat(MainToolBar.tooltip("stage", new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
            }
        })).isEqualTo("Stage the selected files");
    }

    @Test
    void everyToolbarButtonHasLoadableIcon() {
        Arrays.stream(MainToolBar.GROUPS).flatMap(Arrays::stream).forEach(id ->
                assertThat(Icons.toolbar(id).hasFound()).as("icon %s", id).isTrue());
    }

    @Test
    void pushShowsWhatItWouldSend() {
        MainToolBar toolBar = new MainToolBar(Map.of());
        toolBar.showPushCount(Optional.of("3"), "release");
        assertThat(toolBar.button("push").getText()).isEqualTo("Push \u21913");
        assertThat(toolBar.button("push").getToolTipText()).endsWith("3 commit(s) of release not on the server yet");

        toolBar.showPushCount(Optional.empty(), "");
        assertThat(toolBar.button("push").getText()).isEqualTo("Push");
        assertThat(toolBar.button("push").getToolTipText()).isEqualTo(MainToolBar.tooltip("push", null));
    }
}
