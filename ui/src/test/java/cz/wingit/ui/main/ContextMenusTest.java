package cz.wingit.ui.main;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Component;
import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.List;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;

import org.junit.jupiter.api.Test;

import cz.wingit.ui.common.PopupMenus;

class ContextMenusTest {

    @Test
    void repositoriesMenuGroupsItems() {
        assertThat(items(ContextMenus.repositories(action("Remove"), action("Settings"), action("Folder"),
                action("Terminal"))))
                .containsExactly("Remove", "---", "Settings", "---", "Folder", "Terminal");
    }

    @Test
    void historyMenuGroupsItems() {
        assertThat(items(ContextMenus.history(action("Log"), action("Branch"), action("Tag"), action("Pick"),
                action("Revert"), action("Reset"), action("Id"), action("Short"), action("Message"))))
                .containsExactly("Log", "---", "Branch", "Tag", "---", "Pick", "Revert", "Reset", "---", "Id", "Short",
                        "Message");
    }

    @Test
    void filesMenuHoldsTheIgnoreSubmenu() {
        assertThat(items(ContextMenus.files(action("Stage"), action("Unstage"), action("Stash"), action("Discard"),
                action("Delete"), action("History"), action("Edit"), new JMenu("Ignore"), action("Show"))))
                .containsExactly("Stage", "Unstage", "---", "Stash", "Discard", "Delete", "---", "History", "Edit",
                        "Ignore", "Show");
    }

    @Test
    void branchTagAndStashMenusKeepTheirOrder() {
        assertThat(items(ContextMenus.branches(action("New"), action("Merge"), action("Again"), action("Rename"),
                action("Delete")))).containsExactly("New", "Merge", "Again", "Rename", "Delete");
        assertThat(items(ContextMenus.tags(action("New"), action("Push"), action("Rename"), action("Delete"))))
                .containsExactly("New", "Push", "Rename", "Delete");
        assertThat(items(ContextMenus.stashGroup(action("Stash")))).containsExactly("Stash");
        assertThat(items(ContextMenus.stashes(action("Show"), action("Apply"), action("Pop"), action("Delete"))))
                .containsExactly("Show", "---", "Apply", "Pop", "Delete");
    }

    @Test
    void itemIsHiddenWhileItsActionIsDisabledIfAsked() {
        Action hiding = action("Hiding");
        hiding.putValue(PopupMenus.HIDE_WHEN_DISABLED, Boolean.TRUE);
        hiding.setEnabled(false);
        JPopupMenu popup = PopupMenus.of(action("Plain"), hiding);
        JMenuItem item = (JMenuItem) popup.getComponent(1);
        assertThat(item.isVisible()).isFalse();
        hiding.setEnabled(true);
        assertThat(item.isVisible()).isTrue();
    }

    private static List<String> items(JPopupMenu popup) {
        List<String> items = new ArrayList<>();
        for (Component c : popup.getComponents()) {
            items.add(c instanceof JMenuItem item ? item.getText() : "---");
        }
        return items;
    }

    private static Action action(String name) {
        return new AbstractAction(name) {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                // not run in the test
            }
        };
    }
}
