package cz.wingit.ui.repositories;

import java.awt.event.ActionEvent;
import java.nio.file.Path;
import java.util.concurrent.ExecutionException;

import javax.swing.AbstractAction;
import javax.swing.SwingWorker;

import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Dialogs;
import cz.wingit.ui.common.SystemShell;

/**
 * "Open in Explorer" / "Open in Terminal" for the repository selected in the list. Enabled while a
 * repository whose folder exists is selected.
 */
public final class OpenRepositoryAction extends AbstractAction {

    private static final long serialVersionUID = 1L;

    private final transient RepositoriesPane pane;
    private final boolean terminal;

    /** Opens the folder of the repository in the file manager. */
    public static OpenRepositoryAction folder(RepositoriesPane pane) {
        return new OpenRepositoryAction(pane, false, Messages.get(SystemShell.isWindows()
                ? "menu.repository.openFolder" : "menu.repository.openFolder.other"));
    }

    /** Opens a terminal in the folder of the repository. */
    public static OpenRepositoryAction terminal(RepositoriesPane pane) {
        return new OpenRepositoryAction(pane, true, Messages.get("menu.repository.openTerminal"));
    }

    private OpenRepositoryAction(RepositoriesPane pane, boolean terminal, String name) {
        super(name);
        this.pane = pane;
        this.terminal = terminal;
        updateEnabled();
        pane.addSelectionListener(this::updateEnabled);
    }

    private void updateEnabled() {
        setEnabled(pane.selectedExistingRepository().isPresent());
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        pane.selectedExistingRepository().ifPresent(this::open);
    }

    private void open(Path repository) {
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                if (terminal) {
                    SystemShell.openTerminal(repository);
                } else {
                    SystemShell.openFolder(repository);
                }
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
