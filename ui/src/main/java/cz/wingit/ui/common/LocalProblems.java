package cz.wingit.ui.common;

import java.awt.Component;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import javax.swing.JOptionPane;
import javax.swing.SwingWorker;

import cz.wingit.core.GitLocks;
import cz.wingit.core.GitService;
import cz.wingit.core.LocalFailures;
import cz.wingit.core.LocalFailures.LocalFailure;
import cz.wingit.ui.Messages;

/**
 * Plain explanations of why Git refused a local operation (merge, switch, commit, ...), and the one-click
 * fixes for the problems of the computer rather than of the repository: a lock file left behind by a
 * crashed Git, files another program keeps open.
 */
public final class LocalProblems {

    private LocalProblems() {
    }

    /** The explanation of the problem Git's {@code stderr} reports, if WinGit knows it; else {@code null}. */
    static String explain(String stderr) {
        Optional<LocalFailure> failure = LocalFailures.find(stderr);
        if (failure.isPresent()) {
            return text(failure.get());
        }
        List<String> busy = LocalFailures.busyFiles(stderr);
        return busy.isEmpty() ? null : Messages.format("local.problem.busy", Dialogs.pathList(busy));
    }

    static String text(LocalFailure failure) {
        switch (failure.kind()) {
            case IDENTITY_MISSING:
                return Messages.get("local.problem.identity");
            case UNRELATED_HISTORIES:
                return Messages.get("local.problem.unrelated");
            case WORKTREE_IN_USE:
                return Messages.format("local.problem.worktree", nativePath(failure.detail()));
            case OPERATION_IN_PROGRESS:
                return Messages.get("local.problem.inProgress." + inProgressKey(failure.detail()));
            case MISSING_REF:
                return Messages.format("local.problem.missingRef", failure.detail());
            case CHANGES_IN_WAY:
                return Messages.format("local.problem.changesInWay", nativePath(failure.detail()));
            default:
                return Messages.format("local.problem.locked", nativePath(failure.detail()));
        }
    }

    /** The message key suffix for Git's word for the operation in progress. */
    static String inProgressKey(String what) {
        switch (what == null ? "" : what) {
            case "rebasing":
                return "rebase";
            case "cherry-picking":
                return "cherryPick";
            case "reverting":
                return "revert";
            case "bisecting":
                return "bisect";
            case "am":
                return "am";
            default:
                return "merge";
        }
    }

    private static String nativePath(String path) {
        return path == null ? "?" : path.replace('/', File.separatorChar);
    }

    /**
     * Shows an error caused by a lock file Git left behind and, if no Git program seems to run now, offers
     * to delete the file. Call on the EDT.
     *
     * @param gitOutput what Git said
     * @param lock      the lock file as Git named it
     */
    static void offerLockRemoval(Component parent, String title, String gitOutput, String lock) {
        boolean running;
        try {
            running = OffEdt.call("wingit-git-processes", GitLocks::gitRunning);
        } catch (RuntimeException e) {
            running = true; // unknown: do not offer to delete what may be in use
        }
        String explanation = Messages.format("local.problem.locked", nativePath(lock));
        if (running) {
            Dialogs.showError(parent, title, Dialogs.withGitOutput(
                    explanation + "\n\n" + Messages.get("local.problem.locked.running"), gitOutput));
            return;
        }
        String remove = Messages.get("local.problem.locked.remove");
        String close = Messages.get("remote.problem.close");
        Object[] options = {remove, close};
        int choice = Dialogs.showOptionDialog(Dialogs.owner(parent), Dialogs.messageComponent(Dialogs.withGitOutput(
                        explanation + "\n\n" + Messages.get("local.problem.locked.stale"), gitOutput)),
                title, JOptionPane.DEFAULT_OPTION, JOptionPane.ERROR_MESSAGE, null, options, close);
        if (choice != 0) {
            return;
        }
        try {
            OffEdt.call("wingit-remove-lock", () -> {
                GitLocks.remove(Path.of(lock));
                return null;
            });
            Dialogs.showInfo(parent, title, Messages.get("local.problem.locked.removed"));
        } catch (RuntimeException e) {
            Dialogs.showError(parent, Messages.get("local.problem.locked.removeError.title"),
                    Dialogs.describe(e));
        }
    }

    /**
     * After an operation that succeeded but could not update {@code files} (another program keeps them
     * open, so they now look changed): says so and offers to update them once that program is closed. Does
     * nothing for no files. Call on the EDT.
     *
     * @param afterwards runs on the EDT after the files were updated, e.g. to refresh the panes
     */
    public static void offerBusyFiles(Component parent, GitService git, Path repo, List<String> files,
                                      Runnable afterwards) {
        if (files.isEmpty()) {
            return;
        }
        String update = Messages.get("busy.update");
        String later = Messages.get("busy.later");
        Object[] options = {update, later};
        int choice = Dialogs.showOptionDialog(Dialogs.owner(parent),
                Messages.format("busy.message", files.size(), Dialogs.pathList(files)), Messages.get("busy.title"),
                JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, update);
        if (choice != 0) {
            return;
        }
        new SwingWorker<List<String>, Void>() {
            @Override
            protected List<String> doInBackground() {
                return git.restoreFiles(repo, files);
            }

            @Override
            protected void done() {
                List<String> still = List.of();
                try {
                    still = get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Dialogs.showError(parent, Messages.get("busy.error.title"), e.getCause());
                }
                afterwards.run();
                offerBusyFiles(parent, git, repo, still, afterwards); // that program is still running
            }
        }.execute();
    }
}
