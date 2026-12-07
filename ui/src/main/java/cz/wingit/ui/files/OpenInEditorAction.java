package cz.wingit.ui.files;

import java.awt.event.ActionEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import javax.swing.AbstractAction;
import javax.swing.SwingWorker;

import cz.wingit.core.diff.TextFiles;
import cz.wingit.core.status.FileChange;
import cz.wingit.ui.Messages;
import cz.wingit.ui.editor.TextEditors;

/**
 * "Open in Editor" for the one file selected in the Files pane: opens it in the text editor chosen in the
 * Settings dialog (WinGit's own by default), never runs it. Enabled when exactly one file is selected that
 * exists and holds text; whether it does is read in the background after each change of the selection.
 */
public final class OpenInEditorAction extends AbstractAction {

    private static final long serialVersionUID = 1L;

    private final FilesPane pane;
    /** The file the enabled state was last asked for; a later answer for another one is dropped. */
    private transient Path checking;

    public OpenInEditorAction(FilesPane pane) {
        super(Messages.get("files.openInEditor"));
        this.pane = pane;
        setEnabled(false);
        updateEnabled();
        pane.addSelectionChangeListener(this::updateEnabled);
    }

    private void updateEnabled() {
        Optional<Path> file = selectedFile();
        checking = file.orElse(null);
        if (file.isEmpty()) {
            setEnabled(false);
            return;
        }
        setEnabled(false); // until the file is known to be text
        Path asked = file.get();
        new SwingWorker<Boolean, Void>() {
            @Override
            protected Boolean doInBackground() {
                return TextFiles.isText(asked);
            }

            @Override
            protected void done() {
                if (!asked.equals(checking)) {
                    return; // the selection moved on meanwhile
                }
                try {
                    setEnabled(get());
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    setEnabled(false);
                }
            }
        }.execute();
    }

    private Optional<Path> selectedFile() {
        Optional<Path> repo = pane.repository();
        List<FileChange> selected = pane.selectedChanges();
        if (repo.isEmpty() || selected.size() != 1) {
            return Optional.empty();
        }
        return Optional.of(repo.get().resolve(selected.get(0).path()));
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        selectedFile().ifPresent(file -> TextEditors.open(pane, file));
    }
}
