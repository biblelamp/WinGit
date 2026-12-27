package cz.wingit.ui.log;

import java.awt.Component;
import java.awt.event.ActionEvent;
import java.util.List;

import javax.swing.AbstractAction;

import cz.wingit.core.GitService;
import cz.wingit.core.status.ChangeType;
import cz.wingit.core.status.FileChange;
import cz.wingit.ui.Messages;
import cz.wingit.ui.files.FilesPane;

/**
 * "File History" for the one file selected in the Files pane: the history window with only the commits that
 * changed it, also before it was renamed or moved. Enabled when exactly one file is selected that the last
 * commit already has (a new file has no history yet).
 */
public final class FileHistoryAction extends AbstractAction {

    private static final long serialVersionUID = 1L;

    private final transient GitService git;
    private final FilesPane pane;
    private final Component owner;

    public FileHistoryAction(GitService git, FilesPane pane, Component owner) {
        super(Messages.get("files.history"));
        this.git = git;
        this.pane = pane;
        this.owner = owner;
        updateEnabled();
        pane.addSelectionChangeListener(this::updateEnabled);
    }

    private void updateEnabled() {
        List<FileChange> selected = pane.selectedChanges();
        setEnabled(selected.size() == 1 && historyPath(selected.get(0)) != null);
    }

    /** The path of {@code change} in the last commit; {@code null} for a file it does not have. */
    static String historyPath(FileChange change) {
        if (change.originalPath() != null) {
            return change.originalPath(); // renamed: the history is under the name it has in the last commit
        }
        if (change.unstaged() == ChangeType.UNTRACKED || change.staged() == ChangeType.ADDED) {
            return null;
        }
        return change.path();
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        List<FileChange> selected = pane.selectedChanges();
        String path = selected.size() == 1 ? historyPath(selected.get(0)) : null;
        if (path != null) {
            pane.repository().ifPresent(repo -> LogWindow.openFileHistory(owner, git, repo, path));
        }
    }
}
