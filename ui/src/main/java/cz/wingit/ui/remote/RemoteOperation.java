package cz.wingit.ui.remote;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

import com.formdev.flatlaf.util.UIScale;

import cz.wingit.core.GitAuthenticationException;
import cz.wingit.core.GitCancelledException;
import cz.wingit.core.GitService;
import cz.wingit.core.refs.LocalBranch;
import cz.wingit.core.remote.Credentials;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Dialogs;

/**
 * Runs a remote operation (push, pull, deleting a branch on the server, ...) with a modal progress dialog. When the remote asks for credentials that
 * Git cannot supply (no credential manager, rejected or expired credentials), the user is asked
 * to sign in and the operation is retried with what they entered.
 */
public final class RemoteOperation {

    /** The supported remote operations. */
    public enum Kind {
        FETCH("remote.fetch"),
        PUSH("remote.push"),
        PULL("remote.pull");

        private final String key;

        Kind(String key) {
            this.key = key;
        }

        String title() {
            return Messages.get(key + ".title");
        }

        String errorTitle() {
            return Messages.get(key + ".error.title");
        }
    }

    /** One attempt of a remote operation; called on a worker thread. */
    @FunctionalInterface
    public interface Call {
        /**
         * @param credentials entered by the user, or {@code null} for saved ones
         * @param progress    receives Git progress lines
         */
        void run(Credentials credentials, Consumer<String> progress);
    }

    private static final Pattern PERCENT = Pattern.compile("(\\d{1,3})%");

    /**
     * Held while Git talks to a server, so a background fetch and an operation the user started never
     * run at the same time (both would update the same refs); whoever comes second waits.
     */
    private static final Lock NETWORK = new ReentrantLock();

    /** Opens the Repository Settings of a repository over the given window; {@code null} until installed. */
    private static volatile BiConsumer<Component, Path> repositorySettingsOpener;

    private final GitService git;
    private final Component parent;

    public RemoteOperation(GitService git, Component parent) {
        this.git = git;
        this.parent = parent;
    }

    /** What "Enter the server address" opens when a repository has no remote: its Repository Settings. */
    public static void setRepositorySettingsOpener(BiConsumer<Component, Path> opener) {
        repositorySettingsOpener = opener;
    }

    /** The opener installed by {@link #setRepositorySettingsOpener}, or {@code null}. */
    static BiConsumer<Component, Path> repositorySettingsOpener() {
        return repositorySettingsOpener;
    }

    /**
     * Runs {@code kind} on {@code workTree}; returns once it finished, failed (error shown) or was
     * cancelled. Call on the EDT.
     *
     * @return {@code true} if the operation succeeded
     */
    public boolean run(Kind kind, Path workTree) {
        return run(kind, workTree, null);
    }

    /**
     * {@link #run(Kind, Path)} for a pull that rebases ({@code true}) or merges ({@code false}) whatever is
     * configured; {@code null} as configured.
     */
    public boolean runPull(Path workTree, Boolean rebase) {
        return run(Kind.PULL, workTree, rebase);
    }

    private boolean run(Kind kind, Path workTree, Boolean rebase) {
        if (kind != Kind.FETCH) {
            // a push would quietly create the branch deleted on the server again, a pull fails cryptically
            Optional<LocalBranch> gone = RemoteProblems.goneCurrentBranch(git, workTree);
            if (gone.isPresent()) {
                return new RemoteProblems(this, git, parent, workTree, rebase).offerGone(kind, gone.get());
            }
        }
        return runChecked(kind, workTree, rebase);
    }

    /** Push of the current branch to its upstream deleted on the server, which creates it there again. */
    boolean runPushAgain(Path workTree) {
        return runChecked(Kind.PUSH, workTree, null);
    }

    private boolean runChecked(Kind kind, Path workTree, Boolean rebase) {
        boolean[] changed = {true};
        Attempt attempt = attempt(kind.title(), workTree, (credentials, progress) -> {
            switch (kind) {
                case FETCH:
                    git.fetch(workTree, credentials, progress);
                    break;
                case PUSH:
                    changed[0] = git.push(workTree, credentials, progress);
                    break;
                default:
                    changed[0] = git.pull(workTree, credentials, progress, rebase);
                    break;
            }
        });
        if (attempt.error() != null) {
            // explained, and where one click fixes it (pull first, put changes aside, ...) offered
            return new RemoteProblems(this, git, parent, workTree, rebase).handle(kind, attempt.error());
        }
        if (attempt.succeeded() && !changed[0] && kind != Kind.FETCH) {
            Dialogs.showInfo(parent, kind.title(),
                    Messages.get(kind == Kind.PUSH ? "remote.push.nothing" : "remote.pull.nothing"));
        }
        return attempt.succeeded();
    }

    /**
     * Force push of the current branch ({@link GitService#forcePush}); a refusal is explained like a push
     * error. Call on the EDT.
     *
     * @return {@code true} if it succeeded
     */
    boolean runForcePush(Path workTree) {
        boolean[] changed = {true};
        Attempt attempt = attempt(Messages.get("remote.forcePush.title"), workTree,
                (credentials, progress) -> changed[0] = git.forcePush(workTree, credentials, progress));
        if (attempt.error() != null) {
            return new RemoteProblems(this, git, parent, workTree, null).handle(Kind.PUSH, attempt.error());
        }
        if (attempt.succeeded() && !changed[0]) {
            Dialogs.showInfo(parent, Messages.get("remote.forcePush.title"), Messages.get("remote.push.nothing"));
        }
        return attempt.succeeded();
    }

    /**
     * Runs {@code call} with progress, sign-in and retry; shows errors titled {@code errorTitle}.
     * Call on the EDT.
     *
     * @return {@code true} if the operation succeeded
     */
    public boolean run(String title, String errorTitle, Path workTree, Call call) {
        Attempt attempt = attempt(title, workTree, call);
        if (attempt.error() != null) {
            Dialogs.showError(parent, errorTitle, attempt.error());
        }
        return attempt.succeeded();
    }

    /**
     * How {@link #attempt} ended.
     *
     * @param error why it failed; {@code null} if it succeeded or the user cancelled
     */
    record Attempt(boolean succeeded, Throwable error) {
    }

    /** Runs {@code call} with progress, sign-in and retry, like {@link #run}, but leaves its error to the caller. */
    Attempt attempt(String title, Path workTree, Call call) {
        Credentials credentials = null;
        boolean remember = false;
        String url = null;
        while (true) {
            Outcome outcome = runOnce(title, workTree, call, credentials, remember, url);
            if (outcome.authFailure() != null) {
                url = outcome.authFailure().url();
                String username = credentials != null ? credentials.username() : LoginDialog.usernameFromUrl(url);
                Optional<LoginDialog.Result> entered = LoginDialog.show(parent, url, username, credentials != null);
                if (entered.isEmpty()) {
                    return new Attempt(false, null);
                }
                credentials = entered.get().credentials();
                remember = entered.get().remember();
                continue;
            }
            if (outcome.succeeded() && outcome.storeError() != null) {
                Dialogs.showError(parent, Messages.get("remote.store.error.title"),
                        Messages.format("remote.store.error.message", Dialogs.describe(outcome.storeError())));
            }
            return new Attempt(outcome.succeeded(), outcome.error());
        }
    }

    /** The lock held during network operations (see {@link #NETWORK}). */
    static Lock networkLock() {
        return NETWORK;
    }

    /** @param storeError why remembering the credentials failed (the operation itself may have worked) */
    private record Outcome(boolean succeeded, GitAuthenticationException authFailure, Throwable error,
                           Throwable storeError) {

        Outcome(boolean succeeded, GitAuthenticationException authFailure, Throwable error) {
            this(succeeded, authFailure, error, null);
        }

        Outcome withStoreError(Throwable newStoreError) {
            return new Outcome(succeeded, authFailure, error, newStoreError);
        }
    }

    private Outcome runOnce(String title, Path workTree, Call call, Credentials credentials, boolean remember,
                            String url) {
        ProgressDialog dialog = new ProgressDialog(SwingUtilities.getWindowAncestor(parent), title);
        Outcome[] outcome = {new Outcome(false, null, null)};
        Throwable[] storeError = {null};
        SwingWorker<Void, String> worker = new SwingWorker<>() {
            @Override
            protected Void doInBackground() {
                Consumer<String> progress = this::publish;
                try {
                    NETWORK.lockInterruptibly();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new GitCancelledException();
                }
                try {
                    call.run(credentials, progress);
                } finally {
                    NETWORK.unlock();
                }
                if (credentials != null && remember && url != null) {
                    try {
                        git.storeCredentials(workTree, url, credentials);
                    } catch (RuntimeException e) {
                        storeError[0] = e; // the operation itself succeeded; reported afterwards
                    }
                }
                return null;
            }

            @Override
            protected void process(List<String> lines) {
                dialog.showProgress(lines.get(lines.size() - 1));
            }

            @Override
            protected void done() {
                outcome[0] = outcome(this).withStoreError(storeError[0]);
                dialog.dispose();
            }
        };
        dialog.onCancel(() -> worker.cancel(true));
        worker.execute();
        dialog.setVisible(true); // returns when done() disposes it
        return outcome[0];
    }

    private static Outcome outcome(SwingWorker<Void, String> worker) {
        try {
            worker.get();
            return new Outcome(true, null, null);
        } catch (CancellationException e) {
            return new Outcome(false, null, null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Outcome(false, null, null);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            if (cause instanceof GitAuthenticationException auth) {
                return new Outcome(false, auth, null);
            }
            if (cause instanceof GitCancelledException) {
                return new Outcome(false, null, null);
            }
            return new Outcome(false, null, cause);
        }
    }

    /** Indeterminate progress with the latest Git output line and a Cancel button. */
    private static final class ProgressDialog extends JDialog {

        private static final long serialVersionUID = 1L;

        private final JProgressBar bar = new JProgressBar(0, 100);
        private final JLabel line = new JLabel(Messages.get("remote.progress.starting"));
        private final JButton cancel = new JButton(Messages.get("remote.cancel"));
        private transient Runnable cancelAction = () -> { };

        ProgressDialog(Window owner, String title) {
            super(owner, title, ModalityType.APPLICATION_MODAL);
            bar.setIndeterminate(true);
            line.setPreferredSize(new Dimension(UIScale.scale(420), line.getPreferredSize().height));

            JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
            buttons.add(cancel);
            JPanel root = new JPanel(new BorderLayout(0, 8));
            root.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
            root.add(line, BorderLayout.NORTH);
            root.add(bar, BorderLayout.CENTER);
            root.add(buttons, BorderLayout.SOUTH);
            setContentPane(root);

            cancel.addActionListener(e -> cancel());
            getRootPane().registerKeyboardAction(e -> cancel(),
                    KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
            setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
            addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosing(WindowEvent e) {
                    cancel();
                }
            });
            pack();
            setResizable(false);
            setLocationRelativeTo(owner);
        }

        void onCancel(Runnable action) {
            cancelAction = action;
        }

        /** The worker is interrupted, which kills Git; done() then closes the dialog. */
        private void cancel() {
            cancel.setEnabled(false);
            cancelAction.run();
        }

        void showProgress(String text) {
            line.setText(text);
            Matcher m = PERCENT.matcher(text);
            if (m.find()) {
                bar.setIndeterminate(false);
                bar.setValue(Math.min(100, Integer.parseInt(m.group(1))));
            } else {
                bar.setIndeterminate(true);
            }
        }
    }
}
