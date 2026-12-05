package cz.wingit.ui.branches;

import java.awt.event.ActionEvent;
import java.nio.file.Path;
import java.util.Optional;

import javax.swing.AbstractAction;

import cz.wingit.core.GitService;
import cz.wingit.core.refs.LocalBranch;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.PopupMenus;
import cz.wingit.ui.remote.RemoteOperation;

/**
 * "Push Again to Server" for a local branch whose upstream was deleted on the server: creates it there
 * again. Enabled, and shown in the context menu ({@link PopupMenus#HIDE_WHEN_DISABLED}), only while such
 * a branch is selected.
 */
public final class GoneUpstreamAction extends AbstractAction {

    private static final long serialVersionUID = 1L;

    private final transient GitService git;
    private final BranchesPane pane;
    private final transient Runnable afterwards;
    private boolean busy;

    /** @param afterwards runs on the EDT when done (also after a failure), e.g. to refresh the panes */
    public GoneUpstreamAction(GitService git, BranchesPane pane, Runnable afterwards) {
        super(Messages.get("menu.branch.pushAgain"));
        putValue(PopupMenus.HIDE_WHEN_DISABLED, Boolean.TRUE);
        this.git = git;
        this.pane = pane;
        this.afterwards = afterwards;
        updateEnabled();
        pane.addSelectionListener(this::updateEnabled);
    }

    private void updateEnabled() {
        setEnabled(!busy && pane.selectedGoneBranch().isPresent());
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        Optional<Path> repo = pane.repository();
        Optional<LocalBranch> branch = pane.selectedGoneBranch();
        if (busy || repo.isEmpty() || branch.isEmpty()) {
            return;
        }
        String name = branch.get().name();
        busy = true;
        updateEnabled();
        try {
            new RemoteOperation(git, pane).run(Messages.get("remote.push.title"),
                    Messages.get("remote.push.error.title"), repo.get(),
                    (credentials, progress) -> git.pushBranch(repo.get(), name, credentials, progress));
        } finally {
            busy = false;
            updateEnabled();
        }
        afterwards.run();
    }
}
