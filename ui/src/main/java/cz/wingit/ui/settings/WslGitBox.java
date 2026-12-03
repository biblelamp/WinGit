package cz.wingit.ui.settings;

import java.io.IOException;
import java.util.concurrent.ExecutionException;

import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.SwingWorker;
import javax.swing.UIManager;

import cz.wingit.core.GitService;
import cz.wingit.ui.Messages;

/**
 * "Use the Git inside WSL" check box (Windows only) and a {@link #statusLabel() status} under it: while the
 * box is on, the version of the Git in the default WSL distribution, or why there is none. An unusable WSL
 * does not block the dialog: the option affects only repositories inside WSL, which then show the error.
 */
final class WslGitBox {

    private final JCheckBox box = new JCheckBox(Messages.get("settings.wsl.enabled"));
    private final JLabel status = new JLabel(" ");
    private final transient GitService git;
    /** Increases with every check, so a late answer after the box changed again is ignored. */
    private int checkNumber;

    WslGitBox(GitService git, boolean selected) {
        this.git = git;
        status.putClientProperty("html.disable", Boolean.TRUE);
        box.setSelected(selected);
        box.addActionListener(e -> check());
        check();
    }

    JCheckBox checkBox() {
        return box;
    }

    JLabel statusLabel() {
        return status;
    }

    boolean selected() {
        return box.isSelected();
    }

    String statusText() {
        return status.getText();
    }

    private void check() {
        int number = ++checkNumber;
        if (!box.isSelected()) {
            show(" ", false);
            return;
        }
        show(Messages.get("settings.gitExe.checking"), false);
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() {
                return git.wslGitVersion();
            }

            @Override
            protected void done() {
                if (number != checkNumber) {
                    return;
                }
                try {
                    show(Messages.format("settings.wsl.version", get()), false);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    // wsl.exe did not start (an IOException inside the GitException): no WSL at all
                    show(Messages.get(e.getCause() != null && e.getCause().getCause() instanceof IOException
                            ? "settings.wsl.noWsl" : "settings.wsl.noGit"), true);
                }
            }
        }.execute();
    }

    private void show(String text, boolean error) {
        status.setText(text);
        status.setForeground(UIManager.getColor(error ? "Component.error.focusedBorderColor"
                : "Label.disabledForeground"));
    }
}
