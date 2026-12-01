package cz.wingit.ui.remote;

import java.awt.Component;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import javax.swing.JOptionPane;
import javax.swing.SwingWorker;

import cz.wingit.core.GitCommandException;
import cz.wingit.core.GitMergeConflictException;
import cz.wingit.core.GitRemoteSetupException;
import cz.wingit.core.GitService;
import cz.wingit.core.refs.StashedPull;
import cz.wingit.core.remote.RemoteFailures;
import cz.wingit.core.remote.RemoteFailures.RemoteFailure;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Dialogs;

/**
 * Explains why a push or pull failed in plain words and, where one step fixes it, offers that step:
 * pull before pushing again, put local changes aside for the pull, push a branch that is not on the
 * server yet, abort a pull that stopped with conflicts. Anything else is shown as a usual error.
 */
final class RemoteProblems {

    private final RemoteOperation operation;
    private final GitService git;
    private final Component parent;
    private final Path workTree;
    /** How the failed pull was to join the commits ({@link GitService#pull}); null as configured. */
    private final Boolean rebase;

    RemoteProblems(RemoteOperation operation, GitService git, Component parent, Path workTree, Boolean rebase) {
        this.rebase = rebase;
        this.operation = operation;
        this.git = git;
        this.parent = parent;
        this.workTree = workTree;
    }

    /**
     * Explains {@code error} of {@code kind} and runs what the user chooses. Call on the EDT.
     *
     * @return {@code true} if the operation finally succeeded (e.g. pushed after pulling)
     */
    boolean handle(RemoteOperation.Kind kind, Throwable error) {
        if (error instanceof GitRemoteSetupException setup
                && setup.problem() == GitRemoteSetupException.Problem.NO_UPSTREAM && kind == RemoteOperation.Kind.PULL) {
            return offerPush(setup.branch());
        }
        if (error instanceof GitMergeConflictException conflict) {
            showPullConflicts(conflict.conflicts(), conflict.rebase(), false);
            return false;
        }
        Optional<RemoteFailure> failure = error instanceof GitCommandException g
                ? RemoteFailures.find(g.stderr()) : Optional.empty();
        if (failure.isPresent()) {
            RemoteFailure f = failure.get();
            switch (f.kind()) {
                case PUSH_BEHIND:
                    if (kind == RemoteOperation.Kind.PUSH) {
                        return offerPullThenPush();
                    }
                    break;
                case PUSH_REFUSED_BY_SERVER:
                    Dialogs.showError(parent, kind.errorTitle(), withGitOutput(
                            Messages.format("remote.problem.refused", f.reason() != null ? f.reason() : "?"),
                            (GitCommandException) error));
                    return false;
                case LOCAL_CHANGES_IN_WAY:
                case UNTRACKED_IN_WAY:
                    if (kind == RemoteOperation.Kind.PULL) {
                        return offerStashedPull(f);
                    }
                    break;
                case UNFINISHED_MERGE:
                    Dialogs.showError(parent, kind.errorTitle(), withGitOutput(
                            Messages.get("remote.problem.unfinishedMerge"), (GitCommandException) error));
                    return false;
                default:
                    break;
            }
        }
        Dialogs.showError(parent, kind.errorTitle(), error);
        return false;
    }

    /** The explanation followed by Git's own output, for those who want the details. */
    static String withGitOutput(String explanation, GitCommandException error) {
        return explanation + "\n\n" + Messages.get("ssh.problem.gitOutput") + "\n" + error.stderr().strip();
    }

    /** Push refused because the server has new commits: pull them, then push again. */
    private boolean offerPullThenPush() {
        String proceed = Messages.get("remote.problem.behind.proceed");
        String close = Messages.get("remote.problem.close");
        if (choose(RemoteOperation.Kind.PUSH.errorTitle(), Messages.get("remote.problem.behind"),
                JOptionPane.WARNING_MESSAGE, proceed, close) != 0) {
            return false;
        }
        return operation.run(RemoteOperation.Kind.PULL, workTree)
                && operation.run(RemoteOperation.Kind.PUSH, workTree);
    }

    /** Pull without upstream: the branch is not on the server yet, so push it (which links them). */
    private boolean offerPush(String branch) {
        String proceed = Messages.get("remote.problem.noUpstream.proceed");
        String close = Messages.get("remote.problem.close");
        if (choose(RemoteOperation.Kind.PULL.title(), Messages.format("remote.problem.noUpstream", branch),
                JOptionPane.INFORMATION_MESSAGE, proceed, close) != 0) {
            return false;
        }
        return operation.run(RemoteOperation.Kind.PUSH, workTree);
    }

    /** Pull refused because of local changes: stash them, pull, bring them back. */
    private boolean offerStashedPull(RemoteFailure failure) {
        boolean untracked = failure.kind() == RemoteFailures.Kind.UNTRACKED_IN_WAY;
        String reason = Messages.get(untracked ? "remote.problem.untracked" : "remote.problem.localChanges");
        String files = failure.files().isEmpty() ? "" : "\n\n" + Dialogs.pathList(failure.files());
        String message = reason + files + "\n\n" + Messages.get("remote.problem.stash.offer");
        String proceed = Messages.get("remote.problem.stash.proceed");
        String close = Messages.get("remote.problem.close");
        if (choose(RemoteOperation.Kind.PULL.errorTitle(), message, JOptionPane.WARNING_MESSAGE, proceed, close) != 0) {
            return false;
        }
        StashedPull[] result = {null};
        RemoteOperation.Attempt attempt = operation.attempt(RemoteOperation.Kind.PULL.title(), workTree,
                (credentials, progress) -> result[0] = git.pullWithStash(workTree, credentials, progress, untracked,
                        rebase));
        if (attempt.error() != null) {
            return handle(RemoteOperation.Kind.PULL, attempt.error());
        }
        if (!attempt.succeeded() || result[0] == null) {
            return false;
        }
        String title = RemoteOperation.Kind.PULL.title();
        switch (result[0].outcome()) {
            case RESTORE_CONFLICTS:
                Dialogs.showWarning(parent, title, Messages.format("remote.problem.stash.conflicts",
                        result[0].conflicts().size(), Dialogs.pathList(result[0].conflicts()),
                        StashedPull.STASH_MESSAGE));
                return true;
            case STASH_KEPT:
                Dialogs.showWarning(parent, title,
                        Messages.format("remote.problem.stash.kept", StashedPull.STASH_MESSAGE));
                return true;
            case PULL_CONFLICTS:
                showPullConflicts(result[0].conflicts(), result[0].rebase(), true);
                return false;
            default:
                return true;
        }
    }

    /**
     * The pull stopped with conflicts: say where, and offer to abort a merge (a rebase is aborted
     * outside WinGit for now).
     *
     * @param stashed the user's own changes are waiting in the stash
     */
    private void showPullConflicts(List<String> conflicts, boolean rebase, boolean stashed) {
        String message = Messages.format(rebase ? "remote.problem.conflicts.rebase" : "remote.problem.conflicts",
                conflicts.size(), Dialogs.pathList(conflicts));
        if (stashed) {
            message += "\n\n" + Messages.format("remote.problem.conflicts.stashed", StashedPull.STASH_MESSAGE);
        }
        String title = Messages.get("remote.problem.conflicts.title");
        if (rebase) {
            Dialogs.showWarning(parent, title, message);
            return;
        }
        String later = Messages.get("merge.conflicts.later");
        String abortNow = Messages.get("merge.conflicts.abort");
        if (choose(title, message, JOptionPane.WARNING_MESSAGE, later, abortNow) == 1) {
            abortMerge();
        }
    }

    private void abortMerge() {
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                git.abortMerge(workTree);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Dialogs.showError(parent, Messages.get("merge.abort.error.title"), e.getCause());
                }
            }
        }.execute();
    }

    /** Index of the chosen option, the first one being the default; -1 if the dialog was closed. */
    private int choose(String title, String message, int type, String... options) {
        return JOptionPane.showOptionDialog(parent, message, title, JOptionPane.DEFAULT_OPTION, type, null,
                options, options[0]);
    }
}
