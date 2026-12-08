package cz.wingit.ui.editor;

import java.awt.Component;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;

import javax.swing.JFrame;
import javax.swing.SwingWorker;
import javax.swing.WindowConstants;

import com.formdev.flatlaf.extras.FlatSVGUtils;
import com.formdev.flatlaf.util.UIScale;

import cz.wingit.core.text.NotTextException;
import cz.wingit.core.text.RepositoryEncoding;
import cz.wingit.core.text.TextDocument;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Dialogs;

/**
 * WinGit's own text editor: a window per file (opening the file again brings its window to the front).
 * Closing it with unsaved changes asks first.
 */
final class EditorWindow extends JFrame {

    private static final long serialVersionUID = 1L;

    /** The open windows by file, in the order they were opened. */
    private static final Map<Path, EditorWindow> OPEN = new LinkedHashMap<>();

    private final EditorPanel panel;

    private EditorWindow(Path file, TextDocument document, FileTime written) {
        setIconImages(FlatSVGUtils.createWindowIconImages("/cz/wingit/ui/icons/app/wingit.svg"));
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        panel = new EditorPanel(file, document, written,
                () -> dispatchEvent(new WindowEvent(this, WindowEvent.WINDOW_CLOSING)),
                () -> setTitle(panelTitle()));
        setContentPane(panel);
        setJMenuBar(panel.menuBar());
        setTitle(panel.title());
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (panel.askToClose()) {
                    dispose();
                }
            }
        });
    }

    private String panelTitle() {
        return panel.title();
    }

    /**
     * Shows the window of {@code file}: brings an open one to the front, otherwise reads the file in the
     * background and opens a new window over {@code parent}. Call on the EDT.
     */
    static void open(Component parent, Path file) {
        Path key = file.toAbsolutePath().normalize();
        if (bringToFront(key)) {
            return;
        }
        new SwingWorker<Object[], Void>() {
            @Override
            protected Object[] doInBackground() throws IOException {
                TextDocument read = TextDocument.read(key, RepositoryEncoding.fallbackFor(key));
                return new Object[] {read, Files.getLastModifiedTime(key)};
            }

            @Override
            protected void done() {
                try {
                    Object[] result = get();
                    if (bringToFront(key)) {
                        return; // opened twice quickly
                    }
                    EditorWindow window = new EditorWindow(key, (TextDocument) result[0], (FileTime) result[1]);
                    OPEN.put(key, window);
                    window.setSize(UIScale.scale(900), UIScale.scale(700));
                    Window owner = parent instanceof Window ? (Window) parent : Dialogs.owner(parent);
                    window.setLocationRelativeTo(owner);
                    window.setVisible(true);
                    window.panel.focusText();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    showOpenError(parent, key, e.getCause());
                }
            }
        }.execute();
    }

    private static boolean bringToFront(Path key) {
        EditorWindow open = OPEN.get(key);
        if (open == null) {
            return false;
        }
        open.setExtendedState(open.getExtendedState() & ~JFrame.ICONIFIED);
        open.toFront();
        open.panel.focusText();
        return true;
    }

    private static void showOpenError(Component parent, Path file, Throwable error) {
        String title = Messages.get("editor.error.open.title");
        if (error instanceof NotTextException) {
            NotTextException notText = (NotTextException) error;
            Dialogs.showError(parent, title, notText.tooLarge()
                    ? Messages.format("editor.error.tooLarge", file.toString(),
                            String.valueOf(TextDocument.MAX_SIZE / (1024 * 1024)))
                    : Messages.format("files.openInEditor.notText", file.toString()));
        } else {
            Dialogs.showError(parent, title, error);
        }
    }

    /** Closes all windows, asking about unsaved changes in each; false if one stays open. */
    static boolean closeAll() {
        for (EditorWindow window : new ArrayList<>(OPEN.values())) {
            if (window.panel.hasUnsavedChanges()) {
                bringToFront(window.panel.file());
            }
            if (!window.panel.askToClose()) {
                return false;
            }
            window.dispose();
        }
        return true;
    }

    @Override
    public void dispose() {
        OPEN.remove(panel.file(), this);
        super.dispose();
    }
}
