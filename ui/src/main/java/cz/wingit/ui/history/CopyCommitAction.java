package cz.wingit.ui.history;

import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;

import javax.swing.AbstractAction;
import javax.swing.SwingWorker;

import cz.wingit.core.GitService;
import cz.wingit.core.log.CommitInfo;
import cz.wingit.ui.Messages;

/**
 * Copies something of the selected commit to the clipboard: its full id, its short id or its whole
 * message (read in the background; the first line, which the history already has, if that fails).
 */
public final class CopyCommitAction extends AbstractAction {

    private static final long serialVersionUID = 1L;

    /** What is copied. */
    enum What { ID, SHORT_ID, MESSAGE }

    private final What what;
    private final transient Supplier<Optional<CommitInfo>> commit;
    private final transient GitService git;
    private final transient Supplier<Optional<Path>> repository;

    private CopyCommitAction(String labelKey, What what, Supplier<Optional<CommitInfo>> commit, GitService git,
                             Supplier<Optional<Path>> repository) {
        super(Messages.get(labelKey));
        this.what = what;
        this.commit = commit;
        this.git = git;
        this.repository = repository;
    }

    /** "Copy Commit ID": the full id. */
    public static CopyCommitAction id(Supplier<Optional<CommitInfo>> commit) {
        return new CopyCommitAction("history.menu.copyId", What.ID, commit, null, Optional::empty);
    }

    /** "Copy Short ID": the abbreviated id, as shown in Git's own output. */
    public static CopyCommitAction shortId(Supplier<Optional<CommitInfo>> commit) {
        return new CopyCommitAction("history.menu.copyShortId", What.SHORT_ID, commit, null, Optional::empty);
    }

    /** "Copy Message": the whole commit message of the commit in {@code repository}. */
    public static CopyCommitAction message(Supplier<Optional<CommitInfo>> commit, GitService git,
                                           Supplier<Optional<Path>> repository) {
        return new CopyCommitAction("history.menu.copyMessage", What.MESSAGE, commit, git, repository);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        Optional<CommitInfo> selected = commit.get();
        if (selected.isEmpty()) {
            return;
        }
        CommitInfo info = selected.get();
        Optional<Path> repo = repository.get();
        if (what != What.MESSAGE || repo.isEmpty()) {
            copy(text(what, info));
            return;
        }
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() {
                return git.commitDetails(repo.get(), info.id()).message();
            }

            @Override
            protected void done() {
                try {
                    copy(get().strip());
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    copy(text(What.MESSAGE, info)); // the first line is better than nothing
                }
            }
        }.execute();
    }

    /** The text copied for {@code commit} without reading anything (the message: its first line). */
    static String text(What what, CommitInfo commit) {
        switch (what) {
            case ID:
                return commit.id();
            case SHORT_ID:
                return commit.shortId();
            default:
                return commit.message();
        }
    }

    private static void copy(String text) {
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
    }
}
