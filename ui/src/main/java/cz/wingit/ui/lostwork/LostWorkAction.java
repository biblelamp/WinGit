package cz.wingit.ui.lostwork;

import java.awt.Component;
import java.awt.event.ActionEvent;

import javax.swing.AbstractAction;

import cz.wingit.core.GitService;
import cz.wingit.ui.Messages;
import cz.wingit.ui.repositories.RepositoriesPane;

/** "Recover Lost Work…": opens the lost work window of the opened repository. Enabled while one is open. */
public final class LostWorkAction extends AbstractAction {

    private static final long serialVersionUID = 1L;

    private final transient GitService git;
    private final RepositoriesPane pane;
    private final Component owner;
    private final transient Runnable afterChange;

    /** @param afterChange runs on the EDT after a branch was created or moved in the window */
    public LostWorkAction(GitService git, RepositoriesPane pane, Component owner, Runnable afterChange) {
        super(Messages.get("lostWork.menu"));
        this.git = git;
        this.pane = pane;
        this.owner = owner;
        this.afterChange = afterChange;
        putValue(SHORT_DESCRIPTION, Messages.get("lostWork.menu.tooltip"));
        setEnabled(pane.openedRepository().isPresent());
        pane.addOpenListener(opened -> setEnabled(opened.isPresent()));
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        pane.openedRepository().ifPresent(repo -> LostWorkWindow.open(owner, git, repo, afterChange));
    }
}
