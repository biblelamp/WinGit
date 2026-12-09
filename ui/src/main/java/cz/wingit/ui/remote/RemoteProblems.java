package cz.wingit.ui.remote;

import java.awt.Component;
import java.awt.Dimension;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.function.BiConsumer;

import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.SwingWorker;

import com.formdev.flatlaf.util.UIScale;

import cz.wingit.core.GitCommandException;
import cz.wingit.core.GitMergeConflictException;
import cz.wingit.core.GitRemoteSetupException;
import cz.wingit.core.GitService;
import cz.wingit.core.LocalFailures;
import cz.wingit.core.LocalFailures.LocalFailure;
import cz.wingit.core.log.CommitInfo;
import cz.wingit.core.merge.MergePreview;
import cz.wingit.core.refs.LocalBranch;
import cz.wingit.core.refs.StashedPull;
import cz.wingit.core.remote.RemoteFailures;
import cz.wingit.core.remote.RemoteFailures.RemoteFailure;
import cz.wingit.ui.Messages;
import cz.wingit.ui.commit.GitUserDialog;
import cz.wingit.ui.common.Dialogs;
import cz.wingit.ui.common.WillRunLine;
import cz.wingit.ui.common.OffEdt;
import cz.wingit.ui.history.CommitListRenderer;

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
                && setup.problem() == GitRemoteSetupException.Problem.NO_REMOTE) {
            explainNoRemote();
            return false;
        }
        if (error instanceof GitRemoteSetupException setup
                && setup.problem() == GitRemoteSetupException.Problem.NO_UPSTREAM && kind == RemoteOperation.Kind.PULL) {
            return offerPush(setup.branch());
        }
        if (error instanceof GitMergeConflictException conflict) {
            showPullConflicts(conflict.conflicts(), conflict.rebase(), false);
            return false;
        }
        if (kind == RemoteOperation.Kind.PULL && error instanceof GitCommandException g) {
            Optional<LocalFailure> local = LocalFailures.find(g.stderr());
            if (local.isPresent() && local.get().kind() == LocalFailures.Kind.IDENTITY_MISSING) {
                // the merge commit of the pull needs a Git user: asked once, then the pull runs again
                return GitUserDialog.askAndSave(parent, git, workTree) && operation.runPull(workTree, rebase);
            }
            if (local.isPresent() && local.get().kind() == LocalFailures.Kind.UNRELATED_HISTORIES) {
                return offerUnrelatedPull(g);
            }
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
                case FORCE_PUSH_STALE:
                    Dialogs.showWarning(parent, kind.errorTitle(),
                            withGitOutput(Messages.get("remote.problem.forceStale"), (GitCommandException) error));
                    return false;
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
                case UPSTREAM_GONE:
                    if (kind == RemoteOperation.Kind.PULL) {
                        Optional<LocalBranch> current = currentBranch(git, workTree);
                        if (current.isPresent() && current.get().upstream() != null) {
                            return offerGone(kind, current.get());
                        }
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

    /**
     * Push refused because the server has commits that are not here: pull them, then push again; or,
     * after rewriting pushed commits (rebase, amend), replace the server branch (force push).
     */
    private boolean offerPullThenPush() {
        String proceed = Messages.get("remote.problem.behind.proceed");
        String force = Messages.get("remote.problem.behind.force");
        String close = Messages.get("remote.problem.close");
        int choice = choose(RemoteOperation.Kind.PUSH.errorTitle(), Messages.get("remote.problem.behind"),
                JOptionPane.WARNING_MESSAGE, proceed, force, close);
        if (choice == 1) {
            return confirmForcePush() && operation.runForcePush(workTree);
        }
        if (choice != 0) {
            return false;
        }
        return operation.run(RemoteOperation.Kind.PULL, workTree)
                && operation.run(RemoteOperation.Kind.PUSH, workTree);
    }

    /** Most commits listed in the force push warning (all of them, unless there are very many). */
    static final int LOST_LISTED = 1000;
    /** Rows of the commit list shown at once; more scroll. */
    private static final int LOST_ROWS = 8;

    /**
     * Asks before a force push, listing the commits on the server (as of the last fetch) that are not in
     * the local branch and would disappear from the server branch.
     */
    private boolean confirmForcePush() {
        Optional<ServerOnly> serverOnly = readServerOnly();
        Optional<String> command = readForcePushCommand();
        String branch = serverOnly.map(ServerOnly::branch).orElse("?");
        List<Object> message = new ArrayList<>();
        message.add(Messages.format("remote.forcePush.confirm", branch));
        if (serverOnly.isPresent() && serverOnly.get().count() > 0) {
            ServerOnly lost = serverOnly.get();
            message.add(" ");
            message.add(lostCaption(lost.commits().size(), lost.count()));
            message.add(lostList(lost.commits()));
        }
        if (command.isPresent()) {
            message.add(" ");
            message.add(new WillRunLine(List.of(command.get())));
        }
        String proceed = Messages.get("remote.forcePush.proceed");
        String cancel = Messages.get("remote.forcePush.cancel");
        return Dialogs.showOptionDialog(Dialogs.owner(parent), message.toArray(),
                Messages.get("remote.forcePush.title"),
                JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, new Object[] {proceed, cancel},
                cancel) == 0; // the safe answer is the default
    }

    /** Commits only on the server branch: the newest ones and how many there are. */
    record ServerOnly(String branch, List<CommitInfo> commits, int count) {
    }

    /** The force push command, read off the EDT; empty if it cannot be read (the push then says why). */
    private Optional<String> readForcePushCommand() {
        try {
            return Optional.of(OffEdt.call("force-push-command", () -> git.forcePushCommand(workTree)));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    /** Reads {@link ServerOnly} off the EDT, waiting for it without freezing the window. */
    private Optional<ServerOnly> readServerOnly() {
        try {
            return OffEdt.call("force-push-check", () -> serverOnly(git, workTree));
        } catch (RuntimeException e) {
            return Optional.empty(); // the warning is still shown, only without the list
        }
    }

    /** The current branch and the commits of its upstream that it does not contain. */
    static Optional<ServerOnly> serverOnly(GitService git, Path workTree) {
        Optional<LocalBranch> current = git.refs(workTree).localBranches().stream()
                .filter(LocalBranch::current).findFirst();
        if (current.isEmpty()) {
            return Optional.empty();
        }
        String upstream = current.get().upstream();
        if (upstream == null) {
            return Optional.of(new ServerOnly(current.get().name(), List.of(), 0));
        }
        MergePreview preview = git.mergePreview(workTree, upstream, LOST_LISTED);
        return Optional.of(new ServerOnly(current.get().name(), preview.incoming(), preview.incomingCount()));
    }

    /** "These N commits will be removed", and that only the newest are listed if there are more. */
    static String lostCaption(int listed, int count) {
        String caption = Messages.format("remote.forcePush.lost", count);
        return listed < count ? caption + " " + Messages.format("remote.forcePush.newest", listed) : caption;
    }

    /** All listed commits in a scrolling list, newest first: message, author and date. */
    private static JScrollPane lostList(List<CommitInfo> commits) {
        JList<CommitInfo> list = new JList<>(commits.toArray(new CommitInfo[0])) {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean getScrollableTracksViewportWidth() {
                return true; // long messages are cut, no sideways scrolling
            }
        };
        list.setCellRenderer(new CommitListRenderer());
        list.setVisibleRowCount(Math.min(LOST_ROWS, commits.size()));
        list.setFocusable(false);
        JScrollPane scroll = new JScrollPane(list);
        scroll.setPreferredSize(new Dimension(UIScale.scale(560), scroll.getPreferredSize().height));
        return scroll;
    }

    /**
     * Pull or push of a branch whose upstream was deleted on the server (usually after it was merged):
     * explains it and offers to push the branch there again. A push would otherwise quietly create the
     * deleted branch again; a pull fails with Git's cryptic message.
     */
    boolean offerGone(RemoteOperation.Kind kind, LocalBranch branch) {
        String pushAgain = Messages.get("remote.gone.pushAgain");
        String close = Messages.get("remote.problem.close");
        int choice = Dialogs.showOptionDialog(Dialogs.owner(parent),
                Messages.format("remote.gone", branch.name(), branch.upstream()), kind.title(),
                JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null,
                new Object[] {pushAgain, close}, close); // nothing happens by just pressing Enter
        return choice == 0 && operation.runPushAgain(workTree);
    }

    /** The checked-out branch, if any (read off the EDT). */
    private static Optional<LocalBranch> currentBranch(GitService git, Path workTree) {
        try {
            return OffEdt.call("current-branch", () -> git.refs(workTree).localBranches().stream()
                    .filter(LocalBranch::current).findFirst());
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    /** The checked-out branch if its upstream was deleted on the server (as the last fetch saw). */
    static Optional<LocalBranch> goneCurrentBranch(GitService git, Path workTree) {
        return currentBranch(git, workTree).filter(LocalBranch::upstreamGone);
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

    /**
     * No server at all: not an error for someone who works only on this computer. Says that the commits are
     * kept here and how to get a server, and offers to enter its address.
     */
    private void explainNoRemote() {
        String title = Messages.get("remote.noRemote.title");
        String message = Messages.get("remote.noRemote.message");
        BiConsumer<Component, Path> opener = RemoteOperation.repositorySettingsOpener();
        if (opener == null) {
            Dialogs.showInfo(parent, title, message);
            return;
        }
        if (choose(title, message, JOptionPane.INFORMATION_MESSAGE, Messages.get("remote.noRemote.settings"),
                Messages.get("remote.problem.close")) == 0) {
            opener.accept(Dialogs.owner(parent), workTree);
        }
    }

    /**
     * Pull refused because the server branch has no commit in common with the local one (typically: the
     * repository was created on the server with a README, and the local one was started on its own).
     */
    private boolean offerUnrelatedPull(GitCommandException error) {
        String proceed = Messages.get("remote.problem.unrelated.proceed");
        String close = Messages.get("remote.problem.close");
        if (choose(RemoteOperation.Kind.PULL.errorTitle(),
                withGitOutput(Messages.get("remote.problem.unrelated"), error), JOptionPane.WARNING_MESSAGE,
                proceed, close) != 0) {
            return false;
        }
        RemoteOperation.Attempt attempt = operation.attempt(RemoteOperation.Kind.PULL.title(), workTree,
                (credentials, progress) -> git.pull(workTree, credentials, progress, rebase, true));
        if (attempt.error() != null) {
            return handle(RemoteOperation.Kind.PULL, attempt.error());
        }
        return attempt.succeeded();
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
        return Dialogs.showOptionDialog(Dialogs.owner(parent), message, title, JOptionPane.DEFAULT_OPTION, type, null,
                options, options[0]);
    }
}
