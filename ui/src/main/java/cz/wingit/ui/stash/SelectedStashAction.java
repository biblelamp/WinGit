package cz.wingit.ui.stash;

import java.awt.Component;
import java.awt.Cursor;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.AbstractAction;
import javax.swing.SwingWorker;

import cz.wingit.core.GitService;
import cz.wingit.core.refs.Stash;
import cz.wingit.ui.Messages;
import cz.wingit.ui.branches.BranchesPane;
import cz.wingit.ui.common.Dialogs;

/**
 * "Show Stashed Changes", "Apply Stash", "Apply and Delete Stash" and "Delete Stash" for the stash selected in
 * the Branches pane. Show opens a {@link StashWindow}; applying reports conflicts (the stash is kept then);
 * deleting always asks first.
 */
public final class SelectedStashAction extends AbstractAction {

    private static final long serialVersionUID = 1L;

    /** What the action does with the stash. */
    enum Kind {
        SHOW("showStash"),
        APPLY("applyStash"),
        POP("popStash"),
        DELETE("deleteStash");

        final String key;

        Kind(String key) {
            this.key = key;
        }
    }

    private final transient GitService git;
    private final BranchesPane pane;
    private final transient Runnable afterwards;
    private final Kind kind;
    private boolean busy;

    /** @param afterwards runs on the EDT after the stash was applied or deleted, e.g. to refresh the panes */
    public static SelectedStashAction show(GitService git, BranchesPane pane, Runnable afterwards) {
        return new SelectedStashAction(git, pane, afterwards, Kind.SHOW, KeyEvent.VK_W);
    }

    /** See {@link #show}. */
    public static SelectedStashAction apply(GitService git, BranchesPane pane, Runnable afterwards) {
        return new SelectedStashAction(git, pane, afterwards, Kind.APPLY, KeyEvent.VK_A);
    }

    /** See {@link #show}. */
    public static SelectedStashAction pop(GitService git, BranchesPane pane, Runnable afterwards) {
        return new SelectedStashAction(git, pane, afterwards, Kind.POP, KeyEvent.VK_P);
    }

    /** See {@link #show}. */
    public static SelectedStashAction delete(GitService git, BranchesPane pane, Runnable afterwards) {
        return new SelectedStashAction(git, pane, afterwards, Kind.DELETE, KeyEvent.VK_E);
    }

    private SelectedStashAction(GitService git, BranchesPane pane, Runnable afterwards, Kind kind, int mnemonic) {
        super(Messages.get("menu.local." + kind.key));
        putValue(MNEMONIC_KEY, mnemonic);
        this.git = git;
        this.pane = pane;
        this.afterwards = afterwards;
        this.kind = kind;
        updateEnabled();
        pane.addSelectionListener(this::updateEnabled);
    }

    private void updateEnabled() {
        setEnabled(!busy && pane.selectedStash().isPresent());
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        Optional<Path> opened = pane.repository();
        Optional<Stash> selected = pane.selectedStash();
        if (busy || opened.isEmpty() || selected.isEmpty()) {
            return;
        }
        if (kind == Kind.SHOW) {
            StashWindow.open(pane, git, opened.get(), selected.get(), afterwards);
            return;
        }
        setBusy(true);
        perform(git, pane, opened.get(), selected.get(), kind, afterwards, done -> setBusy(false));
    }

    /**
     * Applies, applies and deletes, or deletes {@code stash} (Delete asks first). The stash is looked up by its id
     * first, so it is found also when the list changed since it was read. Call on the EDT.
     *
     * @param afterwards runs on the EDT once Git has run, e.g. to refresh the panes
     * @param finished   gets {@code true} once the stash was applied or deleted without conflicts, {@code false}
     *                   if not (cancelled, not found, conflicts, error); also when nothing was run
     */
    static void perform(GitService git, Component parent, Path repo, Stash stash, Kind kind, Runnable afterwards,
                        Consumer<Boolean> finished) {
        if (kind == Kind.DELETE && !Dialogs.confirmWarning(parent, Messages.get("deleteStash.title"), new Object[] {
            Messages.format("deleteStash.confirm", stash.ref(), stash.message()),
            Dialogs.cannotUndo(Messages.get("deleteStash.lost"))})) {
            finished.accept(false);
            return;
        }
        parent.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<List<String>, Void>() {
            @Override
            protected List<String> doInBackground() {
                Optional<Stash> current = git.refs(repo).stashes().stream()
                        .filter(s -> s.id().equals(stash.id())).findFirst();
                if (current.isEmpty()) {
                    return null; // applied and deleted, or deleted, elsewhere
                }
                if (kind == Kind.DELETE) {
                    git.dropStash(repo, current.get());
                    return List.of();
                }
                return git.applyStash(repo, current.get(), kind == Kind.POP);
            }

            @Override
            protected void done() {
                parent.setCursor(null);
                afterwards.run();
                boolean succeeded = false;
                try {
                    List<String> conflicts = get();
                    if (conflicts == null) {
                        Dialogs.showInfo(parent, Messages.get("stashWindow.title.short"),
                                Messages.format("stashWindow.gone", stash.message()));
                    } else if (!conflicts.isEmpty()) {
                        Dialogs.showInfo(parent, Messages.get("applyStash.conflicts.title"),
                                Messages.format("applyStash.conflicts.message", stash.ref(), conflicts.size(),
                                        Dialogs.pathList(conflicts)));
                    } else {
                        succeeded = true;
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    Dialogs.showError(parent, Messages.format(kind.key + ".error.title", stash.ref()), ex);
                }
                finished.accept(succeeded);
            }
        }.execute();
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        updateEnabled();
    }
}
