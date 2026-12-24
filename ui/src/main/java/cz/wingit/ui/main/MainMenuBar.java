package cz.wingit.ui.main;

import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowEvent;
import java.util.List;

import javax.swing.Action;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

import cz.wingit.ui.Messages;
import cz.wingit.ui.remote.RemoteAction;

/**
 * Main menu. Only items that actually work are added; menus grow with the features.
 * Each menu is laid out in one method below.
 */
public final class MainMenuBar extends JMenuBar {

    private static final long serialVersionUID = 1L;

    /** Items of the Repository menu; {@code settings} is the application Settings…. */
    public record RepositoryItems(Action addOrCreate, Action cloneRepository, Action close, Action remove,
                                  Action repositorySettings, Action lostWork, Action gitCommands,
                                  Action openFolder, Action openTerminal, Action settings) {
    }

    /** Items of the Local menu; a group with no actions is left out together with its separator. */
    public record LocalItems(Action commit, List<Action> fileActions, List<Action> stashActions) {
    }

    /** Items of the Branch menu. */
    public record BranchItems(Action newBranch, Action renameBranch, Action deleteBranch,
                              Action merge, Action cherryPick, Action abortMerge, Action reset,
                              Action newTag, Action pushTag, Action renameTag, Action deleteTag) {
    }

    /** Items of the Remote menu; the name of {@code pullOtherWay} is read again whenever the menu opens. */
    public record RemoteItems(Action fetch, Action pull, RemoteAction pullOtherWay, Action push) {
    }

    /** Items of the Help menu. */
    public record HelpItems(Action website, Action reportIssue, Action checkForUpdates, Action about) {
    }

    public MainMenuBar(RepositoryItems repository, LocalItems local, BranchItems branch, RemoteItems remote,
                       HelpItems help) {
        add(repositoryMenu(repository, exitItem()));
        add(localMenu(local));
        add(branchMenu(branch));
        add(remoteMenu(remote));
        add(helpMenu(help));
    }

    /**
     * <pre>
     * Add or Create…, Clone…
     * ───
     * Close, Remove from List, Repository Settings…
     * ───
     * Git Command Log…, Recover Lost Work…
     * ───
     * Open in Explorer, Open in Terminal
     * ───
     * Settings…
     * ───
     * Exit
     * </pre>
     */
    private static JMenu repositoryMenu(RepositoryItems items, JMenuItem exit) {
        JMenu menu = new JMenu(Messages.get("menu.repository"));
        menu.setMnemonic(KeyEvent.VK_R);
        menu.add(items.addOrCreate());
        menu.add(items.cloneRepository());
        menu.addSeparator();
        menu.add(items.close());
        menu.add(items.remove());
        menu.add(items.repositorySettings());
        menu.addSeparator();
        menu.add(items.gitCommands());
        menu.add(items.lostWork());
        menu.addSeparator();
        menu.add(items.openFolder());
        menu.add(items.openTerminal());
        menu.addSeparator();
        menu.add(items.settings());
        menu.addSeparator();
        menu.add(exit);
        return menu;
    }

    /**
     * <pre>
     * Commit…
     * ───
     * Stage, Unstage, Discard Changes…, Delete…
     * ───
     * Stash Changes…, Show Stashed Changes, Apply Stash, Apply and Delete Stash, Delete Stash…
     * </pre>
     */
    private static JMenu localMenu(LocalItems items) {
        JMenu menu = new JMenu(Messages.get("menu.local"));
        menu.setMnemonic(KeyEvent.VK_L);
        menu.add(items.commit());
        if (!items.fileActions().isEmpty()) {
            menu.addSeparator();
            items.fileActions().forEach(menu::add);
        }
        if (!items.stashActions().isEmpty()) {
            menu.addSeparator();
            items.stashActions().forEach(menu::add);
        }
        return menu;
    }

    /**
     * <pre>
     * New Branch…, Rename Branch…, Delete Branch…
     * ───
     * Merge…, Cherry-Pick…, Abort Merge…, Reset…
     * ───
     * New Tag…, Push Tag, Rename Tag…, Delete Tag…
     * </pre>
     */
    private static JMenu branchMenu(BranchItems items) {
        JMenu menu = new JMenu(Messages.get("menu.branch"));
        menu.setMnemonic(KeyEvent.VK_B);
        menu.add(items.newBranch());
        menu.add(items.renameBranch());
        menu.add(items.deleteBranch());
        menu.addSeparator();
        menu.add(items.merge());
        menu.add(items.cherryPick());
        menu.add(items.abortMerge());
        menu.add(items.reset());
        menu.addSeparator();
        menu.add(items.newTag());
        menu.add(items.pushTag());
        menu.add(items.renameTag());
        menu.add(items.deleteTag());
        return menu;
    }

    /**
     * <pre>
     * Fetch, Pull, Pull with Rebase / with Merge (the other way), Push
     * </pre>
     */
    private static JMenu remoteMenu(RemoteItems items) {
        JMenu menu = new JMenu(Messages.get("menu.remote"));
        menu.setMnemonic(KeyEvent.VK_M);
        menu.add(items.fetch());
        menu.add(items.pull());
        menu.add(items.pullOtherWay());
        menu.add(items.push());
        menu.addMenuListener(new MenuListener() {
            @Override
            public void menuSelected(MenuEvent e) {
                items.pullOtherWay().updatePullMode();
            }

            @Override
            public void menuDeselected(MenuEvent e) {
                // nothing to do
            }

            @Override
            public void menuCanceled(MenuEvent e) {
                // nothing to do
            }
        });
        return menu;
    }

    /**
     * Last on the bar:
     * <pre>
     * Website, Report an Issue
     * ───
     * Check for Updates
     * ───
     * About
     * </pre>
     */
    private static JMenu helpMenu(HelpItems items) {
        JMenu menu = new JMenu(Messages.get("menu.help"));
        menu.setMnemonic(KeyEvent.VK_H);
        menu.add(items.website());
        menu.add(items.reportIssue());
        menu.addSeparator();
        menu.add(items.checkForUpdates());
        menu.addSeparator();
        menu.add(items.about());
        return menu;
    }

    private JMenuItem exitItem() {
        JMenuItem exit = new JMenuItem(Messages.get("menu.repository.exit"));
        exit.setMnemonic(KeyEvent.VK_X);
        exit.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_X, InputEvent.ALT_DOWN_MASK));
        exit.addActionListener(e -> {
            Window window = SwingUtilities.getWindowAncestor(this);
            if (window != null) {
                // Same path as the close button, so window listeners (e.g. saving state) run.
                window.dispatchEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSING));
            }
        });
        return exit;
    }
}
