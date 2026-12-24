package cz.wingit.ui.revert;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingWorker;
import javax.swing.UIManager;

import cz.wingit.core.GitCommandException;
import cz.wingit.core.GitService;
import cz.wingit.core.LocalFailures;
import cz.wingit.core.log.CommitInfo;
import cz.wingit.core.merge.MergeState;
import cz.wingit.core.merge.RevertCheck;
import cz.wingit.core.merge.RevertResult;
import cz.wingit.core.remote.RemoteFailures;
import cz.wingit.ui.Messages;
import cz.wingit.ui.commit.GitUserDialog;
import cz.wingit.ui.common.Dialogs;
import cz.wingit.ui.common.LocalProblems;
import cz.wingit.ui.repositories.RepositoriesPane;

/**
 * "Revert Commit…" for the commit selected in a history: asks, then makes a new commit that undoes it (for a
 * merge commit, what came in by the merge). Nothing is rewritten, so it is safe for pushed commits too. On
 * conflicts the revert waits; the strip above the files continues or aborts it.
 */
public final class RevertAction extends AbstractAction {

    private static final long serialVersionUID = 1L;
    /** Longer commit messages are cut so the question keeps its width. */
    private static final int MESSAGE_LENGTH = 60;

    private final transient GitService git;
    private final transient Supplier<Optional<Path>> repository;
    private final transient Supplier<Optional<CommitInfo>> commit;
    private final Component parent;
    private final transient Runnable afterwards;
    private boolean busy;

    /**
     * @param repository the repository whose history it is
     * @param commit     the selected commit
     * @param afterwards runs on the EDT after a revert, e.g. to refresh the panes
     */
    public RevertAction(GitService git, Supplier<Optional<Path>> repository, Supplier<Optional<CommitInfo>> commit,
                        Component parent, Runnable afterwards) {
        super(Messages.get("history.menu.revert"));
        this.git = git;
        this.repository = repository;
        this.commit = commit;
        this.parent = parent;
        this.afterwards = afterwards;
    }

    /** For the history of the main window: enabled while a repository is open. */
    public static RevertAction forMainWindow(GitService git, RepositoriesPane pane,
                                             Supplier<Optional<CommitInfo>> commit, Component parent,
                                             Runnable afterwards) {
        RevertAction action = new RevertAction(git, pane::openedRepository, commit, parent, afterwards);
        action.setEnabled(pane.openedRepository().isPresent());
        pane.addOpenListener(opened -> action.setEnabled(opened.isPresent()));
        return action;
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        Optional<Path> opened = repository.get();
        Optional<CommitInfo> selected = commit.get();
        if (busy || opened.isEmpty() || selected.isEmpty()) {
            return;
        }
        Path repo = opened.get();
        CommitInfo target = selected.get();
        busy = true;
        new SwingWorker<RevertCheck, Void>() {
            @Override
            protected RevertCheck doInBackground() {
                return git.revertCheck(repo, target.id());
            }

            @Override
            protected void done() {
                busy = false;
                RevertCheck check;
                try {
                    check = get();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (ExecutionException ex) {
                    Dialogs.showError(parent, Messages.get("revert.error.title"), ex);
                    return;
                }
                String title = Messages.get("revert.title");
                switch (check.state()) {
                    case NOT_IN_BRANCH:
                        Dialogs.showInfo(parent, title, Messages.format("revert.notInBranch", target.shortId()));
                        return;
                    case OPERATION_IN_PROGRESS:
                        Dialogs.showInfo(parent, title, Messages.get("revert.inProgress"));
                        return;
                    default:
                        ask(target, check.merge())
                                .ifPresent(commitNow -> revert(repo, target, check.merge(), commitNow));
                }
            }
        }.execute();
    }

    /** The question; returns whether to commit right away, unless cancelled. */
    private Optional<Boolean> ask(CommitInfo target, boolean merge) {
        JCheckBox commitNow = new JCheckBox(Messages.get("revert.commitNow"), true);
        JTextArea commitNowText = Dialogs.wrapped(Messages.get("revert.commitNow.description"));
        commitNowText.setForeground(UIManager.getColor("Label.disabledForeground"));
        JPanel option = new JPanel(new BorderLayout(0, 2));
        option.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        option.add(commitNow, BorderLayout.NORTH);
        option.add(commitNowText, BorderLayout.CENTER);
        JPanel message = new JPanel(new BorderLayout());
        message.add(Dialogs.wrapped(question(target, merge)), BorderLayout.CENTER);
        message.add(option, BorderLayout.SOUTH);
        String proceed = Messages.get("revert.proceed");
        int answer = Dialogs.showOptionDialog(parent, message, Messages.get("revert.title"),
                JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null,
                new Object[] {proceed, Messages.get("revert.cancel")}, proceed);
        return answer == 0 ? Optional.of(commitNow.isSelected()) : Optional.empty();
    }

    /** What the question says about {@code target}. */
    static String question(CommitInfo target, boolean merge) {
        StringBuilder text = new StringBuilder(Messages.format("revert.question", target.shortId(), subject(target)));
        if (merge) {
            text.append("\n\n").append(Messages.get("revert.merge"));
        }
        text.append("\n\n").append(Messages.get("revert.safe"));
        return text.toString();
    }

    /** First line of the commit message, cut to fit a question. */
    public static String subject(CommitInfo commit) {
        String message = commit.message().strip();
        int line = message.indexOf('\n');
        if (line >= 0) {
            message = message.substring(0, line).strip();
        }
        return message.length() > MESSAGE_LENGTH
                ? message.substring(0, MESSAGE_LENGTH - 1).stripTrailing() + "…" : message;
    }

    private void revert(Path repo, CommitInfo target, boolean merge, boolean commitNow) {
        busy = true;
        new SwingWorker<RevertResult, Void>() {
            @Override
            protected RevertResult doInBackground() {
                return git.revert(repo, target.id(), merge, commitNow);
            }

            @Override
            protected void done() {
                busy = false;
                try {
                    RevertResult result = get();
                    afterwards.run();
                    if (!result.conflicts().isEmpty()) {
                        showConflicts(repo, target, result.conflicts());
                    }
                    if (!result.busyFiles().isEmpty()) {
                        LocalProblems.offerBusyFiles(parent, git, repo, result.busyFiles(), afterwards);
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    refused(repo, target, merge, commitNow, ex.getCause() != null ? ex.getCause() : ex);
                }
            }
        }.execute();
    }

    private void refused(Path repo, CommitInfo target, boolean merge, boolean commitNow, Throwable error) {
        if (error instanceof GitCommandException g) {
            boolean inWay = RemoteFailures.find(g.stderr())
                    .filter(f -> f.kind() == RemoteFailures.Kind.LOCAL_CHANGES_IN_WAY
                            || f.kind() == RemoteFailures.Kind.UNTRACKED_IN_WAY)
                    .isPresent();
            if (inWay) {
                Dialogs.showWarning(parent, Messages.get("revert.error.title"),
                        Dialogs.withGitOutput(Messages.get("revert.localChanges"), g.stderr()));
                return;
            }
            boolean noUser = LocalFailures.find(g.stderr())
                    .filter(f -> f.kind() == LocalFailures.Kind.IDENTITY_MISSING).isPresent();
            if (noUser) {
                // the revert commit needs a Git user: asked once, then the revert runs again
                if (GitUserDialog.askAndSave(parent, git, repo)) {
                    revert(repo, target, merge, commitNow);
                }
                return;
            }
        }
        Dialogs.showError(parent, Messages.get("revert.error.title"), error);
        afterwards.run();
    }

    private void showConflicts(Path repo, CommitInfo target, List<String> conflicts) {
        String later = Messages.get("revert.conflicts.later");
        String abort = Messages.get("revert.conflicts.abort");
        int choice = Dialogs.showOptionDialog(parent,
                Messages.format("revert.conflicts.message", target.shortId(), conflicts.size(),
                        Dialogs.pathList(conflicts)),
                Messages.get("revert.conflicts.title"), JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE,
                null, new Object[] {later, abort}, later);
        if (choice != 1) {
            return;
        }
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                git.abortOperation(repo, MergeState.Kind.REVERT);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    Dialogs.showError(parent, Messages.get("revert.error.title"), ex);
                }
                afterwards.run();
            }
        }.execute();
    }
}
