package cz.wingit.ui.files;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.SwingWorker;

import cz.wingit.core.GitService;
import cz.wingit.core.ignore.IgnoreChoices;
import cz.wingit.core.ignore.IgnoreChoices.IgnoreChoice;
import cz.wingit.core.status.ChangeType;
import cz.wingit.core.status.FileChange;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Dialogs;

/**
 * "Ignore (.gitignore)" submenu of the Files pane for new (untracked) files: ignore exactly the selected
 * files, all files with their extension, or their folder. The pattern is added to the root
 * {@code .gitignore}; the files then disappear from the list. Disabled unless all selected files are new.
 */
public final class IgnoreMenu extends JMenu {

    private static final long serialVersionUID = 1L;

    private final transient GitService git;
    private final FilesPane pane;
    private final transient Runnable afterwards;

    /** @param afterwards runs on the EDT after the file was changed, e.g. to refresh the panes */
    public IgnoreMenu(GitService git, FilesPane pane, Runnable afterwards) {
        super(Messages.get("files.ignore"));
        this.git = git;
        this.pane = pane;
        this.afterwards = afterwards;
        rebuild();
        pane.addSelectionChangeListener(this::rebuild);
    }

    /** Only new files: a file Git already tracks stays tracked whatever {@code .gitignore} says. */
    static boolean ignorable(List<FileChange> changes) {
        return !changes.isEmpty() && changes.stream().allMatch(c -> c.unstaged() == ChangeType.UNTRACKED);
    }

    /** The menu text of {@code choice}. */
    static String label(IgnoreChoice choice) {
        switch (choice.kind()) {
            case EXTENSION:
                return Messages.format("files.ignore.extension", choice.subject());
            case FOLDER:
                return Messages.format("files.ignore.folder", display(choice.subject()));
            default:
                return choice.patterns().size() == 1
                        ? Messages.format("files.ignore.file", display(choice.subject()))
                        : Messages.format("files.ignore.files", choice.patterns().size());
        }
    }

    private static String display(String path) {
        return path.replace('/', File.separatorChar);
    }

    private void rebuild() {
        removeAll();
        List<FileChange> selected = pane.selectedChanges();
        boolean enabled = ignorable(selected);
        setEnabled(enabled);
        setToolTipText(enabled ? null : Messages.get("files.ignore.tooltip"));
        if (!enabled) {
            return;
        }
        for (IgnoreChoice choice : IgnoreChoices.forPaths(selected.stream().map(FileChange::path).toList())) {
            JMenuItem item = new JMenuItem(label(choice));
            item.setToolTipText(String.join("  ", choice.patterns()));
            item.addActionListener(e -> ignore(choice.patterns()));
            add(item);
        }
    }

    private void ignore(List<String> patterns) {
        Optional<Path> repo = pane.repository();
        if (repo.isEmpty()) {
            return;
        }
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                git.ignore(repo.get(), patterns);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    Dialogs.showError(pane, Messages.get("files.ignore.error.title"), ex.getCause());
                }
                afterwards.run();
            }
        }.execute();
    }
}
