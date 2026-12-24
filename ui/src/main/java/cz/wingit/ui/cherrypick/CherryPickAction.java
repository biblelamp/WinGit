package cz.wingit.ui.cherrypick;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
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
import cz.wingit.core.merge.CherryPickCheck;
import cz.wingit.core.merge.CherryPickResult;
import cz.wingit.core.merge.MergeState;
import cz.wingit.core.refs.RepositoryRefs;
import cz.wingit.core.remote.RemoteFailures;
import cz.wingit.ui.Messages;
import cz.wingit.ui.branches.BranchesPane;
import cz.wingit.ui.branches.MergeAction;
import cz.wingit.ui.commit.GitUserDialog;
import cz.wingit.ui.common.Dialogs;
import cz.wingit.ui.common.LocalProblems;
import cz.wingit.ui.repositories.RepositoriesPane;
import cz.wingit.ui.revert.RevertAction;

/**
 * "Cherry-Pick to Current Branch…" for the commit selected in a history (asks first), or Branch →
 * "Cherry-Pick…" (the commit is chosen in {@link CherryPickDialog}): makes a new commit with the
 * same changes, author and message on the checked-out branch, without merging the rest of the other branch. On conflicts (or when only preparing the changes) the cherry-pick waits; the strip above the
 * files continues or aborts it.
 */
public final class CherryPickAction extends AbstractAction {

    private static final long serialVersionUID = 1L;

    private final transient GitService git;
    private final transient Supplier<Optional<Path>> repository;
    private final transient Supplier<Optional<CommitInfo>> commit;
    private final Component parent;
    private final transient Runnable afterwards;
    /** Not {@code null}: Branch → Cherry-Pick, the commit is chosen in a dialog; this gives the preselected branch. */
    private final transient Supplier<Optional<String>> dialogBranch;
    private boolean busy;

    /**
     * @param repository the repository whose history it is
     * @param commit     the selected commit
     * @param afterwards runs on the EDT after a cherry-pick, e.g. to refresh the panes
     */
    public CherryPickAction(GitService git, Supplier<Optional<Path>> repository,
                            Supplier<Optional<CommitInfo>> commit, Component parent, Runnable afterwards) {
        this("history.menu.cherryPick", git, repository, commit, parent, afterwards, null);
    }

    private CherryPickAction(String name, GitService git, Supplier<Optional<Path>> repository,
                             Supplier<Optional<CommitInfo>> commit, Component parent, Runnable afterwards,
                             Supplier<Optional<String>> dialogBranch) {
        super(Messages.get(name));
        this.git = git;
        this.repository = repository;
        this.commit = commit;
        this.parent = parent;
        this.afterwards = afterwards;
        this.dialogBranch = dialogBranch;
    }

    /**
     * Branch → Cherry-Pick: the branch and its commit are chosen in a dialog; the branch selected in
     * {@code branches} comes first. Enabled while a repository is open.
     */
    public static CherryPickAction fromBranch(GitService git, RepositoriesPane pane, BranchesPane branches,
                                              Component parent, Runnable afterwards) {
        CherryPickAction action = new CherryPickAction("menu.branch.cherryPick", git, pane::openedRepository,
                Optional::empty, parent, afterwards, () -> MergeAction.preselected(branches));
        action.setEnabled(pane.openedRepository().isPresent());
        pane.addOpenListener(opened -> action.setEnabled(opened.isPresent()));
        return action;
    }

    /** For the history of the main window: enabled while a repository is open. */
    public static CherryPickAction forMainWindow(GitService git, RepositoriesPane pane,
                                                 Supplier<Optional<CommitInfo>> commit, Component parent,
                                                 Runnable afterwards) {
        CherryPickAction action = new CherryPickAction(git, pane::openedRepository, commit, parent, afterwards);
        action.setEnabled(pane.openedRepository().isPresent());
        pane.addOpenListener(opened -> action.setEnabled(opened.isPresent()));
        return action;
    }

    /** What the dialog needs, read in the background; {@code obstacle} set: why nothing can be copied now. */
    private record Prepared(String obstacle, String current, List<String> branches, Set<String> remote) {
    }

    /** Branch → Cherry-Pick: checks what is in the way, then lets the user choose a commit. */
    private void chooseInDialog(Path repo) {
        String preselected = dialogBranch.get().orElse(null);
        busy = true;
        new SwingWorker<Prepared, Void>() {
            @Override
            protected Prepared doInBackground() {
                if (git.mergeState(repo).isPresent() || git.mergeInProgress(repo)) {
                    return new Prepared(Messages.get("cherryPick.inProgress"), null, List.of(), Set.of());
                }
                if (git.status(repo).changes().stream().anyMatch(c -> c.staged() != null)) {
                    return new Prepared(Messages.get("cherryPick.staged"), null, List.of(), Set.of());
                }
                RepositoryRefs refs = git.refs(repo);
                List<String> branches = MergeAction.candidates(refs);
                return new Prepared(branches.isEmpty() ? Messages.get("cherryPick.dialog.noBranches") : null,
                        MergeAction.currentName(refs), branches, MergeAction.remoteCandidates(refs));
            }

            @Override
            protected void done() {
                busy = false;
                Prepared prepared;
                try {
                    prepared = get();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (ExecutionException ex) {
                    Dialogs.showError(parent, Messages.get("cherryPick.error.title"), ex);
                    return;
                }
                if (!repository.get().equals(Optional.of(repo))) {
                    return; // another repository was opened meanwhile
                }
                if (prepared.obstacle() != null) {
                    Dialogs.showInfo(parent, Messages.get("cherryPick.title"), prepared.obstacle());
                    return;
                }
                CherryPickDialog.show(parent, prepared.current(), prepared.branches(), prepared.remote(), preselected,
                                ref -> git.cherryPickCandidates(repo, ref, CherryPickDialog.LIMIT),
                                id -> git.commitDetails(repo, id).files(), git::cherryPickCommand)
                        .ifPresent(choice -> cherryPick(repo, choice.commit(), choice.commitNow()));
            }
        }.execute();
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        if (dialogBranch != null) {
            if (!busy) {
                repository.get().ifPresent(this::chooseInDialog);
            }
            return;
        }
        Optional<Path> opened = repository.get();
        Optional<CommitInfo> selected = commit.get();
        if (busy || opened.isEmpty() || selected.isEmpty()) {
            return;
        }
        Path repo = opened.get();
        CommitInfo target = selected.get();
        busy = true;
        new SwingWorker<CherryPickCheck, Void>() {
            @Override
            protected CherryPickCheck doInBackground() {
                return git.cherryPickCheck(repo, target.id());
            }

            @Override
            protected void done() {
                busy = false;
                CherryPickCheck check;
                try {
                    check = get();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (ExecutionException ex) {
                    Dialogs.showError(parent, Messages.get("cherryPick.error.title"), ex);
                    return;
                }
                String obstacle = obstacle(check, target);
                if (obstacle != null) {
                    Dialogs.showInfo(parent, Messages.get("cherryPick.title"), obstacle);
                    return;
                }
                ask(target, check.branch()).ifPresent(commitNow -> cherryPick(repo, target, commitNow));
            }
        }.execute();
    }

    /** The question; returns whether to commit right away, unless cancelled. */
    private Optional<Boolean> ask(CommitInfo target, String branch) {
        JCheckBox commitNow = new JCheckBox(Messages.get("cherryPick.commitNow"), true);
        JTextArea commitNowText = Dialogs.wrapped(Messages.get("cherryPick.commitNow.description"));
        commitNowText.setForeground(UIManager.getColor("Label.disabledForeground"));
        JPanel option = new JPanel(new BorderLayout(0, 2));
        option.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        option.add(commitNow, BorderLayout.NORTH);
        option.add(commitNowText, BorderLayout.CENTER);
        JPanel message = new JPanel(new BorderLayout());
        message.add(Dialogs.wrapped(question(target, branch)), BorderLayout.CENTER);
        message.add(option, BorderLayout.SOUTH);
        String proceed = Messages.get("cherryPick.proceed");
        int answer = Dialogs.showOptionDialog(parent, message, Messages.get("cherryPick.title"),
                JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null,
                new Object[] {proceed, Messages.get("cherryPick.cancel")}, proceed);
        return answer == 0 ? Optional.of(commitNow.isSelected()) : Optional.empty();
    }

    /** What the question says about copying {@code target} to {@code branch} ({@code null}: detached HEAD). */
    static String question(CommitInfo target, String branch) {
        String subject = RevertAction.subject(target);
        String question = branch == null
                ? Messages.format("cherryPick.question.detached", target.shortId(), subject)
                : Messages.format("cherryPick.question", target.shortId(), subject, branch);
        return question + "\n\n" + Messages.get("cherryPick.explain");
    }

    /** Why {@code target} cannot be copied now, or {@code null} if it can. */
    static String obstacle(CherryPickCheck check, CommitInfo target) {
        switch (check.state()) {
            case ALREADY_IN_BRANCH:
                return Messages.format("cherryPick.alreadyInBranch", target.shortId());
            case MERGE_COMMIT:
                return Messages.format("cherryPick.mergeCommit", target.shortId());
            case STAGED_CHANGES:
                return Messages.get("cherryPick.staged");
            case OPERATION_IN_PROGRESS:
                return Messages.get("cherryPick.inProgress");
            default:
                return null;
        }
    }

    private void cherryPick(Path repo, CommitInfo target, boolean commitNow) {
        busy = true;
        new SwingWorker<CherryPickResult, Void>() {
            @Override
            protected CherryPickResult doInBackground() {
                return git.cherryPick(repo, target.id(), commitNow);
            }

            @Override
            protected void done() {
                busy = false;
                try {
                    CherryPickResult result = get();
                    afterwards.run();
                    if (!result.conflicts().isEmpty()) {
                        showConflicts(repo, target, result.conflicts());
                    } else {
                        // said also on success: a history of another branch does not show the new commit
                        Dialogs.showInfo(parent, Messages.get("cherryPick.title"), Messages.format(
                                result.nothingToCopy() ? "cherryPick.nothing"
                                        : commitNow ? "cherryPick.done" : "cherryPick.prepared",
                                target.shortId()));
                    }
                    if (!result.busyFiles().isEmpty()) {
                        LocalProblems.offerBusyFiles(parent, git, repo, result.busyFiles(), afterwards);
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    refused(repo, target, commitNow, ex.getCause() != null ? ex.getCause() : ex);
                }
            }
        }.execute();
    }

    private void refused(Path repo, CommitInfo target, boolean commitNow, Throwable error) {
        if (error instanceof GitCommandException g) {
            boolean inWay = RemoteFailures.find(g.stderr())
                    .filter(f -> f.kind() == RemoteFailures.Kind.LOCAL_CHANGES_IN_WAY
                            || f.kind() == RemoteFailures.Kind.UNTRACKED_IN_WAY)
                    .isPresent();
            if (inWay) {
                Dialogs.showWarning(parent, Messages.get("cherryPick.error.title"),
                        Dialogs.withGitOutput(Messages.get("cherryPick.localChanges"), g.stderr()));
                return;
            }
            boolean noUser = LocalFailures.find(g.stderr())
                    .filter(f -> f.kind() == LocalFailures.Kind.IDENTITY_MISSING).isPresent();
            if (noUser) {
                // the new commit needs a Git user: asked once, then the cherry-pick runs again
                if (GitUserDialog.askAndSave(parent, git, repo)) {
                    cherryPick(repo, target, commitNow);
                }
                return;
            }
        }
        Dialogs.showError(parent, Messages.get("cherryPick.error.title"), error);
        afterwards.run();
    }

    private void showConflicts(Path repo, CommitInfo target, List<String> conflicts) {
        String later = Messages.get("cherryPick.conflicts.later");
        String abort = Messages.get("cherryPick.conflicts.abort");
        int choice = Dialogs.showOptionDialog(parent,
                Messages.format("cherryPick.conflicts.message", target.shortId(), conflicts.size(),
                        Dialogs.pathList(conflicts)),
                Messages.get("cherryPick.conflicts.title"), JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE,
                null, new Object[] {later, abort}, later);
        if (choice != 1) {
            return;
        }
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                git.abortOperation(repo, MergeState.Kind.CHERRY_PICK);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    Dialogs.showError(parent, Messages.get("cherryPick.error.title"), ex);
                }
                afterwards.run();
            }
        }.execute();
    }
}
