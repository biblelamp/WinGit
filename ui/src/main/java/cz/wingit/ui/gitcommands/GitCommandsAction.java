package cz.wingit.ui.gitcommands;

import java.awt.Component;
import java.awt.event.ActionEvent;

import javax.swing.AbstractAction;

import cz.wingit.core.GitService;
import cz.wingit.ui.Messages;
import cz.wingit.ui.repositories.RepositoriesPane;

/** "Git Command Log…": opens the Git command log. Always enabled (also without an open repository). */
public final class GitCommandsAction extends AbstractAction {

    private static final long serialVersionUID = 1L;

    private final transient GitService git;
    private final RepositoriesPane pane;
    private final Component owner;

    public GitCommandsAction(GitService git, RepositoriesPane pane, Component owner) {
        super(Messages.get("gitCommands.menu"));
        this.git = git;
        this.pane = pane;
        this.owner = owner;
        putValue(SHORT_DESCRIPTION, Messages.get("gitCommands.menu.tooltip"));
        pane.addOpenListener(GitCommandsWindow::showRepository);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        GitCommandsWindow.open(owner, git.commandLog(), pane.openedRepository());
    }
}
