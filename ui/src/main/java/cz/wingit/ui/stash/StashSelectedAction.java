package cz.wingit.ui.stash;

import java.awt.Cursor;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.stream.Collectors;

import javax.swing.AbstractAction;
import javax.swing.SwingWorker;

import cz.wingit.core.GitService;
import cz.wingit.core.status.ChangeType;
import cz.wingit.core.status.FileChange;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Dialogs;
import cz.wingit.ui.files.FilesPane;

/**
 * "Stash Selected": puts the changes of the files selected in the Files pane aside, new files included; the
 * other files stay as they are. Explains instead of stashing where Git would put more aside than was selected
 * ({@link #problem}). Off while a file with conflicts is selected.
 */
public final class StashSelectedAction extends AbstractAction {

    private static final long serialVersionUID = 1L;

    private final transient GitService git;
    private final FilesPane pane;
    private final transient Runnable afterwards;
    private boolean busy;

    /** @param afterwards runs on the EDT after stashing, e.g. to refresh the panes */
    public StashSelectedAction(GitService git, FilesPane pane, Runnable afterwards) {
        super(Messages.get("menu.local.stashSelected"));
        putValue(MNEMONIC_KEY, KeyEvent.VK_H);
        this.git = git;
        this.pane = pane;
        this.afterwards = afterwards;
        updateEnabled();
        pane.addSelectionChangeListener(this::updateEnabled);
    }

    private void updateEnabled() {
        setEnabled(!busy && canStash(pane.selectedChanges()));
    }

    /** Some files are selected, none of them with conflicts. */
    static boolean canStash(List<FileChange> selected) {
        return !selected.isEmpty() && selected.stream().noneMatch(c -> c.staged() == ChangeType.CONFLICTED
                || c.unstaged() == ChangeType.CONFLICTED);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        Optional<Path> opened = pane.repository();
        List<FileChange> selected = pane.selectedChanges();
        if (busy || opened.isEmpty() || !canStash(selected)) {
            return;
        }
        Path repo = opened.get();
        setBusy(true);
        new SwingWorker<List<FileChange>, Void>() {
            @Override
            protected List<FileChange> doInBackground() {
                return git.status(repo).changes(); // what is staged now, not when the list was read
            }

            @Override
            protected void done() {
                setBusy(false);
                try {
                    List<FileChange> all = get();
                    if (pane.repository().equals(Optional.of(repo))) {
                        ask(repo, all, current(all, selected));
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    Dialogs.showError(pane, Messages.get("stash.error.title"), ex);
                }
            }
        }.execute();
    }

    /** The changes of {@code all} at the paths of {@code selected}. */
    static List<FileChange> current(List<FileChange> all, List<FileChange> selected) {
        Set<String> paths = selected.stream().map(FileChange::path).collect(Collectors.toSet());
        return all.stream().filter(c -> paths.contains(c.path())).toList();
    }

    private void ask(Path repo, List<FileChange> all, List<FileChange> selected) {
        Optional<String> problem = problem(all, selected);
        if (problem.isPresent()) {
            Dialogs.showInfo(pane, Messages.get("stash.selected.title"), problem.get());
            return;
        }
        StashDialog.showSelected(pane, selected.size()).ifPresent(choice -> stash(repo, selected, choice.message()));
    }

    /**
     * Why {@code selected} cannot be stashed alone; empty if they can:
     * <ul>
     * <li>other files are staged: Git puts the whole index into the stash, so their changes would be there too;</li>
     * <li>a file is renamed by letter case only: on a case-insensitive disk Git cannot bring the old name back.</li>
     * </ul>
     */
    static Optional<String> problem(List<FileChange> all, List<FileChange> selected) {
        if (selected.isEmpty()) {
            return Optional.of(Messages.get("stash.nothing"));
        }
        if (!canStash(selected)) {
            return Optional.of(Messages.get("stash.conflicts"));
        }
        List<String> caseOnly = selected.stream()
                .filter(c -> c.originalPath() != null && c.originalPath().equalsIgnoreCase(c.path()))
                .map(FileChange::path).toList();
        if (!caseOnly.isEmpty()) {
            return Optional.of(Messages.format("stash.selected.caseOnly", Dialogs.pathList(caseOnly)));
        }
        List<String> otherStaged = all.stream().filter(c -> c.staged() != null && !selected.contains(c))
                .map(FileChange::path).toList();
        return otherStaged.isEmpty() ? Optional.empty()
                : Optional.of(Messages.format("stash.selected.otherStaged", otherStaged.size(),
                        Dialogs.pathList(otherStaged)));
    }

    private void stash(Path repo, List<FileChange> selected, String message) {
        setBusy(true);
        pane.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<Boolean, Void>() {
            @Override
            protected Boolean doInBackground() {
                return git.stashFiles(repo, selected, message);
            }

            @Override
            protected void done() {
                setBusy(false);
                pane.setCursor(null);
                try {
                    if (!get()) {
                        Dialogs.showInfo(pane, Messages.get("stash.selected.title"), Messages.get("stash.nothing"));
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    Dialogs.showError(pane, Messages.get("stash.error.title"), ex);
                }
                afterwards.run();
            }
        }.execute();
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        updateEnabled();
    }
}
