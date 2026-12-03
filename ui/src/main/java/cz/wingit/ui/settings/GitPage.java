package cz.wingit.ui.settings;

import java.awt.Insets;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JTextField;
import javax.swing.SwingWorker;

import com.formdev.flatlaf.FlatClientProperties;

import cz.wingit.core.GitIdentity;
import cz.wingit.core.GitService;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.SystemShell;

/**
 * Settings page "Git": the Git program and, on Windows, Git in WSL (applied at once), and the user and the pull mode of the global Git
 * configuration, read and written with Git in the background.
 */
final class GitPage implements SettingsPage {

    private final transient GitService git;
    private final GitExecutableField gitExecutableField;
    /** {@code null} on other systems than Windows. */
    private final WslGitBox wslGitBox;
    private final JTextField nameField = new JTextField();
    private final JTextField emailField = new JTextField();
    /** How pulls join the commits: 0 merge, 1 rebase ({@code pull.rebase} of the global configuration). */
    private final JComboBox<String> pullBox = new JComboBox<>(new String[] {
        Messages.get("settings.pull.merge"), Messages.get("settings.pull.rebase")});
    /** The global Git user as read; {@code null} until read or if it could not be read (then not editable). */
    private GitIdentity readIdentity;
    /** {@code pull.rebase} as read ({@code false} if not set); {@code null} until read or if it cannot be read. */
    private Boolean readPullRebase;
    private final SettingsForm form = new SettingsForm();

    /** @param onStateChange runs when the check of the chosen Git program changes {@link #acceptable()} */
    GitPage(Preferences saved, GitService git, Runnable onStateChange) {
        this.git = git;
        this.gitExecutableField = new GitExecutableField(git, onStateChange);
        gitExecutableField.setExecutable(saved.gitExecutable());
        wslGitBox = SystemShell.isWindows() ? new WslGitBox(git, saved.wslGit()) : null;
        readIdentity();
        readPullMode();

        form.section(Messages.get("settings.gitExe.header"))
                .row("settings.gitExe.path", gitExecutableField)
                .underField(gitExecutableField.statusLabel())
                .note("settings.gitExe.note");
        if (wslGitBox != null) {
            form.wide(wslGitBox.checkBox(), new Insets(10, 0, 0, 0))
                    .wide(wslGitBox.statusLabel(), new Insets(2, 0, 0, 0))
                    .note("settings.wsl.note")
                    .note("settings.wsl.config");
        }
        form.section(Messages.get("settings.git.header"))
                .row("settings.git.name", nameField)
                .row("settings.git.email", emailField)
                .note("settings.git.note")
                .section(Messages.get("settings.pull.header"))
                .row("settings.pull.mode", pullBox)
                .note("settings.pull.note")
                .note("settings.pull.autostash")
                .end();
    }

    @Override
    public String title() {
        return Messages.get("settings.page.git");
    }

    @Override
    public JComponent content() {
        return form;
    }

    @Override
    public boolean acceptable() {
        return gitExecutableField.acceptable();
    }

    @Override
    public Preferences applyTo(Preferences chosen) {
        Preferences withGit = chosen.withGitExecutable(gitExecutableField.executable());
        return wslGitBox == null ? withGit : withGit.withWslGit(wslGitBox.selected());
    }

    @Override
    public Optional<Runnable> backgroundWrite() {
        boolean writeIdentity = identityChanged();
        boolean writePull = pullModeChanged();
        if (!writeIdentity && !writePull) {
            return Optional.empty();
        }
        String name = nameField.getText();
        String email = emailField.getText();
        boolean rebase = pullBox.getSelectedIndex() == 1;
        return Optional.of(() -> {
            if (writeIdentity) {
                git.setGlobalIdentity(name, email);
            }
            if (writePull) {
                git.setGlobalPullRebase(rebase);
            }
        });
    }

    /** Git is run in the background; the fields say "reading…" until then. */
    private void readIdentity() {
        for (JTextField field : new JTextField[] {nameField, emailField}) {
            field.setEditable(false);
            field.setColumns(26);
            field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, Messages.get("settings.git.loading"));
        }
        new SwingWorker<GitIdentity, Void>() {
            @Override
            protected GitIdentity doInBackground() {
                return git.globalIdentity();
            }

            @Override
            protected void done() {
                try {
                    showIdentity(get(), Messages.get("settings.git.notSet"));
                    readIdentity = get();
                    nameField.setEditable(true);
                    emailField.setEditable(true);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    showIdentity(GitIdentity.NONE, Messages.get("settings.git.error"));
                }
            }
        }.execute();
    }

    /** The choice is disabled until {@code pull.rebase} has been read (and stays so if it cannot be). */
    private void readPullMode() {
        pullBox.setEnabled(false);
        new SwingWorker<Optional<Boolean>, Void>() {
            @Override
            protected Optional<Boolean> doInBackground() {
                return git.globalPullRebase();
            }

            @Override
            protected void done() {
                try {
                    readPullRebase = get().orElse(false);
                    pullBox.setSelectedIndex(readPullRebase ? 1 : 0);
                    pullBox.setEnabled(true);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    // stays disabled
                }
            }
        }.execute();
    }

    /** {@code true} if the pull mode was read and the user chose the other one. */
    boolean pullModeChanged() {
        return readPullRebase != null && readPullRebase != (pullBox.getSelectedIndex() == 1);
    }

    /** {@code true} if the Git user was read and the user changed it in the fields. */
    boolean identityChanged() {
        return readIdentity != null && (!nameField.getText().strip().equals(readIdentity.name())
                || !emailField.getText().strip().equals(readIdentity.email()));
    }

    void showIdentity(GitIdentity global, String placeholder) {
        fill(nameField, global.name(), placeholder);
        fill(emailField, global.email(), placeholder);
    }

    private static void fill(JTextField field, String value, String placeholder) {
        field.setText(value);
        field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, placeholder);
        field.setCaretPosition(0);
    }

    // For tests.
    WslGitBox wslGitBox() {
        return wslGitBox;
    }

    GitExecutableField gitExecutableField() {
        return gitExecutableField;
    }

    JComboBox<String> pullBox() {
        return pullBox;
    }

    JTextField nameField() {
        return nameField;
    }

    JTextField emailField() {
        return emailField;
    }
}
