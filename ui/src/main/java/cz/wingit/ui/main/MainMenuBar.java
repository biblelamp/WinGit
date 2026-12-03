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
import cz.wingit.ui.reposettings.RepositorySettingsAction;

/**
 * Main menu. Only items that actually work are added; menus grow with the features.
 */
public final class MainMenuBar extends JMenuBar {

    private static final long serialVersionUID = 1L;

    private final JMenu repositoryMenu;
    private final JMenu remoteMenu;
    private final Action removeRepository;

    public MainMenuBar(Action addOrCreateRepository, Action cloneRepository, Action closeRepository,
                       Action removeRepository, Action commit, Action fetch, Action pull, Action push,
                       Action newBranch,
                       Action renameBranch, Action deleteBranch, Action merge, Action abortMerge,
                       Action newTag, Action pushTag, Action renameTag, Action deleteTag,
                       List<Action> stashActions, Action... fileActions) {
        JMenu repository = new JMenu(Messages.get("menu.repository"));
        repositoryMenu = repository;
        this.removeRepository = removeRepository;
        repository.setMnemonic(KeyEvent.VK_R);
        repository.add(addOrCreateRepository);
        repository.add(cloneRepository);
        repository.addSeparator();
        repository.add(closeRepository);
        repository.add(removeRepository);
        repository.addSeparator();
        repository.add(exitItem());
        add(repository);

        JMenu local = new JMenu(Messages.get("menu.local"));
        local.setMnemonic(KeyEvent.VK_L);
        local.add(commit);
        if (fileActions.length > 0) {
            local.addSeparator();
            for (Action action : fileActions) {
                local.add(action);
            }
        }
        if (!stashActions.isEmpty()) {
            local.addSeparator();
            stashActions.forEach(local::add);
        }
        add(local);

        JMenu branch = new JMenu(Messages.get("menu.branch"));
        branch.setMnemonic(KeyEvent.VK_B);
        branch.add(newBranch);
        branch.add(renameBranch);
        branch.add(deleteBranch);
        branch.addSeparator();
        branch.add(merge);
        branch.add(abortMerge);
        branch.addSeparator();
        branch.add(newTag);
        branch.add(pushTag);
        branch.add(renameTag);
        branch.add(deleteTag);
        add(branch);

        JMenu remote = new JMenu(Messages.get("menu.remote"));
        remoteMenu = remote;
        remote.setMnemonic(KeyEvent.VK_M);
        remote.add(fetch);
        remote.add(pull);
        remote.add(push);
        add(remote);
    }

    /**
     * Adds the pull of the other way (with rebase, or with merge) right below Pull; its name is read again
     * whenever the Remote menu opens.
     */
    public void addPullOtherWay(Action pull, RemoteAction otherWay) {
        int index = remoteMenu.getMenuComponentCount();
        for (int i = 0; i < remoteMenu.getMenuComponentCount(); i++) {
            if (remoteMenu.getMenuComponent(i) instanceof JMenuItem item && item.getAction() == pull) {
                index = i + 1;
                break;
            }
        }
        remoteMenu.insert(otherWay, index);
        remoteMenu.addMenuListener(new MenuListener() {
            @Override
            public void menuSelected(MenuEvent e) {
                otherWay.updatePullMode();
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
    }

    /** Adds Settings… to the Repository menu, in its own group just above Exit. */
    /** Adds "Repository Settings…" below "Remove from List". */
    public void addRepositorySettingsAction(Action repositorySettings) {
        for (int i = 0; i < repositoryMenu.getMenuComponentCount(); i++) {
            if (repositoryMenu.getMenuComponent(i) instanceof JMenuItem item && item.getAction() == removeRepository) {
                repositoryMenu.insert(repositorySettings, i + 1);
                return;
            }
        }
        repositoryMenu.add(repositorySettings);
    }

    /** Adds "Open in Explorer" and "Open in Terminal" in their own group below "Repository Settings…". */
    public void addOpenActions(Action... actions) {
        int index = repositoryMenu.getMenuComponentCount();
        for (int i = 0; i < repositoryMenu.getMenuComponentCount(); i++) {
            if (repositoryMenu.getMenuComponent(i) instanceof JMenuItem item
                    && item.getAction() instanceof RepositorySettingsAction) {
                index = i + 1;
                break;
            }
        }
        repositoryMenu.insertSeparator(index++);
        for (Action action : actions) {
            repositoryMenu.insert(action, index++);
        }
    }

    public void addSettingsAction(Action settings) {
        int exitIndex = repositoryMenu.getMenuComponentCount() - 1;
        repositoryMenu.insert(settings, exitIndex);
        repositoryMenu.insertSeparator(exitIndex + 1);
    }

    /** Help menu, last on the bar: website, report an issue, check for updates, About. */
    public void addHelpMenu(Action website, Action reportIssue, Action checkForUpdates, Action about) {
        JMenu help = new JMenu(Messages.get("menu.help"));
        help.setMnemonic(KeyEvent.VK_H);
        help.add(website);
        help.add(reportIssue);
        help.addSeparator();
        help.add(checkForUpdates);
        help.addSeparator();
        help.add(about);
        add(help);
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
