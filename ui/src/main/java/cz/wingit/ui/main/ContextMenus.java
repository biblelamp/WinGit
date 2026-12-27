package cz.wingit.ui.main;

import javax.swing.Action;
import javax.swing.JMenu;
import javax.swing.JPopupMenu;

import cz.wingit.ui.common.PopupMenus;

/**
 * Context menus of the main window's panes, each laid out in one method; the panes only show them
 * (and bind Delete / F2 to their delete and rename actions).
 */
final class ContextMenus {

    private ContextMenus() {
    }

    /**
     * Repositories list:
     * <pre>
     * Remove from List
     * ───
     * Repository Settings…
     * ───
     * Open in Explorer, Open in Terminal
     * </pre>
     */
    static JPopupMenu repositories(Action remove, Action repositorySettings, Action openFolder, Action openTerminal) {
        return PopupMenus.of(remove, null, repositorySettings, null, openFolder, openTerminal);
    }

    /**
     * Branch nodes:
     * <pre>
     * New Branch…, Merge…, Push Again to Server (only while it applies), Rename Branch…, Delete Branch…
     * </pre>
     */
    static JPopupMenu branches(Action newBranch, Action merge, Action pushAgain, Action rename, Action delete) {
        return PopupMenus.of(newBranch, merge, pushAgain, rename, delete);
    }

    /**
     * The Tags group and tags:
     * <pre>
     * New Tag…, Push Tag, Rename Tag…, Delete Tag…
     * </pre>
     */
    static JPopupMenu tags(Action newTag, Action pushTag, Action rename, Action delete) {
        return PopupMenus.of(newTag, pushTag, rename, delete);
    }

    /**
     * The Stashes group (not its stashes: there it would read as if it did something with that stash):
     * <pre>
     * Stash Changes…
     * </pre>
     */
    static JPopupMenu stashGroup(Action stash) {
        return PopupMenus.of(stash);
    }

    /**
     * Stashes:
     * <pre>
     * Show Stashed Changes
     * ───
     * Apply Stash, Apply and Delete Stash, Delete Stash…
     * </pre>
     */
    static JPopupMenu stashes(Action show, Action apply, Action pop, Action delete) {
        return PopupMenus.of(show, null, apply, pop, delete);
    }

    /**
     * Commit rows of the history:
     * <pre>
     * Open in Full History…
     * ───
     * New Branch Here…, New Tag…
     * ───
     * Cherry-Pick to Current Branch…, Revert Commit…, Reset Branch to Here…
     * ───
     * Copy Commit ID, Copy Short ID, Copy Message
     * </pre>
     */
    static JPopupMenu history(Action openLog, Action newBranch, Action newTag, Action cherryPick, Action revert,
                              Action reset, Action copyId, Action copyShortId, Action copyMessage) {
        return PopupMenus.of(openLog, null, newBranch, newTag, null, cherryPick, revert, reset, null, copyId,
                copyShortId, copyMessage);
    }

    /**
     * Changed files:
     * <pre>
     * Stage, Unstage
     * ───
     * Stash Selected…, Discard Changes…, Delete…
     * ───
     * File History, Open in Text Editor, Ignore (to .gitignore) ▸, Show in Explorer
     * </pre>
     */
    static JPopupMenu files(Action stage, Action unstage, Action stashSelected, Action discard, Action delete,
                            Action fileHistory, Action openInEditor, JMenu ignore, Action showInFolder) {
        return PopupMenus.of(stage, unstage, null, stashSelected, discard, delete, null, fileHistory, openInEditor,
                ignore, showInFolder);
    }
}
