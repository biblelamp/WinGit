package cz.wingit.ui.files;

import java.awt.event.ActionEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import javax.swing.AbstractAction;
import javax.swing.SwingWorker;

import cz.wingit.core.status.FileChange;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Dialogs;
import cz.wingit.ui.common.SystemShell;

/**
 * "Show in Explorer" for the one file selected in the Files pane: opens its folder with the file selected
 * (on Windows). Enabled when exactly one file is selected.
 */
public final class ShowInFolderAction extends AbstractAction {

    private static final long serialVersionUID = 1L;

    private final FilesPane pane;

    public ShowInFolderAction(FilesPane pane) {
        super(Messages.get(SystemShell.isWindows() ? "files.showInFolder" : "files.showInFolder.other"));
        this.pane = pane;
        updateEnabled();
        pane.addSelectionChangeListener(this::updateEnabled);
    }

    private void updateEnabled() {
        setEnabled(pane.selectedChanges().size() == 1);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        Optional<Path> repo = pane.repository();
        List<FileChange> selected = pane.selectedChanges();
        if (repo.isEmpty() || selected.size() != 1) {
            return;
        }
        Path file = repo.get().resolve(selected.get(0).path());
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                SystemShell.showInFolder(file);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    Dialogs.showError(pane, Messages.get("shell.error.title"), ex.getCause());
                }
            }
        }.execute();
    }
}
