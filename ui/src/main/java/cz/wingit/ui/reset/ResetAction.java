package cz.wingit.ui.reset;

import java.awt.Component;
import java.awt.event.ActionEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;

import javax.swing.AbstractAction;
import javax.swing.SwingWorker;

import cz.wingit.core.GitService;
import cz.wingit.core.log.CommitInfo;
import cz.wingit.core.reflog.BranchMove;
import cz.wingit.core.reflog.ResetMode;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Dialogs;
import cz.wingit.ui.common.LocalProblems;
import cz.wingit.ui.repositories.RepositoriesPane;

/**
 * "Reset Branch to Here…" for the commit selected in a history: asks how (see {@link ResetDialog}) and resets
 * the checked-out branch to it. Refused with a detached HEAD or while a merge, rebase, ... waits to be finished.
 */
public final class ResetAction extends AbstractAction {

    private static final long serialVersionUID = 1L;

    private final transient GitService git;
    private final transient Supplier<Optional<Path>> repository;
    private final transient Supplier<Optional<CommitInfo>> commit;
    private final Component parent;
    private final transient Runnable afterwards;
    private boolean busy;

    /**
     * @param label      the menu text
     * @param repository the repository whose history it is
     * @param commit     the selected commit
     * @param afterwards runs on the EDT after a reset, e.g. to refresh the panes
     */
    public ResetAction(String label, GitService git, Supplier<Optional<Path>> repository,
                       Supplier<Optional<CommitInfo>> commit, Component parent, Runnable afterwards) {
        super(label);
        this.git = git;
        this.repository = repository;
        this.commit = commit;
        this.parent = parent;
        this.afterwards = afterwards;
    }

    /** For the history of the main window: enabled while a repository is open. */
    public static ResetAction forMainWindow(String labelKey, GitService git, RepositoriesPane pane,
                                            Supplier<Optional<CommitInfo>> commit, Component parent,
                                            Runnable afterwards) {
        ResetAction action = new ResetAction(Messages.get(labelKey), git, pane::openedRepository, commit, parent,
                afterwards);
        action.setEnabled(pane.openedRepository().isPresent());
        pane.addOpenListener(opened -> action.setEnabled(opened.isPresent()));
        return action;
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        Optional<Path> opened = repository.get();
        if (busy || opened.isEmpty()) {
            return;
        }
        Optional<CommitInfo> selected = commit.get();
        if (selected.isEmpty()) {
            Dialogs.showInfo(parent, Messages.get("reset.title"), Messages.get("reset.noCommit"));
            return;
        }
        Path repo = opened.get();
        CommitInfo target = selected.get();
        busy = true;
        new SwingWorker<Prepared, Void>() {
            @Override
            protected Prepared doInBackground() {
                BranchMove move = git.branchMove(repo, target.id());
                return new Prepared(move, ResetMode.lostByHard(git.status(repo).changes()));
            }

            @Override
            protected void done() {
                busy = false;
                Prepared prepared;
                try {
                    prepared = get();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (ExecutionException ex) {
                    Dialogs.showError(parent, Messages.get("reset.error.title"), ex);
                    return;
                }
                switch (prepared.move().state()) {
                    case DETACHED:
                        Dialogs.showInfo(parent, Messages.get("reset.title"), Messages.get("reset.detached"));
                        return;
                    case OPERATION_IN_PROGRESS:
                        Dialogs.showInfo(parent, Messages.get("reset.title"), Messages.get("reset.inProgress"));
                        return;
                    default:
                        ResetDialog.show(parent, prepared.move(), target, prepared.hardLosses())
                                .ifPresent(mode -> reset(repo, target, mode));
                }
            }
        }.execute();
    }

    /** What the dialog needs, read in the background. */
    private record Prepared(BranchMove move, List<String> hardLosses) {
    }

    private void reset(Path repo, CommitInfo target, ResetMode mode) {
        busy = true;
        new SwingWorker<List<String>, Void>() {
            @Override
            protected List<String> doInBackground() {
                return git.reset(repo, target.id(), mode);
            }

            @Override
            protected void done() {
                busy = false;
                try {
                    List<String> busyFiles = get();
                    afterwards.run();
                    if (!busyFiles.isEmpty()) {
                        LocalProblems.offerBusyFiles(parent, git, repo, busyFiles, afterwards);
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    Dialogs.showError(parent, Messages.get("reset.error.title"), ex);
                    afterwards.run();
                }
            }
        }.execute();
    }
}
