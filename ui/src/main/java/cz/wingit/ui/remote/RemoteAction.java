package cz.wingit.ui.remote;

import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;

import java.util.concurrent.ExecutionException;

import javax.swing.AbstractAction;
import javax.swing.SwingWorker;
import javax.swing.KeyStroke;

import cz.wingit.core.GitService;
import cz.wingit.ui.Messages;
import cz.wingit.ui.repositories.RepositoriesPane;

/**
 * "Fetch" / "Pull" / "Push" for the opened repository. Enabled only while a repository is open.
 */
public final class RemoteAction extends AbstractAction {

    private static final long serialVersionUID = 1L;

    private final transient GitService git;
    private final RepositoriesPane pane;
    private final RemoteOperation.Kind kind;
    private final transient Runnable afterwards;
    /** {@link #pullOtherWay}: pulls the other way than configured. */
    private boolean otherWay;
    /** Whether pulls of the opened repository rebase, as read last. */
    private boolean rebases;

    /**
     * @param afterwards runs on the EDT when the operation finished (also after a failure), e.g. to refresh
     */
    public static RemoteAction fetch(GitService git, RepositoriesPane pane, Runnable afterwards) {
        RemoteAction action = new RemoteAction(git, pane, RemoteOperation.Kind.FETCH, afterwards,
                Messages.get("menu.remote.fetch"));
        action.putValue(MNEMONIC_KEY, KeyEvent.VK_F);
        return action;
    }

    /** See {@link #fetch}. */
    public static RemoteAction pull(GitService git, RepositoriesPane pane, Runnable afterwards) {
        RemoteAction action = new RemoteAction(git, pane, RemoteOperation.Kind.PULL, afterwards,
                Messages.get("menu.remote.pull"));
        action.putValue(MNEMONIC_KEY, KeyEvent.VK_L);
        action.putValue(ACCELERATOR_KEY, KeyStroke.getKeyStroke(KeyEvent.VK_T, InputEvent.CTRL_DOWN_MASK));
        return action;
    }

    /**
     * The pull the configuration does not do: "Pull with Rebase" while pulls merge, "Pull with Merge" while
     * they rebase. Call {@link #updatePullMode} to read the mode again (e.g. when the menu opens).
     */
    public static RemoteAction pullOtherWay(GitService git, RepositoriesPane pane, Runnable afterwards) {
        RemoteAction action = new RemoteAction(git, pane, RemoteOperation.Kind.PULL, afterwards,
                Messages.get("menu.remote.pullRebase"));
        action.otherWay = true;
        action.putValue(MNEMONIC_KEY, KeyEvent.VK_R);
        pane.addOpenListener(opened -> action.updatePullMode());
        return action;
    }

    /** See {@link #pull}. */
    public static RemoteAction push(GitService git, RepositoriesPane pane, Runnable afterwards) {
        RemoteAction action = new RemoteAction(git, pane, RemoteOperation.Kind.PUSH, afterwards,
                Messages.get("menu.remote.push"));
        action.putValue(MNEMONIC_KEY, KeyEvent.VK_P);
        action.putValue(ACCELERATOR_KEY, KeyStroke.getKeyStroke(KeyEvent.VK_K,
                InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK));
        return action;
    }

    private RemoteAction(GitService git, RepositoriesPane pane, RemoteOperation.Kind kind, Runnable afterwards,
                         String name) {
        super(name);
        this.git = git;
        this.pane = pane;
        this.kind = kind;
        this.afterwards = afterwards;
        setEnabled(pane.openedRepository().isPresent());
        pane.addOpenListener(opened -> setEnabled(opened.isPresent()));
    }

    /** Reads in the background whether pulls rebase and names the action after the other way. */
    public void updatePullMode() {
        if (!otherWay) {
            return;
        }
        pane.openedRepository().ifPresent(repo -> new SwingWorker<Boolean, Void>() {
            @Override
            protected Boolean doInBackground() {
                return git.pullRebases(repo);
            }

            @Override
            protected void done() {
                try {
                    rebases = get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (ExecutionException e) {
                    rebases = false; // unknown: offer the rebase, the usual wish
                }
                putValue(NAME, Messages.get(rebases ? "menu.remote.pullMerge" : "menu.remote.pullRebase"));
                putValue(MNEMONIC_KEY, rebases ? KeyEvent.VK_G : KeyEvent.VK_R);
            }
        }.execute());
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        pane.openedRepository().ifPresent(repo -> {
            if (otherWay) {
                new RemoteOperation(git, pane).runPull(repo, !rebases);
            } else {
                new RemoteOperation(git, pane).run(kind, repo);
            }
            afterwards.run();
        });
    }
}
