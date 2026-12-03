package cz.wingit.ui.diff;

import java.awt.BorderLayout;
import java.awt.Desktop;
import java.awt.FlowLayout;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingWorker;
import javax.swing.UIManager;

import cz.wingit.core.GitService;
import cz.wingit.core.diff.FileDiff;
import cz.wingit.core.log.CommitFile;
import cz.wingit.core.merge.ConflictFile;
import cz.wingit.core.merge.ConflictText;
import cz.wingit.core.merge.MergeState;
import cz.wingit.core.status.ChangeType;
import cz.wingit.core.status.FileChange;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Dialogs;
import cz.wingit.ui.common.Icons;
import cz.wingit.ui.common.LatestLoader;
import cz.wingit.ui.common.SystemShell;
import cz.wingit.ui.common.TitledPane;

/**
 * Side-by-side diff of the file selected in the Files pane, read in the background. The header has
 * the number of changed fragments and buttons (F7 / Shift+F7) to jump to the next or previous one.
 * Ctrl+F opens a search line above the diff (F3 / Shift+F3: next / previous match); in a
 * {@link DiffWindow} the search is always shown in the header instead of a title.
 */
public final class DiffPane extends TitledPane {

    private static final long serialVersionUID = 1L;

    private final transient GitService git;
    private final DiffView view;
    private final DiffSearchBar searchBar;
    private final transient LatestLoader<FileDiff> loader;
    /** Reads a file with a conflict and what is in progress (names of the sides). */
    private final transient LatestLoader<ConflictData> conflictLoader;
    private final ConflictBar conflictBar;
    /** The conflict shown, {@code null} unless a file with a conflict is shown. */
    private transient ConflictData shownConflict;
    private boolean conflictMode;
    private boolean busy;
    private transient Runnable afterChange = () -> { };
    private transient Path repository;
    private transient FileChange file;
    private final JLabel changes = new JLabel();
    private final Action previous;
    private final Action next;

    public DiffPane(GitService git) {
        this(git, Messages.get("diff.title"));
    }

    private DiffPane(GitService git, String title) {
        this(git, title, new DiffView(), false);
    }

    /** For a {@link DiffWindow}: the search fills the left of the header, where the title would be. */
    static DiffPane withSearchInHeader(GitService git) {
        return new DiffPane(git, "", new DiffView(), true);
    }

    private DiffPane(GitService git, String title, DiffView view, boolean searchInHeader) {
        this(git, title, view, new DiffSearchBar(view, searchInHeader), new ConflictBar(), searchInHeader);
    }

    private DiffPane(GitService git, String title, DiffView view, DiffSearchBar searchBar, ConflictBar conflictBar,
                     boolean searchInHeader) {
        super(title, withBars(view, searchInHeader ? null : searchBar, conflictBar));
        this.git = git;
        this.view = view;
        this.searchBar = searchBar;
        this.conflictBar = conflictBar;
        this.conflictLoader = new LatestLoader<>(this::showConflict, this::showError);
        conflictBar.setActions(new ConflictBar.Actions() {
            @Override
            public void takeSide(boolean target) {
                takeConflictSide(target);
            }

            @Override
            public void markResolved() {
                markConflictResolved();
            }

            @Override
            public void openEditor() {
                openInEditor();
            }
        });
        view.setConflictChoiceListener(this::chooseInConflict);
        if (searchInHeader) {
            setHeaderMain(searchBar);
        }
        this.loader = new LatestLoader<>(view::showDiff, this::showError);
        this.previous = navigation("previous", "previous-change", view::previousChange,
                KeyStroke.getKeyStroke(KeyEvent.VK_F7, InputEvent.SHIFT_DOWN_MASK));
        this.next = navigation("next", "next-change", view::nextChange, KeyStroke.getKeyStroke(KeyEvent.VK_F7, 0));
        setHeaderTools(createNavigation());
        // Ctrl+F (Cmd+F on macOS); no toolkit without a display (tests)
        int menuMask = GraphicsEnvironment.isHeadless() ? InputEvent.CTRL_DOWN_MASK
                : Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_F, menuMask), "findInDiff", searchBar::open);
        view.setFindAction(searchBar::open);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_F3, 0), "nextMatch", view::nextMatch);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_F3, InputEvent.SHIFT_DOWN_MASK), "previousMatch",
                view::previousMatch);
        view.addNavigationListener(this::updateNavigation);
        showRepository(Optional.empty());
    }

    /** Switches to another repository (or none); clears the shown file. Call on the EDT. */
    public void showRepository(Optional<Path> workTree) {
        repository = workTree.orElse(null);
        file = null;
        loader.cancel();
        leaveConflictMode();
        view.showMessage(Messages.get(repository == null
                ? "diff.placeholder.noRepository" : "diff.placeholder.noFile"));
    }

    /** Shows the diff of a changed file of the current repository, or a hint for none. Call on the EDT. */
    public void showFile(Optional<FileChange> change) {
        if (repository == null) {
            return;
        }
        FileChange previous = file;
        file = change.orElse(null);
        if (file == null) {
            loader.cancel();
            leaveConflictMode();
            view.showMessage(Messages.get("diff.placeholder.noFile"));
            return;
        }
        if (file.unstaged() == ChangeType.CONFLICTED) {
            if (!conflictMode || previous == null || !previous.path().equals(file.path())) {
                view.showMessage(Messages.get("diff.placeholder.loading"));
            }
            loader.cancel();
            conflictMode = true;
            Path repo = repository;
            String path = file.path();
            conflictLoader.load(() -> new ConflictData(git.conflictFile(repo, path), mergeState(repo)));
            return;
        }
        leaveConflictMode();
        // same file with a new status (e.g. just staged): keep showing it until the new diff arrives
        if (previous == null || !previous.path().equals(file.path())) {
            view.showMessage(Messages.get("diff.placeholder.loading"));
        }
        Path repo = repository;
        FileChange selected = file;
        loader.load(() -> git.fileDiff(repo, selected));
    }

    /**
     * Shows what commit {@code commitId} changed in {@code commitFile} (first parent vs the commit), or a hint
     * for none. Call on the EDT.
     */
    public void showCommitFile(String commitId, Optional<CommitFile> commitFile) {
        if (repository == null) {
            return;
        }
        file = null;
        leaveConflictMode();
        if (commitFile.isEmpty()) {
            loader.cancel();
            view.showMessage(Messages.get("diff.placeholder.noFile"));
            return;
        }
        view.showMessage(Messages.get("diff.placeholder.loading"));
        Path repo = repository;
        CommitFile selected = commitFile.get();
        loader.load(() -> git.commitFileDiff(repo, commitId, selected));
    }

    /** Re-reads the shown file (its content may have changed on disk). Call on the EDT. */
    public void refresh() {
        if (conflictMode) {
            conflictLoader.refresh();
        } else {
            loader.refresh();
        }
    }

    /** Runs on the EDT after the pane changed files of the repository (resolved a conflict), e.g. to refresh. */
    public void setAfterChange(Runnable afterChange) {
        this.afterChange = afterChange;
    }

    /** The search bar (unless {@code null}) and the conflict bar above the view. */
    private static JPanel withBars(DiffView view, DiffSearchBar searchBar, ConflictBar conflictBar) {
        JPanel bars = new JPanel(new BorderLayout());
        if (searchBar != null) {
            bars.add(searchBar, BorderLayout.NORTH);
        }
        bars.add(conflictBar, BorderLayout.SOUTH);
        JPanel content = new JPanel(new BorderLayout());
        content.add(bars, BorderLayout.NORTH);
        content.add(view, BorderLayout.CENTER);
        return content;
    }

    /** A file with a conflict and the operation in progress, read together. */
    private record ConflictData(ConflictFile file, Optional<MergeState> state) {

        String target() {
            return state.map(MergeState::target).orElse(Messages.get("diff.conflict.target.default"));
        }

        String source() {
            return state.map(MergeState::source).orElse(Messages.get("diff.conflict.source.default"));
        }
    }

    private Optional<MergeState> mergeState(Path repo) {
        try {
            return git.mergeState(repo);
        } catch (RuntimeException e) {
            return Optional.empty(); // the sides then get general names
        }
    }

    private void leaveConflictMode() {
        conflictLoader.cancel();
        conflictMode = false;
        shownConflict = null;
        conflictBar.setVisible(false);
    }

    private void showConflict(ConflictData data) {
        shownConflict = data;
        ConflictFile conflict = data.file();
        conflictBar.show(conflict, data.target(), data.source());
        if (conflict.conflictCount() > 0) {
            view.showConflict(conflict.path(), conflict.segments(), data.target(), data.source());
        } else {
            view.showMessage(ConflictBar.explanation(conflict, data.target(), data.source()));
        }
    }

    private void chooseInConflict(int index, ConflictText.Choice choice) {
        ConflictData data = shownConflict;
        if (data == null) {
            return;
        }
        int count = data.file().conflictCount();
        String path = data.file().path();
        change(repo -> git.resolveConflict(repo, path, index, count, choice));
    }

    private void takeConflictSide(boolean target) {
        ConflictData data = shownConflict;
        if (data == null) {
            return;
        }
        String path = data.file().path();
        boolean exists = target ? data.file().inTarget() : data.file().inSource();
        if (!exists && !Dialogs.confirm(this, Messages.get("diff.conflict.delete.title"),
                Messages.format("diff.conflict.delete.message", path))) {
            return;
        }
        change(repo -> git.takeConflictSide(repo, path, target));
    }

    private void markConflictResolved() {
        ConflictData data = shownConflict;
        if (data == null) {
            return;
        }
        int left = data.file().conflictCount();
        if (left > 0 && !Dialogs.confirmWarning(this, Messages.get("diff.conflict.markResolved"),
                Messages.format("diff.conflict.markersLeft", left))) {
            return;
        }
        String path = data.file().path();
        change(repo -> git.markResolved(repo, List.of(path)));
    }

    private void openInEditor() {
        ConflictData data = shownConflict;
        if (data == null || repository == null) {
            return;
        }
        Path target = repository.resolve(data.file().path());
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                if (!Desktop.isDesktopSupported()) {
                    throw new IOException(Messages.get("diff.conflict.openEditor.unsupported"));
                }
                // never runs the file: a conflicted setup.cmd from another branch is shown in Explorer
                SystemShell.openForEditing(target);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Dialogs.showError(DiffPane.this, Messages.get("shell.error.title"), e.getCause());
                }
            }
        }.execute();
    }

    /** Runs {@code change} on the repository in the background, then refreshes; one at a time. */
    private void change(Consumer<Path> change) {
        Path repo = repository;
        if (busy || repo == null) {
            return;
        }
        busy = true;
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                change.accept(repo);
                return null;
            }

            @Override
            protected void done() {
                busy = false;
                try {
                    get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Dialogs.showError(DiffPane.this, Messages.get("diff.conflict.error.title"), e.getCause());
                }
                refresh();
                afterChange.run();
            }
        }.execute();
    }

    /** For tests. */
    ConflictBar conflictBar() {
        return conflictBar;
    }

    /** A shortcut anywhere in the window, like the change navigation. */
    private void bind(KeyStroke keyStroke, String name, Runnable action) {
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(keyStroke, name);
        getActionMap().put(name, new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    /** For tests. */
    DiffSearchBar searchBar() {
        return searchBar;
    }

    /** For tests. */
    DiffView view() {
        return view;
    }

    private Action navigation(String key, String icon, Runnable go, KeyStroke keyStroke) {
        Action action = new AbstractAction(Messages.get("diff." + key), Icons.diff(icon)) {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                go.run();
            }
        };
        action.putValue(Action.SHORT_DESCRIPTION, Messages.get("diff." + key + ".tooltip"));
        // anywhere in the main window, like the toolbar shortcuts
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(keyStroke, key + "Change");
        getActionMap().put(key + "Change", action);
        return action;
    }

    private JPanel createNavigation() {
        changes.setForeground(UIManager.getColor("Label.disabledForeground"));
        changes.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 4));
        JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        tools.add(changes);
        tools.add(iconButton(previous));
        tools.add(iconButton(next));
        return tools;
    }

    private static JButton iconButton(Action action) {
        JButton button = new JButton(action);
        button.setHideActionText(true);
        button.putClientProperty("JButton.buttonType", "toolBarButton");
        button.setFocusable(false);
        return button;
    }

    private void updateNavigation() {
        changes.setText(view.changesText());
        previous.setEnabled(view.hasPreviousChange());
        next.setEnabled(view.hasNextChange());
    }

    /** For tests. */
    Action nextAction() {
        return next;
    }

    /** For tests. */
    Action previousAction() {
        return previous;
    }

    /** For tests. */
    String changesText() {
        return changes.getText();
    }

    private void showError(Throwable error) {
        view.showMessage(Messages.format("diff.placeholder.error", error.getMessage()));
    }
}
