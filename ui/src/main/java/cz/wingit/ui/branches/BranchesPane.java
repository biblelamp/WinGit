package cz.wingit.ui.branches;

import java.awt.Cursor;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutionException;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.ToolTipManager;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreeNode;
import javax.swing.tree.TreePath;

import cz.wingit.core.GitCommandException;
import cz.wingit.core.LocalFailures;
import cz.wingit.core.GitService;
import cz.wingit.core.refs.LocalBranch;
import cz.wingit.core.refs.RemoteBranches;
import cz.wingit.core.refs.RepositoryRefs;
import cz.wingit.core.refs.Stash;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Components;
import cz.wingit.ui.common.Dialogs;
import cz.wingit.ui.common.LocalProblems;
import cz.wingit.ui.common.LatestLoader;
import cz.wingit.ui.common.PlaceholderTree;
import cz.wingit.ui.common.TitledPane;

/**
 * Branches, remotes, tags and stashes of the opened repository, read in the background.
 * Each kind of node (branch, tag, stash) has its own context menu.
 * Expanded groups stay expanded when the content is refreshed. Double-click or Enter on a branch
 * checks it out; on a remote branch it checks out the local branch of the same name, creating it
 * (tracking the remote one) if there is none.
 */
public final class BranchesPane extends TitledPane {

    private static final long serialVersionUID = 1L;
    private static final Set<String> DEFAULT_EXPANDED = Set.of(BranchTreeBuilder.LOCAL);

    private final transient GitService git;
    private final PlaceholderTree tree;
    private final transient LatestLoader<RepositoryRefs> loader;
    private transient RepositoryRefs shown;
    private transient Path workTree;
    private boolean switching;
    /** Notified after a branch was checked out from this pane. */
    private final transient List<Runnable> switchListeners = new ArrayList<>();
    private JPopupMenu branchPopup;
    private JPopupMenu tagPopup;
    private JPopupMenu stashPopup;
    private transient Action branchDelete;
    private transient Action branchRename;
    private transient Action tagDelete;
    private transient Action tagRename;
    private transient Action stashDelete;

    public BranchesPane(GitService git) {
        this(git, new PlaceholderTree(emptyModel()));
    }

    private BranchesPane(GitService git, PlaceholderTree tree) {
        super(Messages.get("branches.title"), Components.borderlessScroll(tree));
        this.git = git;
        this.tree = tree;
        this.loader = new LatestLoader<>(this::show, this::showError);
        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        tree.setCellRenderer(new BranchCellRenderer());
        ToolTipManager.sharedInstance().registerComponent(tree); // full upstream of a tracking branch
        installSwitchGestures();
        installContextGestures();
        showRepository(Optional.empty());
    }

    /** Shows the refs of {@code workTree}, or a hint when no repository is open. Call on the EDT. */
    public void showRepository(Optional<Path> workTree) {
        shown = null;
        this.workTree = workTree.orElse(null);
        tree.setModel(emptyModel());
        if (workTree.isEmpty()) {
            loader.cancel();
            tree.setPlaceholder(Messages.get("branches.placeholder.noRepository"));
            return;
        }
        tree.setPlaceholder(Messages.get("branches.placeholder.loading"));
        Path path = workTree.get();
        loader.load(() -> git.refs(path));
    }

    /** Re-reads the refs of the shown repository without clearing the tree first. Call on the EDT. */
    public void refresh() {
        loader.refresh();
    }

    /**
     * Checks out the branch of the selected node, if it has one (same as double-click / Enter).
     * Ignored while a previous switch is still running. Call on the EDT.
     */
    void switchToSelected() {
        TreePath selection = tree.getSelectionPath();
        if (selection == null || switching || workTree == null || shown == null) {
            return;
        }
        Object user = ((DefaultMutableTreeNode) selection.getLastPathComponent()).getUserObject();
        if (user instanceof BranchItem item && item.target() != null) {
            switchTo(workTree, item.target(), shown);
        }
    }

    private void switchTo(Path repo, BranchItem.Target target, RepositoryRefs refs) {
        boolean createLocal = target.isRemote() && refs.localBranches().stream()
                .noneMatch(branch -> branch.name().equals(target.branch()));
        if (target.isRemote() && !createLocal && refs.localBranches().stream()
                .anyMatch(branch -> branch.current() && branch.name().equals(target.branch()))) {
            return; // the local branch of that name is already checked out
        }
        switching = true;
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        String remote = createLocal ? target.remote() : null;
        new SwingWorker<SwitchOutcome, Void>() {
            @Override
            protected SwitchOutcome doInBackground() {
                try {
                    List<String> busy = createLocal
                            ? git.switchToNewTrackingBranch(repo, target.remote(), target.branch())
                            : git.switchBranch(repo, target.branch());
                    return new SwitchOutcome(null, busy);
                } catch (GitCommandException e) {
                    if (LocalFailures.find(e.stderr()).isPresent()) {
                        throw e; // not local changes in the way (branch in use elsewhere, merge going on, ...)
                    }
                    return new SwitchOutcome(SwitchWithStash.check(git, repo, e, target.branch(), remote)
                            .orElseThrow(() -> e), List.of());
                }
            }

            @Override
            protected void done() {
                setCursor(null);
                try {
                    SwitchOutcome outcome = get();
                    SwitchWithStash.Refusal refusal = outcome.refusal();
                    if (!outcome.busyFiles().isEmpty()) {
                        switchFinished();
                        LocalProblems.offerBusyFiles(BranchesPane.this, git, repo, outcome.busyFiles(),
                                BranchesPane.this::refresh);
                        return;
                    }
                    if (refusal != null && !refusal.conflicts().isEmpty()) {
                        SwitchWithStash.explainConflicts(BranchesPane.this, target.branch(), refusal);
                    } else if (refusal != null) {
                        SwitchWithStash.offer(BranchesPane.this, git, repo, target.branch(), remote, refusal,
                                BranchesPane.this::switchFinished);
                        return;
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Dialogs.showError(SwingUtilities.getWindowAncestor(BranchesPane.this),
                            Messages.format("branches.switch.error.title", target.branch()), e.getCause());
                }
                switchFinished();
            }
        }.execute();
    }

    /**
     * How a switch went.
     *
     * @param refusal   {@code null} if switched; else a refusal with local changes (maybe conflicts)
     * @param busyFiles files Git could not update because another program keeps them open
     */
    private record SwitchOutcome(SwitchWithStash.Refusal refusal, List<String> busyFiles) {
    }

    /** End of a switch (whether it happened or not): listeners are told, this pane updates right away. */
    private void switchFinished() {
        switching = false;
        switchListeners.forEach(Runnable::run);
        // The file watcher refreshes the other panes; this one updates right away.
        refresh();
    }

    private void installSwitchGestures() {
        tree.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)
                        && tree.getPathForLocation(e.getX(), e.getY()) != null) {
                    switchToSelected();
                }
            }
        });
        tree.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "switchBranch");
        tree.getActionMap().put("switchBranch", new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                switchToSelected();
            }
        });
    }

    /**
     * Notified (on the EDT) after a branch switch started by double-click or Enter in this pane has ended
     * (also when it failed or the user cancelled it), e.g. to show the history of the new HEAD at once.
     */
    public void addSwitchListener(Runnable listener) {
        switchListeners.add(listener);
    }

    /** The open repository, if any. */
    public Optional<Path> repository() {
        return Optional.ofNullable(workTree);
    }

    /** The selected remote-tracking branch (remote and branch name), if one is selected. */
    Optional<BranchItem.Target> selectedRemoteBranch() {
        TreePath selection = tree.getSelectionPath();
        if (selection == null) {
            return Optional.empty();
        }
        Object user = ((DefaultMutableTreeNode) selection.getLastPathComponent()).getUserObject();
        if (user instanceof BranchItem item && item.target() != null && item.target().isRemote()) {
            return Optional.of(item.target());
        }
        return Optional.empty();
    }

    /**
     * The remote branch that local branch {@code branch} tracks, if it still exists on the remote
     * (as last fetched).
     */
    Optional<BranchItem.Target> upstreamOf(String branch) {
        if (shown == null) {
            return Optional.empty();
        }
        String upstream = shown.localBranches().stream().filter(b -> b.name().equals(branch))
                .map(LocalBranch::upstream).filter(Objects::nonNull).findFirst().orElse(null);
        if (upstream == null) {
            return Optional.empty();
        }
        for (RemoteBranches remote : shown.remotes()) {
            String prefix = remote.remote() + "/";
            if (upstream.startsWith(prefix) && remote.branches().contains(upstream.substring(prefix.length()))) {
                return Optional.of(new BranchItem.Target(remote.remote(), upstream.substring(prefix.length())));
            }
        }
        return Optional.empty();
    }

    /** Local branch {@code name} as last read, if it is there. */
    Optional<LocalBranch> localBranch(String name) {
        return shown == null ? Optional.empty()
                : shown.localBranches().stream().filter(b -> b.name().equals(name)).findFirst();
    }

    /** The selected local branch (checked out or not) if its upstream was deleted on the server. */
    Optional<LocalBranch> selectedGoneBranch() {
        Optional<String> name = selectedAnyLocalBranch();
        if (name.isEmpty() || shown == null) {
            return Optional.empty();
        }
        return shown.localBranches().stream()
                .filter(b -> b.name().equals(name.get()) && b.upstreamGone()).findFirst();
    }

    /** Name of the selected local branch, also when it is the checked-out one. */
    Optional<String> selectedAnyLocalBranch() {
        TreePath selection = tree.getSelectionPath();
        if (selection == null) {
            return Optional.empty();
        }
        Object user = ((DefaultMutableTreeNode) selection.getLastPathComponent()).getUserObject();
        if (user instanceof BranchItem item && item.key().startsWith(BranchTreeBuilder.LOCAL_BRANCH_KEY)) {
            return Optional.of(item.key().substring(BranchTreeBuilder.LOCAL_BRANCH_KEY.length()));
        }
        return Optional.empty();
    }

    /** Branch names of {@code remote} as last fetched, empty if unknown. */
    List<String> remoteBranchNames(String remote) {
        if (shown == null) {
            return List.of();
        }
        return shown.remotes().stream().filter(r -> r.remote().equals(remote))
                .flatMap(r -> r.branches().stream()).toList();
    }

    /** Names of all local branches shown, empty while nothing is loaded. */
    List<String> localBranchNames() {
        return shown == null ? List.of() : shown.localBranches().stream().map(LocalBranch::name).toList();
    }

    /** Name of the selected tag, if a tag is selected. */
    public Optional<String> selectedTag() {
        TreePath selection = tree.getSelectionPath();
        if (selection == null) {
            return Optional.empty();
        }
        Object user = ((DefaultMutableTreeNode) selection.getLastPathComponent()).getUserObject();
        if (user instanceof BranchItem item && item.key().startsWith(BranchTreeBuilder.TAG_KEY)) {
            return Optional.of(item.key().substring(BranchTreeBuilder.TAG_KEY.length()));
        }
        return Optional.empty();
    }

    /** {@code true} if the Tags group or a tag is selected (its context menu offers the tag actions). */
    private boolean tagNodeSelected() {
        TreePath selection = tree.getSelectionPath();
        if (selection == null) {
            return false;
        }
        Object user = ((DefaultMutableTreeNode) selection.getLastPathComponent()).getUserObject();
        return user instanceof BranchItem item
                && (item.key().equals(BranchTreeBuilder.TAGS) || item.key().startsWith(BranchTreeBuilder.TAG_KEY));
    }

    /** The selected stash, if a stash is selected. */
    public Optional<Stash> selectedStash() {
        TreePath selection = tree.getSelectionPath();
        if (selection == null || shown == null) {
            return Optional.empty();
        }
        Object user = ((DefaultMutableTreeNode) selection.getLastPathComponent()).getUserObject();
        if (user instanceof BranchItem item && item.key().startsWith(BranchTreeBuilder.STASH_KEY)) {
            int index = Integer.parseInt(item.key().substring(BranchTreeBuilder.STASH_KEY.length()));
            return shown.stashes().stream().filter(s -> s.index() == index).findFirst();
        }
        return Optional.empty();
    }

    /** {@code true} if the Stashes group or a stash is selected (its context menu offers the stash actions). */
    private boolean stashNodeSelected() {
        TreePath selection = tree.getSelectionPath();
        if (selection == null) {
            return false;
        }
        Object user = ((DefaultMutableTreeNode) selection.getLastPathComponent()).getUserObject();
        return user instanceof BranchItem item && (item.key().equals(BranchTreeBuilder.STASHES)
                || item.key().startsWith(BranchTreeBuilder.STASH_KEY));
    }

    /** Name of the selected local branch unless it is checked out (it cannot be deleted then). */
    public Optional<String> selectedLocalBranch() {
        TreePath selection = tree.getSelectionPath();
        if (selection == null) {
            return Optional.empty();
        }
        Object user = ((DefaultMutableTreeNode) selection.getLastPathComponent()).getUserObject();
        if (user instanceof BranchItem item && item.target() != null && !item.target().isRemote() && !item.current()) {
            return Optional.of(item.target().branch());
        }
        return Optional.empty();
    }

    /** Notified (on the EDT) when the selected node changes, also when the tree is reloaded. */
    public void addSelectionListener(Runnable listener) {
        tree.addTreeSelectionListener(e -> listener.run());
        tree.addPropertyChangeListener(JTree.TREE_MODEL_PROPERTY, e -> listener.run());
    }

    /**
     * Action value: {@link Boolean#TRUE} hides the action's item in the context menu while it is disabled
     * (actions that fit only some branches).
     */
    public static final String HIDE_WHEN_DISABLED = "wingit.hideWhenDisabled";

    /**
     * Context menu of branch nodes with {@code actions} (right-click selects the node first); F2 runs
     * {@code rename}, the Delete key runs {@code delete}.
     */
    public void installContextActions(Action rename, Action delete, Action... actions) {
        branchRename = rename;
        branchDelete = delete;
        branchPopup = new JPopupMenu();
        for (Action action : actions) {
            JMenuItem item = branchPopup.add(action);
            if (Boolean.TRUE.equals(action.getValue(HIDE_WHEN_DISABLED))) {
                item.setVisible(action.isEnabled());
                action.addPropertyChangeListener(e -> {
                    if ("enabled".equals(e.getPropertyName())) {
                        item.setVisible(action.isEnabled());
                    }
                });
            }
        }
        branchPopup.add(rename);
        branchPopup.add(delete);
    }

    /**
     * Context menu of the Tags group and tags with {@code actions}; on a tag F2 runs {@code rename} and
     * the Delete key runs {@code delete}.
     */
    public void installTagActions(Action rename, Action delete, Action... actions) {
        tagRename = rename;
        tagDelete = delete;
        tagPopup = new JPopupMenu();
        for (Action action : actions) {
            tagPopup.add(action);
        }
        tagPopup.add(rename);
        tagPopup.add(delete);
    }

    /** Context menu of the Stashes group and stashes with {@code actions}; on a stash the Delete key runs {@code delete}. */
    public void installStashActions(Action delete, Action... actions) {
        stashDelete = delete;
        stashPopup = new JPopupMenu();
        for (Action action : actions) {
            stashPopup.add(action);
        }
        stashPopup.add(delete);
    }

    /** Key binding that runs the tag or the branch variant of an action, whichever fits the selection. */
    private void bindKey(int key, String name, boolean rename) {
        tree.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(key, 0), name);
        tree.getActionMap().put(name, new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                boolean tag = selectedTag().isPresent();
                Action action;
                if (selectedStash().isPresent()) {
                    action = rename ? null : stashDelete;
                } else {
                    action = rename ? (tag ? tagRename : branchRename) : (tag ? tagDelete : branchDelete);
                }
                if (action != null && action.isEnabled()) {
                    action.actionPerformed(e);
                }
            }
        });
    }

    private void installContextGestures() {
        bindKey(KeyEvent.VK_DELETE, "deleteSelected", false);
        bindKey(KeyEvent.VK_F2, "renameSelected", true);
        tree.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                maybeShowPopup(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                maybeShowPopup(e);
            }

            private void maybeShowPopup(MouseEvent e) {
                if (!e.isPopupTrigger() || workTree == null) {
                    return;
                }
                TreePath path = tree.getPathForLocation(e.getX(), e.getY());
                if (path != null) {
                    tree.setSelectionPath(path);
                }
                JPopupMenu popup = tagNodeSelected() ? tagPopup : stashNodeSelected() ? stashPopup : branchPopup;
                if (popup != null) {
                    popup.show(tree, e.getX(), e.getY());
                }
            }
        });
    }

    /** Selects the visible row whose label is {@code label} (for tests). */
    void selectRowForTest(String label) {
        for (int i = 0; i < tree.getRowCount(); i++) {
            Object user = ((DefaultMutableTreeNode) tree.getPathForRow(i).getLastPathComponent()).getUserObject();
            if (user instanceof BranchItem item && item.label().equals(label)) {
                tree.setSelectionRow(i);
                return;
            }
        }
        throw new IllegalArgumentException("No row " + label);
    }

    /** Context menu of branch nodes (for tests). */
    JPopupMenu branchPopupForTest() {
        return branchPopup;
    }

    /** Labels of the visible rows (for tests). */
    List<String> visibleRows() {
        List<String> rows = new ArrayList<>();
        for (int i = 0; i < tree.getRowCount(); i++) {
            rows.add(String.valueOf(((DefaultMutableTreeNode) tree.getPathForRow(i).getLastPathComponent()).getUserObject()));
        }
        return rows;
    }

    /** Expands a visible row (for tests). */
    void expandRowForTest(int row) {
        tree.expandRow(row);
    }

    private void show(RepositoryRefs refs) {
        if (refs.equals(shown)) {
            return;
        }
        Set<String> expanded = shown == null ? DEFAULT_EXPANDED : expandedKeys();
        shown = refs;
        DefaultMutableTreeNode root = BranchTreeBuilder.build(refs);
        tree.setModel(new DefaultTreeModel(root));
        expand(root, expanded);
    }

    private void showError(Throwable error) {
        shown = null;
        tree.setModel(emptyModel());
        tree.setPlaceholder(Messages.format("branches.placeholder.error", error.getMessage()));
    }

    private Set<String> expandedKeys() {
        Set<String> keys = new HashSet<>();
        Object root = tree.getModel().getRoot();
        Enumeration<TreePath> paths = tree.getExpandedDescendants(new TreePath(root));
        for (TreePath path : paths == null ? Collections.<TreePath>emptyList() : Collections.list(paths)) {
            Object user = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
            if (user instanceof BranchItem item) {
                keys.add(item.key());
            }
        }
        return keys;
    }

    /** Expands nodes whose key is in {@code keys}, top-down, so collapsed parents stay collapsed. */
    private void expand(DefaultMutableTreeNode root, Set<String> keys) {
        Enumeration<TreeNode> nodes = root.breadthFirstEnumeration();
        while (nodes.hasMoreElements()) {
            DefaultMutableTreeNode node = (DefaultMutableTreeNode) nodes.nextElement();
            if (!(node.getUserObject() instanceof BranchItem item) || !keys.contains(item.key())) {
                continue;
            }
            DefaultMutableTreeNode parent = (DefaultMutableTreeNode) node.getParent();
            if (parent == root || tree.isExpanded(new TreePath(parent.getPath()))) {
                tree.expandPath(new TreePath(node.getPath()));
            }
        }
    }

    private static DefaultTreeModel emptyModel() {
        return new DefaultTreeModel(new DefaultMutableTreeNode());
    }
}
