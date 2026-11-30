package cz.wingit.ui.log;

import java.awt.Component;
import java.awt.event.ActionEvent;
import java.util.Optional;
import java.util.function.Supplier;

import javax.swing.AbstractAction;

import cz.wingit.core.GitService;
import cz.wingit.core.log.CommitInfo;
import cz.wingit.ui.Messages;
import cz.wingit.ui.repositories.RepositoriesPane;

/**
 * "History": opens the log window of the opened repository; "Open in History Window" in the context menu
 * of a commit opens it with that commit selected. Enabled while a repository is open.
 */
public final class LogAction extends AbstractAction {

    private static final long serialVersionUID = 1L;

    private final transient GitService git;
    private final RepositoriesPane pane;
    private final Component owner;
    /** The commit to select; {@code null}: none (the newest). */
    private final transient Supplier<Optional<CommitInfo>> commit;

    public LogAction(GitService git, RepositoriesPane pane, Component owner) {
        this(Messages.get("toolbar.history"), git, pane, owner, null);
    }

    /** "Open in History Window" for the selected {@code commit}. */
    public static LogAction onCommit(GitService git, RepositoriesPane pane, Component owner,
                                     Supplier<Optional<CommitInfo>> commit) {
        return new LogAction(Messages.get("history.menu.openLog"), git, pane, owner, commit);
    }

    private LogAction(String label, GitService git, RepositoriesPane pane, Component owner,
                      Supplier<Optional<CommitInfo>> commit) {
        super(label);
        this.git = git;
        this.pane = pane;
        this.owner = owner;
        this.commit = commit;
        setEnabled(pane.openedRepository().isPresent());
        pane.addOpenListener(opened -> setEnabled(opened.isPresent()));
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        Optional<String> selected = commit == null ? Optional.empty() : commit.get().map(CommitInfo::id);
        pane.openedRepository().ifPresent(repo -> LogWindow.open(owner, git, repo, selected));
    }
}
