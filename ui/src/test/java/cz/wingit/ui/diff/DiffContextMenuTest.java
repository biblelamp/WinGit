package cz.wingit.ui.diff;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import cz.wingit.ui.Messages;
import cz.wingit.ui.Theme;

class DiffContextMenuTest {

    @BeforeAll
    static void installTheme() {
        Theme.install(Theme.Mode.LIGHT);
    }

    @Test
    void contextMenuIsOursAndTranslated() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            DiffSide side = new DiffSide(true);
            JPopupMenu menu = side.textArea().getPopupMenu();

            assertThat(items(menu)).extracting(JMenuItem::getText).containsExactly(
                    Messages.get("diff.menu.copy"), Messages.get("diff.menu.selectAll"),
                    Messages.get("diff.menu.find"));
        });
    }

    @Test
    void caretIsShownWhenTheReadOnlyDiffHasFocus() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            DiffSide side = new DiffSide(true);
            javax.swing.text.JTextComponent area = side.textArea();
            java.awt.event.FocusEvent gained = new java.awt.event.FocusEvent(area,
                    java.awt.event.FocusEvent.FOCUS_GAINED);
            for (java.awt.event.FocusListener listener : area.getFocusListeners()) {
                listener.focusGained(gained);
            }
            assertThat(area.isEditable()).isFalse();
            assertThat(area.getCaret().isVisible()).isTrue();
            assertThat(area.getCaretColor().getAlpha()).isGreaterThan(0);
        });
    }

    @Test
    void copyNeedsSelectionAndFindNeedsSearch() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            DiffSide side = new DiffSide(false);
            List<JMenuItem> items = items(side.textArea().getPopupMenu());
            JMenuItem copy = items.get(0);
            JMenuItem find = items.get(2);

            side.textArea().setText("some text");
            side.updatePopupMenu();
            assertThat(copy.isEnabled()).isFalse();
            assertThat(find.isVisible()).isFalse();

            side.textArea().select(0, 4);
            AtomicInteger opened = new AtomicInteger();
            side.setFindAction(opened::incrementAndGet);
            assertThat(copy.isEnabled()).isTrue();
            assertThat(find.isVisible()).isTrue();

            find.doClick();
            assertThat(opened).hasValue(1);
        });
    }

    private static List<JMenuItem> items(JPopupMenu menu) {
        return Arrays.stream(menu.getComponents()).filter(JMenuItem.class::isInstance)
                .map(JMenuItem.class::cast).toList();
    }
}
