package cz.wingit.ui.main;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.swing.AbstractButton;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicSplitPaneUI;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import cz.wingit.core.DefaultGitService;
import cz.wingit.core.GitService;
import cz.wingit.core.cli.GitCli;
import cz.wingit.core.repo.RepositoryList;
import cz.wingit.ui.Theme;
import cz.wingit.ui.about.HelpActions;
import cz.wingit.ui.branches.BranchesPane;
import cz.wingit.ui.branches.DeleteBranchAction;
import cz.wingit.ui.branches.MergeAction;
import cz.wingit.ui.cherrypick.CherryPickAction;
import cz.wingit.ui.branches.NewBranchAction;
import cz.wingit.ui.branches.RenameBranchAction;
import cz.wingit.ui.commit.CommitAction;
import cz.wingit.ui.diff.DiffPane;
import cz.wingit.ui.files.FileAction;
import cz.wingit.ui.files.FilesPane;
import cz.wingit.ui.common.WindowLayout;
import cz.wingit.ui.history.HistoryPane;
import cz.wingit.ui.lostwork.LostWorkAction;
import cz.wingit.ui.remote.RemoteAction;
import cz.wingit.ui.reposettings.RepositorySettingsAction;
import cz.wingit.ui.repositories.AddRepositoryAction;
import cz.wingit.ui.repositories.CloneAction;
import cz.wingit.ui.repositories.CloseRepositoryAction;
import cz.wingit.ui.repositories.OpenRepositoryAction;
import cz.wingit.ui.repositories.RemoveRepositoryAction;
import cz.wingit.ui.repositories.RepositoriesPane;
import cz.wingit.ui.reset.ResetAction;
import cz.wingit.ui.stash.SelectedStashAction;
import cz.wingit.ui.stash.StashAction;
import cz.wingit.ui.tags.NewTagAction;
import cz.wingit.ui.tags.SelectedTagAction;

/**
 * Builds the main-window components headlessly: catches missing resource keys
 * and construction errors without opening a window.
 */
class MainWindowContentTest {

    @TempDir
    Path tempDir;

    private final GitService git = new DefaultGitService(new GitCli());
    private RepositoriesPane repositoriesPane;

    @BeforeAll
    static void installTheme() {
        Theme.install(Theme.Mode.LIGHT);
    }

    @BeforeEach
    void createPane() {
        repositoriesPane = new RepositoriesPane(git, RepositoryList.load(tempDir.resolve("repos.txt")));
    }

    @Test
    void contentBuildsWithAllPanes() {
        JPanel content = MainWindow.createContent(Map.of(), mainContent(), new StatusBar());
        assertThat(content.getComponentCount()).isEqualTo(3);
    }

    @Test
    void dividersAreRestoredOnceTheSplitHasASize() throws Exception {
        MainContent content = mainContent();
        content.restoreDividers(Map.of(
                "main", new WindowLayout.Divider(345, 1000),
                "unknown", new WindowLayout.Divider(99, 500)));
        content.setSize(1000, 700);
        content.doLayout();
        SwingUtilities.invokeAndWait(() -> { }); // deliver the resize events posted by the layout

        Map<String, WindowLayout.Divider> dividers = content.dividers();
        assertThat(dividers).containsOnlyKeys("main", "left", "files", "history");
        assertThat(dividers.get("main")).isEqualTo(new WindowLayout.Divider(345, 1000));
    }

    @Test
    void draggingTheHistoryDividerKeepsTheDiffHeight() {
        MainContent content = laidOut(mainContent());
        JSplitPane files = content.splitPane("files");
        JSplitPane history = content.splitPane("history");
        int diffHeight = files.getRightComponent().getHeight();
        Component divider = ((BasicSplitPaneUI) history.getUI()).getDivider();

        divider.dispatchEvent(mouse(divider, MouseEvent.MOUSE_PRESSED));
        history.setDividerLocation(history.getDividerLocation() + 80);
        layout(content);
        divider.dispatchEvent(mouse(divider, MouseEvent.MOUSE_RELEASED));

        assertThat(files.getRightComponent().getHeight()).isEqualTo(diffHeight);
        assertThat(files.getResizeWeight()).isEqualTo(0.35);
    }

    @Test
    void draggingTheDiffDividerLeavesTheHistoryDividerInPlace() {
        MainContent content = laidOut(mainContent());
        JSplitPane files = content.splitPane("files");
        JSplitPane history = content.splitPane("history");
        int historyDivider = history.getDividerLocation();

        files.setDividerLocation(files.getDividerLocation() + 60);
        layout(content);

        assertThat(history.getDividerLocation()).isEqualTo(historyDivider);
    }

    private static MainContent laidOut(MainContent content) {
        content.setSize(1000, 700);
        layout(content);
        // Swing distributes resize space by weight only after the first paint.
        content.paint(new BufferedImage(1000, 700, BufferedImage.TYPE_INT_RGB).getGraphics());
        return content;
    }

    private static void layout(Component component) {
        if (component instanceof Container container) {
            container.doLayout();
            for (Component child : container.getComponents()) {
                layout(child);
            }
        }
    }

    private static MouseEvent mouse(Component source, int id) {
        return new MouseEvent(source, id, System.currentTimeMillis(), 0, 2, 2, 1, false, MouseEvent.BUTTON1);
    }

    @Test
    void dividerFollowsResizeWeightFromSavedSize() {
        WindowLayout.Divider saved = new WindowLayout.Divider(400, 800);

        assertThat(MainContent.location(saved, 800, 0.5)).isEqualTo(400);
        assertThat(MainContent.location(saved, 1000, 0.5)).isEqualTo(500);
        assertThat(MainContent.location(saved, 1000, 0.0)).isEqualTo(400);
        assertThat(MainContent.location(saved, 600, 0.35)).isEqualTo(330);
        assertThat(MainContent.location(new WindowLayout.Divider(400, 0), 1000, 0.5)).isEqualTo(400);
    }

    @Test
    void savedPositionMustBeOnSomeScreen() {
        List<Rectangle> screens = List.of(new Rectangle(0, 0, 1920, 1080), new Rectangle(1920, 0, 1280, 1024));

        assertThat(MainWindow.isOnScreen(new Rectangle(100, 100, 800, 600), screens)).isTrue();
        assertThat(MainWindow.isOnScreen(new Rectangle(2000, 50, 800, 600), screens)).isTrue();
        // Second monitor disconnected / window dragged off the edges.
        assertThat(MainWindow.isOnScreen(new Rectangle(3300, 50, 800, 600), screens)).isFalse();
        assertThat(MainWindow.isOnScreen(new Rectangle(100, -500, 800, 600), screens)).isFalse();
        assertThat(MainWindow.isOnScreen(new Rectangle(-750, 100, 800, 600), screens)).isFalse();
        assertThat(MainWindow.isOnScreen(new Rectangle(100, 100, 0, 600), screens)).isFalse();
    }

    private MainContent mainContent() {
        return new MainContent(repositoriesPane, new BranchesPane(git), new FilesPane(git), new DiffPane(git),
                new HistoryPane(git));
    }

    @Test
    void toolbarButtonsFollowTheirActions() {
        RemoteAction push = RemoteAction.push(git, repositoriesPane, () -> { });
        MainToolBar toolBar = new MainToolBar(Map.of("push", push));

        AbstractButton pushButton = findButton(toolBar, "Push");
        AbstractButton mergeButton = findButton(toolBar, "Merge");
        assertThat(pushButton.getIcon()).isNotNull();
        assertThat(pushButton.getToolTipText())
                .isEqualTo("Upload the commits of the current branch to the remote (Ctrl+Shift+K)");
        assertThat(mergeButton.getToolTipText()).isEqualTo("Merge another branch into the current one – not available yet");
        assertThat(pushButton.isEnabled()).isFalse(); // no repository open yet

        push.setEnabled(true);
        assertThat(pushButton.isEnabled()).isTrue();
        assertThat(pushButton.getText()).isEqualTo("Push");
        assertThat(mergeButton.isEnabled()).isFalse(); // not implemented yet
    }

    @Test
    void menuHasRepositoryLocalAndRemoteMenus() {
        FilesPane filesPane = new FilesPane(git);
        MainMenuBar menuBar = new MainMenuBar(
                new MainMenuBar.RepositoryItems(
                        new AddRepositoryAction(git, repositoriesPane),
                        new CloneAction(git, repositoriesPane),
                        new CloseRepositoryAction(repositoriesPane),
                        new RemoveRepositoryAction(repositoriesPane),
                        new RepositorySettingsAction(repositoriesPane, git, Optional::empty),
                        new LostWorkAction(git, repositoriesPane, null, () -> { }),
                        new cz.wingit.ui.gitcommands.GitCommandsAction(git, repositoriesPane, null),
                        OpenRepositoryAction.folder(repositoriesPane),
                        OpenRepositoryAction.terminal(repositoriesPane),
                        new javax.swing.AbstractAction("Settings…") {
                            private static final long serialVersionUID = 1L;

                            @Override
                            public void actionPerformed(java.awt.event.ActionEvent e) {
                                // not run in the test
                            }
                        }),
                new MainMenuBar.LocalItems(
                        new CommitAction(git, repositoriesPane, filesPane::selectedChanges, () -> { }),
                        List.of(FileAction.stage(git, filesPane, () -> { }),
                                FileAction.unstage(git, filesPane, () -> { }),
                                FileAction.discard(git, filesPane, () -> { }),
                                FileAction.delete(git, filesPane, () -> { })),
                        List.of(new StashAction(git, repositoriesPane, () -> { }),
                                SelectedStashAction.apply(git, new BranchesPane(git), () -> { }),
                                SelectedStashAction.pop(git, new BranchesPane(git), () -> { }),
                                SelectedStashAction.delete(git, new BranchesPane(git), () -> { }))),
                new MainMenuBar.BranchItems(
                        new NewBranchAction(git, repositoriesPane, () -> { }),
                        new RenameBranchAction(git, new BranchesPane(git), () -> { }),
                        new DeleteBranchAction(git, new BranchesPane(git), () -> { }),
                        MergeAction.merge(git, repositoriesPane, new BranchesPane(git), () -> { }),
                        CherryPickAction.fromBranch(git, repositoriesPane, new BranchesPane(git), null, () -> { }),
                        MergeAction.abort(git, repositoriesPane, () -> { }),
                        ResetAction.forMainWindow("menu.branch.reset", git, repositoriesPane, Optional::empty,
                                null, () -> { }),
                        NewTagAction.onHead(git, repositoriesPane, () -> { }),
                        SelectedTagAction.push(git, new BranchesPane(git), () -> { }),
                        SelectedTagAction.rename(git, new BranchesPane(git), () -> { }),
                        SelectedTagAction.delete(git, new BranchesPane(git), () -> { })),
                new MainMenuBar.RemoteItems(
                        RemoteAction.fetch(git, repositoriesPane, () -> { }),
                        RemoteAction.pull(git, repositoriesPane, () -> { }),
                        RemoteAction.pullOtherWay(git, repositoriesPane, () -> { }),
                        RemoteAction.push(git, repositoriesPane, () -> { })),
                new MainMenuBar.HelpItems(
                        HelpActions.website(null),
                        HelpActions.reportIssue(null),
                        HelpActions.checkForUpdates(null, () -> "1.0.0"),
                        HelpActions.about(null, git, () -> "1.0.0")));

        assertThat(menuBar.getMenuCount()).isEqualTo(5);
        assertThat(menuBar.getMenu(4).getText()).isEqualTo("Help");
        JMenu branch = menuBar.getMenu(2);
        assertThat(branch.getText()).isEqualTo("Branch");
        assertThat(branch.getItem(0).getText()).isEqualTo("New Branch…");
        assertThat(branch.getItem(0).getAccelerator()).isEqualTo(KeyStroke.getKeyStroke("ctrl B"));
        assertThat(branch.getItem(0).isEnabled()).isFalse();
        assertThat(branch.getItem(1).getText()).isEqualTo("Rename Branch…");
        assertThat(branch.getItem(1).isEnabled()).isFalse(); // no branch selected
        assertThat(branch.getItem(2).getText()).isEqualTo("Delete Branch…");
        assertThat(branch.getItem(2).isEnabled()).isFalse();
        assertThat(branch.getItem(3)).isNull(); // separator
        assertThat(branch.getItem(4).getText()).isEqualTo("Merge…");
        assertThat(branch.getItem(4).getAccelerator()).isEqualTo(KeyStroke.getKeyStroke("ctrl shift M"));
        assertThat(branch.getItem(4).isEnabled()).isFalse(); // no repository open
        assertThat(branch.getItem(5).getText()).isEqualTo("Cherry-Pick…");
        assertThat(branch.getItem(5).isEnabled()).isFalse(); // no repository open
        assertThat(branch.getItem(6).getText()).isEqualTo("Abort Merge…");
        assertThat(branch.getItem(7).getAction()).isInstanceOf(ResetAction.class);
        assertThat(branch.getItem(8)).isNull(); // separator
        assertThat(branch.getItem(9).getText()).isEqualTo("New Tag…");
        assertThat(branch.getItem(9).getAccelerator()).isEqualTo(KeyStroke.getKeyStroke("ctrl shift T"));
        assertThat(branch.getItem(9).isEnabled()).isFalse(); // no repository open
        assertThat(branch.getItem(10).getText()).isEqualTo("Push Tag");
        assertThat(branch.getItem(10).isEnabled()).isFalse(); // no tag selected
        assertThat(branch.getItem(11).getText()).isEqualTo("Rename Tag…");
        assertThat(branch.getItem(11).isEnabled()).isFalse();
        assertThat(branch.getItem(12).getText()).isEqualTo("Delete Tag…");
        assertThat(branch.getItem(12).isEnabled()).isFalse();
        JMenu local = menuBar.getMenu(1);
        assertThat(local.getText()).isEqualTo("Local");
        assertThat(local.getItem(0).getText()).isEqualTo("Commit…");
        assertThat(local.getItem(0).getAccelerator()).isEqualTo(KeyStroke.getKeyStroke("ctrl K"));
        assertThat(local.getItem(0).isEnabled()).isFalse();
        assertThat(local.getItem(1)).isNull(); // separator
        assertThat(local.getItem(2).getText()).isEqualTo("Stage");
        assertThat(local.getItem(3).getText()).isEqualTo("Unstage");
        assertThat(local.getItem(4).getText()).isEqualTo("Discard Changes…");
        assertThat(local.getItem(5).getText()).isEqualTo("Delete…");
        assertThat(local.getItem(2).isEnabled()).isFalse(); // nothing selected
        assertThat(local.getItem(6)).isNull(); // separator
        assertThat(local.getItem(7).getText()).isEqualTo("Stash Changes…");
        assertThat(local.getItem(7).getAccelerator()).isEqualTo(KeyStroke.getKeyStroke("ctrl shift S"));
        assertThat(local.getItem(7).isEnabled()).isFalse(); // no repository open
        assertThat(local.getItem(8).getText()).isEqualTo("Apply Stash");
        assertThat(local.getItem(8).isEnabled()).isFalse(); // no stash selected
        assertThat(local.getItem(9).getText()).isEqualTo("Apply and Delete Stash");
        assertThat(local.getItem(10).getText()).isEqualTo("Delete Stash…");
        JMenu remote = menuBar.getMenu(3);
        assertThat(remote.getText()).isEqualTo("Remote");
        assertThat(remote.getItem(0).getText()).isEqualTo("Fetch");
        assertThat(remote.getItem(0).isEnabled()).isFalse(); // no repository open
        assertThat(remote.getItem(1).getText()).isEqualTo("Pull");
        assertThat(remote.getItem(1).getAccelerator()).isEqualTo(KeyStroke.getKeyStroke("ctrl T"));
        assertThat(remote.getItem(2).getAction()).isInstanceOf(RemoteAction.class); // pull the other way
        assertThat(remote.getItem(3).getText()).isEqualTo("Push");
        assertThat(remote.getItem(3).getAccelerator()).isEqualTo(KeyStroke.getKeyStroke("ctrl shift K"));
        assertThat(remote.getItem(3).isEnabled()).isFalse();

        JMenu repository = menuBar.getMenu(0);
        assertThat(repository.getText()).isEqualTo("Repository");
        assertThat(repository.getItem(0).getText()).isEqualTo("Add or Create…");
        assertThat(repository.getItem(1).getText()).isEqualTo("Clone…");
        assertThat(repository.getItem(2)).isNull(); // separator
        assertThat(repository.getItem(3).getText()).isEqualTo("Close");
        assertThat(repository.getItem(4).getText()).isEqualTo("Remove from List");
        assertThat(repository.getItem(5).getText()).isEqualTo("Repository Settings…");
        assertThat(repository.getItem(6)).isNull(); // separator
        assertThat(repository.getItem(7).getText()).isEqualTo("Git Command Log…");
        assertThat(repository.getItem(8).getText()).isEqualTo("Recover Lost Work…");
        assertThat(repository.getItem(9)).isNull(); // separator
        // Item 10 is Open in Explorer or Open in File Manager, by platform.
        assertThat(repository.getItem(11).getText()).isEqualTo("Open in Terminal");
        assertThat(repository.getItem(12)).isNull(); // separator
        assertThat(repository.getItem(13).getText()).isEqualTo("Settings…");
        assertThat(repository.getItem(14)).isNull(); // separator
        assertThat(repository.getItem(15).getText()).isEqualTo("Exit");
        assertThat(repository.getItemCount()).isEqualTo(16);

        assertThat(repository.getItem(0).getAccelerator()).isEqualTo(KeyStroke.getKeyStroke("ctrl O"));
        assertThat(repository.getItem(1).getAccelerator()).isEqualTo(KeyStroke.getKeyStroke("ctrl shift O"));
        assertThat(repository.getItem(3).getAccelerator()).isEqualTo(KeyStroke.getKeyStroke("ctrl W"));
        assertThat(repository.getItem(4).getAccelerator()).isNull();
        assertThat(repository.getItem(15).getAccelerator()).isEqualTo(KeyStroke.getKeyStroke("alt X"));
        assertThat(repository.getItem(0).getMnemonic()).isEqualTo('A');
        assertThat(repository.getItem(1).getMnemonic()).isEqualTo('C');
        assertThat(repository.getItem(3).getMnemonic()).isEqualTo('O');
        assertThat(repository.getItem(4).getMnemonic()).isEqualTo('R');
        assertThat(repository.getItem(15).getMnemonic()).isEqualTo('X');
        // Nothing is open yet, so there is nothing to close.
        assertThat(repository.getItem(3).isEnabled()).isFalse();
    }

    @Test
    void removeIsEnabledOnlyWithSelectionAndForgetsRepository() throws Exception {
        Path store = tempDir.resolve("list.txt");
        Path first = Files.createDirectory(tempDir.resolve("first"));
        Path second = Files.createDirectory(tempDir.resolve("second"));
        RepositoryList list = RepositoryList.load(store);
        list.add(first);
        list.add(second);
        RepositoriesPane pane = new RepositoriesPane(git, list);
        RemoveRepositoryAction remove = new RemoveRepositoryAction(pane);

        assertThat(remove.isEnabled()).isFalse();

        pane.addRepository(first); // already present: just selects it
        assertThat(pane.selectedRepository()).contains(first);
        assertThat(remove.isEnabled()).isTrue();

        pane.removeRepository(first);

        assertThat(RepositoryList.load(store).paths()).containsExactly(second);
        assertThat(pane.selectedRepository()).contains(second);
        assertThat(Files.isDirectory(first)).isTrue();
    }

    @Test
    void selectingDoesNotOpenButOpenSelectedDoes() throws Exception {
        Path first = Files.createDirectory(tempDir.resolve("one"));
        Path second = Files.createDirectory(tempDir.resolve("two"));
        RepositoryList list = RepositoryList.load(tempDir.resolve("open.txt"));
        list.add(first);
        list.add(second);
        RepositoriesPane pane = new RepositoriesPane(git, list);
        List<Optional<Path>> opened = new ArrayList<>();
        pane.addOpenListener(opened::add);

        findList(pane).setSelectedIndex(0); // a single click selects only
        assertThat(pane.selectedRepository()).contains(first);
        assertThat(opened).isEmpty();
        assertThat(pane.openedRepository()).isEmpty();

        pane.openSelected();
        assertThat(opened).containsExactly(Optional.of(first));
        assertThat(pane.openedRepository()).contains(first);

        pane.removeRepository(first); // removing the opened repository closes it
        assertThat(opened).containsExactly(Optional.of(first), Optional.empty());
        assertThat(pane.openedRepository()).isEmpty();
    }

    private static AbstractButton findButton(Container root, String text) {
        for (Component child : root.getComponents()) {
            if (child instanceof AbstractButton button && text.equals(button.getText())) {
                return button;
            }
        }
        throw new AssertionError("no button " + text);
    }

    private static JList<?> findList(Container root) {
        for (Component child : root.getComponents()) {
            if (child instanceof JList<?> found) {
                return found;
            }
            if (child instanceof Container container) {
                JList<?> nested = findList(container);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }
}
