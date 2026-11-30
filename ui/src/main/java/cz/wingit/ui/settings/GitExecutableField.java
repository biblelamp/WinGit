package cz.wingit.ui.settings;

import java.awt.BorderLayout;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;

import com.formdev.flatlaf.FlatClientProperties;

import cz.wingit.core.GitService;
import cz.wingit.core.cli.GitExecutable;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.SshKeyField;

/**
 * The Git executable: a text field with a Browse button, and a {@link #statusLabel() status} with the
 * version of the chosen Git, checked in the background a moment after each change, or why it cannot be used.
 * Without a chosen Git the field shows the one found on {@code PATH}; that one (or an empty field) means
 * "git from PATH", so it is not stored as a fixed path.
 */
final class GitExecutableField extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final int CHECK_DELAY_MS = 400;

    /** Result of the last check. */
    enum State { CHECKING, OK, MISSING_ON_PATH, INVALID }

    private final JTextField field = new JTextField(26);
    private final JButton browse = new JButton(Messages.get("settings.gitExe.browse"));
    private final JLabel status = new JLabel(" ");
    private final transient GitService git;
    private final transient Runnable onStateChange;
    private final Timer checkTimer;
    /** The Git on {@code PATH} once looked up; {@code null} before or if there is none. */
    private transient Path onPath;
    /** Increases with every check, so a late answer for an older text is ignored. */
    private int checkNumber;
    private State state = State.CHECKING;

    /** @param onStateChange runs on the EDT when {@link #state()} changes */
    GitExecutableField(GitService git, Runnable onStateChange) {
        super(new BorderLayout(6, 0));
        this.git = git;
        this.onStateChange = onStateChange;
        field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, Messages.get("settings.gitExe.default"));
        field.putClientProperty(FlatClientProperties.TEXT_FIELD_SHOW_CLEAR_BUTTON, true);
        browse.addActionListener(e -> browse());
        status.putClientProperty("html.disable", Boolean.TRUE);
        add(field, BorderLayout.CENTER);
        add(browse, BorderLayout.EAST);

        checkTimer = new Timer(CHECK_DELAY_MS, e -> check());
        checkTimer.setRepeats(false);
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                changed();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                changed();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                changed();
            }
        });
    }

    /** The chosen executable; empty for {@code git} from {@code PATH} (also when the field shows that one). */
    Optional<Path> executable() {
        return typed().filter(path -> !path.equals(onPath));
    }

    /**
     * Shows {@code executable} and checks it; without one, looks up the Git on {@code PATH} and shows its
     * path (unless something was typed meanwhile).
     */
    void setExecutable(Optional<Path> executable) {
        field.setText(executable.map(Path::toString).orElse(""));
        field.setCaretPosition(0);
        checkTimer.stop();
        new SwingWorker<Optional<Path>, Void>() {
            @Override
            protected Optional<Path> doInBackground() {
                return GitExecutable.findOnPath();
            }

            @Override
            protected void done() {
                try {
                    onPath = get().orElse(null);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    onPath = null;
                }
                if (onPath != null && executable.isEmpty() && field.getText().isEmpty()) {
                    field.setText(onPath.toString()); // checked by the document listener
                    field.setCaretPosition(0);
                } else {
                    checkTimer.stop();
                    check();
                }
            }
        }.execute();
    }

    State state() {
        return state;
    }

    /**
     * Whether the dialog may be confirmed: a chosen file must have answered as Git; with "git from PATH"
     * anything goes (without Git on {@code PATH} nothing works anyway, and the status says so).
     */
    boolean acceptable() {
        return executable().isEmpty() && !isInvalidText() || state == State.OK;
    }

    JTextField textField() {
        return field;
    }

    /** The version or the problem, to show under the field. */
    JLabel statusLabel() {
        return status;
    }

    String statusText() {
        return status.getText();
    }

    private Optional<Path> typed() {
        return SshKeyField.parse(field.getText());
    }

    private boolean isInvalidText() {
        return !field.getText().isBlank() && typed().isEmpty();
    }

    private void changed() {
        setState(State.CHECKING, Messages.get("settings.gitExe.checking"));
        checkTimer.restart();
    }

    private void check() {
        int number = ++checkNumber;
        if (isInvalidText()) {
            setState(State.INVALID, Messages.get("settings.gitExe.missing"));
            return;
        }
        Optional<Path> chosen = executable();
        setState(State.CHECKING, Messages.get("settings.gitExe.checking"));
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() {
                if (chosen.isEmpty()) {
                    if (GitExecutable.findOnPath().isEmpty()) {
                        return null;
                    }
                } else if (!Files.isRegularFile(chosen.get())) {
                    throw new IllegalArgumentException("missing");
                }
                return git.gitVersion(chosen);
            }

            @Override
            protected void done() {
                if (number != checkNumber) {
                    return; // the text changed meanwhile
                }
                try {
                    String version = get();
                    if (version == null) {
                        setState(State.MISSING_ON_PATH, Messages.get("settings.gitExe.notFound"));
                    } else {
                        setState(State.OK, Messages.format(chosen.isEmpty()
                                ? "settings.gitExe.versionOnPath" : "settings.gitExe.version", version));
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    setState(State.INVALID, Messages.get(e.getCause() instanceof IllegalArgumentException
                            ? "settings.gitExe.missing" : "settings.gitExe.notGit"));
                }
            }
        }.execute();
    }

    private void setState(State newState, String text) {
        status.setText(text);
        status.setForeground(UIManager.getColor(newState == State.OK || newState == State.CHECKING
                ? "Label.disabledForeground" : "Component.error.focusedBorderColor"));
        if (newState != state) {
            state = newState;
            onStateChange.run();
        }
    }

    private void browse() {
        Path start = typed().map(Path::getParent).filter(Files::isDirectory)
                .orElseGet(GitExecutableField::defaultFolder);
        JFileChooser chooser = new JFileChooser(start.toFile());
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        chooser.setDialogTitle(Messages.get("settings.gitExe.browse.title"));
        if (isWindows()) {
            chooser.setFileFilter(new FileNameExtensionFilter(Messages.get("settings.gitExe.filter"), "exe"));
        }
        typed().map(Path::toFile).filter(File::isFile).ifPresent(chooser::setSelectedFile);
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION && chooser.getSelectedFile() != null) {
            field.setText(chooser.getSelectedFile().toPath().toString());
            field.setCaretPosition(0);
        }
    }

    /** The folder of the Git on {@code PATH}, else the usual install folder, else the home folder. */
    private static Path defaultFolder() {
        Optional<Path> folder = GitExecutable.findOnPath().map(Path::getParent);
        if (folder.isPresent()) {
            return folder.get();
        }
        String programFiles = System.getenv("ProgramFiles");
        if (programFiles != null && Files.isDirectory(Path.of(programFiles, "Git", "cmd"))) {
            return Path.of(programFiles, "Git", "cmd");
        }
        return Path.of(System.getProperty("user.home"));
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }
}
