package cz.wingit.ui.editor;

import java.awt.Component;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import javax.swing.SwingWorker;

import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Dialogs;
import cz.wingit.ui.common.SystemShell;

/**
 * Where text files are edited: in WinGit's own editor ({@link EditorWindow}, the default) or in a program
 * chosen in the Settings dialog, which gets the file as an argument. The choice is kept for the whole
 * application and applies at once.
 */
public final class TextEditors {

    private static volatile Optional<Path> program = Optional.empty();

    private TextEditors() {
    }

    /** The chosen program; empty for the built-in editor. */
    public static Optional<Path> program() {
        return program;
    }

    /** Uses {@code value} from now on; empty for the built-in editor. */
    public static void setProgram(Optional<Path> value) {
        program = Objects.requireNonNull(value, "value");
    }

    /**
     * Opens {@code file} (a text file) in the chosen editor; an error is shown over {@code parent}. Call on
     * the EDT.
     */
    public static void open(Component parent, Path file) {
        Optional<Path> chosen = program;
        if (chosen.isEmpty()) {
            EditorWindow.open(parent, file);
            return;
        }
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                SystemShell.openWith(chosen.get(), file);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Dialogs.showError(parent, Messages.get("shell.error.title"), e.getCause());
                }
            }
        }.execute();
    }

    /**
     * Closes the windows of the built-in editor, asking about unsaved changes. Call on the EDT before WinGit
     * ends.
     *
     * @return false if the user chose to stay (a window stays open)
     */
    public static boolean closeAll() {
        return EditorWindow.closeAll();
    }
}
