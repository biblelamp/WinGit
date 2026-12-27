package cz.wingit.ui.main;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javax.swing.JFrame;
import javax.swing.Action;
import javax.swing.BoxLayout;
import javax.swing.JPanel;
import javax.swing.WindowConstants;

import com.formdev.flatlaf.extras.FlatSVGUtils;

import cz.wingit.core.GitService;
import cz.wingit.core.repo.RepositoryList;
import cz.wingit.core.status.FileChange;
import cz.wingit.ui.EditorFont;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Dialogs;
import cz.wingit.ui.common.FrameGeometry;
import cz.wingit.ui.common.ScreenChangeRepair;
import cz.wingit.ui.common.WindowLayout;
import cz.wingit.ui.about.HelpActions;
import cz.wingit.ui.branches.BranchesPane;
import cz.wingit.ui.branches.DeleteBranchAction;
import cz.wingit.ui.branches.GoneUpstreamAction;
import cz.wingit.ui.branches.MergeAction;
import cz.wingit.ui.branches.NewBranchAction;
import cz.wingit.ui.branches.RenameBranchAction;
import cz.wingit.ui.commit.CommitAction;
import cz.wingit.ui.diff.DiffPane;
import cz.wingit.ui.diff.DiffWindow;
import cz.wingit.ui.editor.TextEditors;
import cz.wingit.ui.files.FileAction;
import cz.wingit.ui.files.IgnoreMenu;
import cz.wingit.ui.files.MergeBanner;
import cz.wingit.ui.files.TrustBanner;
import cz.wingit.ui.files.OpenInEditorAction;
import cz.wingit.ui.files.ShowInFolderAction;
import cz.wingit.ui.files.FilesPane;
import cz.wingit.ui.history.AuthorPictures;
import cz.wingit.ui.history.HistoryPane;
import cz.wingit.ui.history.CopyCommitAction;
import cz.wingit.ui.log.FileHistoryAction;
import cz.wingit.ui.log.LogAction;
import cz.wingit.ui.gitcommands.GitCommandsAction;
import cz.wingit.ui.cherrypick.CherryPickAction;
import cz.wingit.ui.gitcommands.GitCommandsWindow;
import cz.wingit.ui.lostwork.LostWorkAction;
import cz.wingit.ui.lostwork.LostWorkWindow;
import cz.wingit.ui.reset.ResetAction;
import cz.wingit.ui.revert.RevertAction;
import cz.wingit.ui.log.LogWindow;
import cz.wingit.ui.remote.AutoFetch;
import cz.wingit.ui.remote.RemoteAction;
import cz.wingit.ui.remote.RemoteOperation;
import cz.wingit.ui.repositories.AddRepositoryAction;
import cz.wingit.ui.repositories.CloneAction;
import cz.wingit.ui.repositories.CloseRepositoryAction;
import cz.wingit.ui.repositories.RemoveRepositoryAction;
import cz.wingit.ui.reposettings.RepositorySettingsAction;
import cz.wingit.ui.repositories.OpenRepositoryAction;
import cz.wingit.ui.repositories.RepositoriesPane;
import cz.wingit.ui.settings.Appearance;
import cz.wingit.ui.settings.FetchInterval;
import cz.wingit.ui.settings.Preferences;
import cz.wingit.ui.settings.SettingsAction;
import cz.wingit.ui.stash.SelectedStashAction;
import cz.wingit.ui.stash.StashAction;
import cz.wingit.ui.stash.StashSelectedAction;
import cz.wingit.ui.tags.NewTagAction;
import cz.wingit.ui.tags.SelectedTagAction;

/**
 * Top-level application window: menu, toolbar, panes, status bar.
 */
public final class MainWindow extends JFrame {

    private static final long serialVersionUID = 1L;

    private final RepositoriesPane repositoriesPane;
    private final MainContent mainContent;
    private final FilesPane filesPane;
    private final transient GitService git;
    private final transient AutoFetch autoFetch;
    private final CommitAction commitAction;
    private Optional<Path> openedRepository = Optional.empty();
    private String version;
    /** Normal bounds and maximized state, for saving and restoring. */
    private final transient FrameGeometry geometry;

    /**
     * The application settings: {@code active} is what this run uses, {@code load}/{@code save} access the
     * stored settings ({@code save} may throw {@link java.io.UncheckedIOException}); {@code restart}, if this
     * run can restart itself, saves the state of the given window, starts a new instance and exits.
     */
    public record Settings(Appearance active, Supplier<Preferences> load, Consumer<Preferences> save,
                           Optional<Consumer<MainWindow>> restart) {
    }

    public MainWindow(GitService git, RepositoryList repositories, Settings settings) {
        super(Messages.get("mainWindow.title"));
        this.git = git;
        setIconImages(FlatSVGUtils.createWindowIconImages("/cz/wingit/ui/icons/app/wingit.svg"));
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        // Closing ends WinGit: unless the text editor windows keep it (unsaved changes, the user stays).
        // The listeners run before the default close operation, so this one can still cancel it.
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                setDefaultCloseOperation(TextEditors.closeAll()
                        ? WindowConstants.EXIT_ON_CLOSE : WindowConstants.DO_NOTHING_ON_CLOSE);
            }
        });

        repositoriesPane = new RepositoriesPane(git, repositories);
        RemoveRepositoryAction removeRepository = new RemoveRepositoryAction(repositoriesPane);
        filesPane = new FilesPane(git);
        BranchesPane branchesPane = new BranchesPane(git);
        HistoryPane historyPane = new HistoryPane(git);
        DiffPane diffPane = new DiffPane(git);
        filesPane.addFileSelectionListener(diffPane::showFile);
        filesPane.addFileOpenListener(file -> filesPane.repository()
                .ifPresent(repo -> DiffWindow.open(this, git, repo, file)));
        filesPane.addStatusListener((path, status) -> repositoriesPane.updateChanged(path, !status.isClean()));
        filesPane.addStatusListener((path, status) -> DiffWindow.statusChanged(path, status.changes()));
        Runnable refresh = () -> {
            filesPane.refresh();
            branchesPane.refresh();
            historyPane.refresh();
            diffPane.refresh();
            DiffWindow.refreshAll();
            LogWindow.refreshAll();
            LostWorkWindow.refreshAll();
            repositoriesPane.openedRepository().ifPresent(repositoriesPane::refreshBranch);
        };
        AutoRefresh autoRefresh = new AutoRefresh(git, refresh);
        autoFetch = new AutoFetch(git, repositoriesPane::paths, fetched -> {
            if (repositoriesPane.openedRepository().filter(fetched::equals).isPresent()) {
                refresh.run(); // the history shows the new commits, the list their count
            } else {
                repositoriesPane.refreshBranch(fetched);
            }
        });
        Action fetch = RemoteAction.fetch(git, repositoriesPane, refresh);
        commitAction = new CommitAction(git, repositoriesPane, filesPane::selectedChanges, refresh);
        Action commit = commitAction;
        Action pull = RemoteAction.pull(git, repositoriesPane, refresh);
        Action push = RemoteAction.push(git, repositoriesPane, refresh);
        Action stage = FileAction.stage(git, filesPane, refresh);
        Action unstage = FileAction.unstage(git, filesPane, refresh);
        Action discard = FileAction.discard(git, filesPane, refresh);
        Action deleteFiles = FileAction.delete(git, filesPane, refresh);
        Action newBranch = new NewBranchAction(git, repositoriesPane, refresh);
        Action deleteBranch = new DeleteBranchAction(git, branchesPane, refresh);
        Action renameBranch = new RenameBranchAction(git, branchesPane, refresh);
        Action merge = MergeAction.merge(git, repositoriesPane, branchesPane, refresh);
        Action abortMerge = MergeAction.abort(git, repositoriesPane, refresh);
        Action newTag = NewTagAction.onHead(git, repositoriesPane, refresh);
        Action pushTag = SelectedTagAction.push(git, branchesPane, refresh);
        Action renameTag = SelectedTagAction.rename(git, branchesPane, refresh);
        Action deleteTag = SelectedTagAction.delete(git, branchesPane, refresh);
        Action stash = new StashAction(git, repositoriesPane, refresh);
        Action showStash = SelectedStashAction.show(git, branchesPane, refresh);
        Action applyStash = SelectedStashAction.apply(git, branchesPane, refresh);
        Action popStash = SelectedStashAction.pop(git, branchesPane, refresh);
        Action deleteStash = SelectedStashAction.delete(git, branchesPane, refresh);
        historyPane.addOpenListener(opened -> repositoriesPane.openedRepository()
                .ifPresent(repo -> LogWindow.open(this, git, repo, Optional.of(opened.id()))));
        Action history = new LogAction(git, repositoriesPane, this);
        historyPane.setShowAllAction(history);
        RepositorySettingsAction repositorySettings = new RepositorySettingsAction(repositoriesPane, git,
                () -> settings.load().get().sshKey());
        repositorySettings.setAfterSave(refresh); // e.g. the diff in a new encoding, the branches without origin
        Action openFolder = OpenRepositoryAction.folder(repositoriesPane);
        Action gitCommands = new GitCommandsAction(git, repositoriesPane, this);
        Dialogs.setCommandLogOpener(id -> GitCommandsWindow.open(this, git.commandLog(),
                repositoriesPane.openedRepository(), id));
        Action openTerminal = OpenRepositoryAction.terminal(repositoriesPane);
        MainMenuBar menuBar = new MainMenuBar(
                new MainMenuBar.RepositoryItems(
                        new AddRepositoryAction(git, repositoriesPane),
                        new CloneAction(git, repositoriesPane),
                        new CloseRepositoryAction(repositoriesPane),
                        removeRepository,
                        repositorySettings,
                        new LostWorkAction(git, repositoriesPane, this, refresh),
                        gitCommands,
                        openFolder,
                        openTerminal,
                        settingsAction(settings)),
                new MainMenuBar.LocalItems(commit,
                        List.of(stage, unstage, discard, deleteFiles),
                        List.of(stash, showStash, applyStash, popStash, deleteStash)),
                new MainMenuBar.BranchItems(newBranch, renameBranch, deleteBranch,
                        merge, CherryPickAction.fromBranch(git, repositoriesPane, branchesPane, this, refresh),
                        abortMerge,
                        ResetAction.forMainWindow("menu.branch.reset", git, repositoriesPane,
                                historyPane::selectedCommit, this, refresh),
                        newTag, pushTag, renameTag, deleteTag),
                new MainMenuBar.RemoteItems(fetch, pull, RemoteAction.pullOtherWay(git, repositoriesPane, refresh),
                        push),
                new MainMenuBar.HelpItems(HelpActions.website(this), HelpActions.reportIssue(this),
                        HelpActions.checkForUpdates(this, () -> version), HelpActions.about(this, git, () -> version)));
        // Context menus; their layouts are in ContextMenus.
        repositoriesPane.installContextMenu(
                ContextMenus.repositories(removeRepository, repositorySettings, openFolder, openTerminal),
                removeRepository);
        branchesPane.installBranchMenu(
                ContextMenus.branches(newBranch, merge, new GoneUpstreamAction(git, branchesPane, refresh),
                        renameBranch, deleteBranch),
                renameBranch, deleteBranch);
        branchesPane.installTagMenu(ContextMenus.tags(newTag, pushTag, renameTag, deleteTag), renameTag, deleteTag);
        branchesPane.installStashMenus(ContextMenus.stashGroup(stash),
                ContextMenus.stashes(showStash, applyStash, popStash, deleteStash), showStash, deleteStash);
        historyPane.installContextMenu(ContextMenus.history(
                LogAction.onCommit(git, repositoriesPane, this, historyPane::selectedCommit),
                NewBranchAction.onCommit(git, repositoriesPane, historyPane::selectedCommit, refresh),
                NewTagAction.onCommit(git, repositoriesPane, historyPane::selectedCommit, refresh),
                CherryPickAction.forMainWindow(git, repositoriesPane, historyPane::selectedCommit, this, refresh),
                RevertAction.forMainWindow(git, repositoriesPane, historyPane::selectedCommit, this, refresh),
                ResetAction.forMainWindow("history.menu.reset", git, repositoriesPane, historyPane::selectedCommit,
                        this, refresh),
                CopyCommitAction.id(historyPane::selectedCommit),
                CopyCommitAction.shortId(historyPane::selectedCommit),
                CopyCommitAction.message(historyPane::selectedCommit, git, repositoriesPane::openedRepository)));
        filesPane.installContextMenu(ContextMenus.files(stage, unstage,
                new StashSelectedAction(git, filesPane, refresh), discard, deleteFiles,
                new FileHistoryAction(git, filesPane, this), new OpenInEditorAction(filesPane), new IgnoreMenu(git, filesPane, refresh),
                new ShowInFolderAction(filesPane)), deleteFiles);
        commitAction.setOpenRepositorySettings(repositorySettings::open); // the Git user icon of the commit dialog
        RemoteOperation.setRepositorySettingsOpener(repositorySettings::open); // push or pull without a server
        MergeBanner mergeBanner = new MergeBanner(git, filesPane,
                () -> commitAction.actionPerformed(new ActionEvent(this, ActionEvent.ACTION_PERFORMED, "finish")),
                refresh);
        TrustBanner trustBanner = new TrustBanner(git, filesPane, trustedRepository -> {
            refresh.run(); // read again, now with the repository's own filters
            autoFetch.fetch(trustedRepository);
        });
        JPanel banners = new JPanel();
        banners.setLayout(new BoxLayout(banners, BoxLayout.Y_AXIS));
        banners.add(trustBanner);
        banners.add(mergeBanner);
        filesPane.setBanner(banners);
        diffPane.setAfterChange(refresh);
        setJMenuBar(menuBar);
        // Other repositories are not watched; re-check them when the user comes back to the window.
        addWindowFocusListener(new WindowAdapter() {
            @Override
            public void windowGainedFocus(WindowEvent e) {
                repositoriesPane.refreshAll();
            }
        });
        repositoriesPane.addOpenListener(opened -> {
            openedRepository = opened;
            updateTitle();
            diffPane.showRepository(opened);
            mergeBanner.clear();
            trustBanner.clear();
            filesPane.showRepository(opened);
            branchesPane.showRepository(opened);
            historyPane.showRepository(opened);
            autoRefresh.watch(opened);
            opened.ifPresent(autoFetch::fetch);
        });
        autoFetch.start();
        mainContent = new MainContent(repositoriesPane, branchesPane, filesPane, diffPane, historyPane);
        MainToolBar toolBar = new MainToolBar(Map.ofEntries(Map.entry("commit", commit), Map.entry("merge", merge),
                Map.entry("fetch", fetch), Map.entry("pull", pull), Map.entry("push", push),
                Map.entry("stage", stage), Map.entry("unstage", unstage), Map.entry("discard", discard),
                Map.entry("delete", deleteFiles), Map.entry("stash", stash), Map.entry("history", history)));
        // Push shows what it would send: the list re-reads the count after commits, merges, pulls, fetches.
        Runnable showPushCount = () -> {
            Optional<Map.Entry<String, String>> unpushed = repositoriesPane.openedUnpushed();
            toolBar.showPushCount(unpushed.map(Map.Entry::getKey), unpushed.map(Map.Entry::getValue).orElse(""));
        };
        repositoriesPane.addSelectionListener(showPushCount);
        repositoriesPane.addOpenListener(opened -> showPushCount.run());
        setContentPane(createContent(toolBar, mainContent,
                new StatusBar(git.commandLog(), () -> gitCommands.actionPerformed(null))));

        setMinimumSize(new Dimension(640, 400));
        setSize(FrameGeometry.fitToScreen(1280, 820));
        setLocationRelativeTo(null);
        geometry = new FrameGeometry(this);
        ScreenChangeRepair.watch(this); // re-layout after a resolution, scaling or monitor change
    }

    /** Repository → Settings…, which saves the choice and applies what can be applied without a restart. */
    private Action settingsAction(Settings settings) {
        Consumer<Preferences> saveAndApply = chosen -> {
            settings.save().accept(chosen);
            setFetchInterval(chosen.fetch());
            git.setSshKey(chosen.sshKey());
            git.setGitExecutable(chosen.gitExecutable());
            git.setWslGit(chosen.wslGit());
            EditorFont.setCurrent(chosen.editorFont());
            TextEditors.setProgram(chosen.textEditor());
            AuthorPictures.shared().setDisplay(chosen.authorDisplay());
        };
        // a restart ends this run: the text editor windows ask about unsaved changes first
        Optional<Runnable> restart = settings.restart().map(r -> () -> {
            if (TextEditors.closeAll()) {
                r.accept(this);
            }
        });
        return new SettingsAction(this, settings.active(), settings.load(), git, saveAndApply, restart);
    }

    /** How often all repositories are fetched in the background (or never). Call on the EDT. */
    public void setFetchInterval(FetchInterval interval) {
        autoFetch.setInterval(interval.duration());
    }

    /** Application version shown in the title, e.g. {@code 0.3.0}; {@code null} if unknown. Call on the EDT. */
    public void setVersion(String version) {
        this.version = version;
        updateTitle();
    }

    private void updateTitle() {
        setTitle(WindowTitle.of(openedRepository, version));
    }

    /** Current geometry, to be saved and passed to {@link #applyLayout} on the next start. */
    public WindowLayout currentLayout() {
        return geometry.layout(mainContent.dividers());
    }

    /**
     * Restores a saved geometry. Call on the EDT before the window is shown. A position that is no longer
     * on any screen (e.g. a disconnected monitor) is ignored and the window stays centered.
     */
    public void applyLayout(WindowLayout layout) {
        geometry.apply(layout);
        mainContent.restoreDividers(layout.dividers());
    }

    /** True if enough of the window's title strip lies on one of the screens to grab it with the mouse. */
    static boolean isOnScreen(Rectangle bounds, List<Rectangle> screens) {
        return FrameGeometry.isOnScreen(bounds, screens);
    }

    /** Notified (on the EDT) when a repository is opened, or with empty when none is open any more. */
    public void addOpenListener(Consumer<Optional<Path>> listener) {
        repositoriesPane.addOpenListener(listener);
    }

    /**
     * Selects and opens a repository from the list, e.g. the one open in the last session.
     * Does nothing if it is no longer in the list. Call on the EDT.
     */
    public void reopen(Path workTree) {
        repositoriesPane.open(workTree);
    }

    /**
     * Like {@link #reopen(Path)}, then selects {@code file} (repository-relative) in the file list
     * once the status is read, if it still has changes. Call on the EDT.
     */
    public void reopen(Path workTree, Optional<String> file) {
        if (repositoriesPane.open(workTree)) {
            file.ifPresent(filesPane::selectWhenLoaded);
        }
    }

    /** Repository-relative path of the single file selected in the file list, if any. Call on the EDT. */
    public Optional<String> selectedFile() {
        return filesPane.selectedFile().map(FileChange::path);
    }

    static JPanel createContent(Map<String, Action> toolbarActions, MainContent mainContent, StatusBar statusBar) {
        return createContent(new MainToolBar(toolbarActions), mainContent, statusBar);
    }

    private static JPanel createContent(MainToolBar toolBar, MainContent mainContent, StatusBar statusBar) {
        JPanel root = new JPanel(new BorderLayout());
        root.add(toolBar, BorderLayout.NORTH);
        root.add(mainContent, BorderLayout.CENTER);
        root.add(statusBar, BorderLayout.SOUTH);
        return root;
    }
}
