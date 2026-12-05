package cz.wingit.ui.lostwork;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.WindowConstants;

import com.formdev.flatlaf.extras.FlatSVGUtils;
import com.formdev.flatlaf.util.UIScale;

import cz.wingit.core.GitService;
import cz.wingit.core.log.CommitDetails;
import cz.wingit.core.log.CommitInfo;
import cz.wingit.core.reflog.BranchMove;
import cz.wingit.core.reflog.LostWorkEvent;
import cz.wingit.ui.Messages;
import cz.wingit.ui.branches.NewBranchAction;
import cz.wingit.ui.common.Dialogs;
import cz.wingit.ui.common.FrameGeometry;
import cz.wingit.ui.common.LatestLoader;
import cz.wingit.ui.common.LocalProblems;
import cz.wingit.ui.common.SplitPanes;
import cz.wingit.ui.diff.DiffPane;
import cz.wingit.ui.diff.DiffWindow;
import cz.wingit.ui.log.CommitDetailsPane;
import cz.wingit.ui.log.CommitFilesPane;

/**
 * "Recover Lost Work": what moved the branches of one repository (commits, amends, resets, rebases, switches,
 * force pushes), newest first, read from Git's reflog. Selecting an event shows the commit the branch was at
 * before it, with its files and diff; from there a new branch can be created at it, or the checked-out branch
 * moved back to it (which undoes the event).
 * <pre>
 * +---------------------------------------------------+
 * | What happened          [x] Only lost  [filter]    |
 * +----------------------+----------------------------+
 * | Details              | Diff                       |
 * | Files                |                            |
 * +----------------------+----------------------------+
 * | status, hint       [Create Branch] [Move] [Close] |
 * +---------------------------------------------------+
 * </pre>
 * One window per repository; opening it again brings it to front. Esc closes it. Use on the EDT only.
 */
public final class LostWorkWindow extends JFrame {

    private static final long serialVersionUID = 1L;
    private static final List<LostWorkWindow> OPEN = new ArrayList<>();
    /** Events read at most. */
    static final int LIMIT = 1000;

    private final transient GitService git;
    private final transient Path repository;
    /** Runs on the EDT after a branch was created or moved, e.g. to refresh the main window. */
    private final transient Runnable afterChange;
    private final EventsPane eventsPane = new EventsPane();
    private final CommitDetailsPane detailsPane = new CommitDetailsPane();
    private final CommitFilesPane filesPane = new CommitFilesPane();
    private final DiffPane diffPane;
    private final JLabel status = new JLabel(" ");
    private final JButton createButton = new JButton(Messages.get("lostWork.createBranch"));
    private final JButton moveButton = new JButton(Messages.get("lostWork.moveBranch.none"));
    private final transient LatestLoader<Loaded> eventsLoader;
    private final transient LatestLoader<CommitDetails> detailsLoader;
    private final transient SplitPanes splits = new SplitPanes();
    /** The checked-out branch; {@code null} with a detached HEAD or before it is read. */
    private String branch;
    /** Commit whose details are shown or being read; {@code null} if none. */
    private String shownCommit;
    private transient CommitDetails shownDetails;
    private boolean busy;

    /** What one read brings: the events and the checked-out branch. */
    private record Loaded(List<LostWorkEvent> events, String branch) {
    }

    private LostWorkWindow(GitService git, Path repository, Runnable afterChange) {
        super(title(repository));
        this.git = git;
        this.repository = repository;
        this.afterChange = afterChange;
        this.diffPane = new DiffPane(git);
        setIconImages(FlatSVGUtils.createWindowIconImages("/cz/wingit/ui/icons/app/wingit.svg"));
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(640, 420));
        eventsLoader = new LatestLoader<>(this::showLoaded,
                error -> eventsPane.showMessage(Messages.format("lostWork.error", error.getMessage())));
        detailsLoader = new LatestLoader<>(this::showDetails, error -> {
            String message = Messages.format("log.details.error", error.getMessage());
            detailsPane.showMessage(message);
            filesPane.showMessage(message);
        });
        diffPane.showRepository(Optional.of(repository));
        eventsPane.addSelectionListener(this::showEvent);
        filesPane.addSelectionListener(file -> {
            if (shownCommit != null) {
                diffPane.showCommitFile(shownCommit, file);
            }
        });
        filesPane.addOpenListener(file -> {
            if (shownCommit != null) {
                DiffWindow.openCommitFile(this, git, repository, shownCommit, file);
            }
        });
        createButton.addActionListener(e -> createBranch());
        moveButton.addActionListener(e -> moveBranch());
        JButton close = new JButton(Messages.get("lostWork.close"));
        close.addActionListener(e -> dispose());

        JSplitPane commit = splits.create("commit", JSplitPane.VERTICAL_SPLIT, detailsPane, filesPane, 150, 0.0);
        JSplitPane bottom = splits.create("bottom", JSplitPane.HORIZONTAL_SPLIT, commit, diffPane, 420, 0.0);
        JSplitPane main = splits.create("main", JSplitPane.VERTICAL_SPLIT, eventsPane, bottom, 300, 0.4);

        JLabel hint = new JLabel(Messages.get("lostWork.hint"));
        hint.setForeground(UIManager.getColor("Label.disabledForeground"));
        JPanel texts = new JPanel();
        texts.setLayout(new BoxLayout(texts, BoxLayout.Y_AXIS));
        texts.add(status);
        texts.add(Box.createVerticalStrut(UIScale.scale(2)));
        texts.add(hint);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, UIScale.scale(6), 0));
        buttons.add(createButton);
        buttons.add(moveButton);
        buttons.add(close);
        JPanel south = new JPanel(new BorderLayout(UIScale.scale(12), 0));
        south.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        south.add(texts, BorderLayout.CENTER);
        south.add(buttons, BorderLayout.EAST);

        JPanel content = new JPanel(new BorderLayout());
        content.add(main, BorderLayout.CENTER);
        content.add(south, BorderLayout.SOUTH);
        setContentPane(content);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "closeLostWork");
        getRootPane().getActionMap().put("closeLostWork", new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                dispose();
            }
        });
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                OPEN.remove(LostWorkWindow.this);
                eventsLoader.cancel();
                detailsLoader.cancel();
            }
        });
        showEvent(Optional.empty());
        eventsLoader.load(this::read);
    }

    /**
     * Shows the lost work of {@code repository} next to {@code owner}; a window already open for it is brought
     * to front and read again. {@code afterChange} runs on the EDT after a branch was created or moved.
     */
    public static void open(Component owner, GitService git, Path repository, Runnable afterChange) {
        for (LostWorkWindow window : OPEN) {
            if (window.repository.equals(repository)) {
                window.refresh();
                if ((window.getExtendedState() & Frame.ICONIFIED) != 0) {
                    window.setExtendedState(window.getExtendedState() & ~Frame.ICONIFIED);
                }
                window.toFront();
                return;
            }
        }
        LostWorkWindow window = new LostWorkWindow(git, repository, afterChange);
        window.setSize(FrameGeometry.fitToScreen(UIScale.scale(1180), UIScale.scale(780)));
        window.setLocationRelativeTo(owner instanceof Window ? owner
                : owner == null ? null : SwingUtilities.getWindowAncestor(owner));
        OPEN.add(window);
        window.setVisible(true);
    }

    /** Re-reads the events of all open windows, e.g. after the repository changed. */
    public static void refreshAll() {
        for (LostWorkWindow window : OPEN) {
            window.refresh();
        }
    }

    void refresh() {
        eventsLoader.refresh();
    }

    static String title(Path repository) {
        Path name = repository.getFileName();
        return Messages.format("lostWork.window.title", name == null ? repository.toString() : name.toString());
    }

    EventsPane eventsPane() {
        return eventsPane;
    }

    private Loaded read() {
        List<LostWorkEvent> events = git.lostWork(repository, LIMIT);
        return new Loaded(events, git.currentBranch(repository).orElse(null));
    }

    private void showLoaded(Loaded loaded) {
        branch = loaded.branch();
        eventsPane.showEvents(loaded.events());
        updateButtons();
    }

    private void showEvent(Optional<LostWorkEvent> event) {
        String id = event.map(LostWorkEvent::before).orElse(null);
        status.setText(event.map(LostWorkWindow::statusText).orElse(" "));
        updateButtons();
        if (id != null && id.equals(shownCommit)) {
            return;
        }
        shownCommit = id;
        shownDetails = null;
        diffPane.showCommitFile("", Optional.empty());
        if (id == null) {
            detailsLoader.cancel();
            detailsPane.showMessage(Messages.get("lostWork.details.placeholder"));
            filesPane.showMessage(Messages.get("lostWork.details.placeholder"));
            return;
        }
        detailsPane.showMessage(Messages.get("log.details.loading"));
        filesPane.showMessage(Messages.get("log.details.loading"));
        detailsLoader.load(() -> git.commitDetails(repository, id));
    }

    private void showDetails(CommitDetails details) {
        shownDetails = details;
        detailsPane.showCommit(details);
        filesPane.showFiles(details.files());
    }

    static String statusText(LostWorkEvent event) {
        return event.lost()
                ? Messages.format("lostWork.selected.lost", event.beforeShortId(), LostWorkText.count(event.lostCommits()))
                : Messages.format("lostWork.selected.kept", event.beforeShortId());
    }

    private void updateButtons() {
        boolean selected = eventsPane.selected().isPresent();
        createButton.setEnabled(selected && !busy);
        moveButton.setText(branch == null ? Messages.get("lostWork.moveBranch.none")
                : Messages.format("lostWork.moveBranch", branch));
        moveButton.setEnabled(selected && branch != null && !busy);
    }

    private void createBranch() {
        Optional<LostWorkEvent> event = eventsPane.selected();
        if (event.isEmpty()) {
            return;
        }
        NewBranchAction.createAt(this, git, repository, commitInfo(event.get()), this::changed);
    }

    /** The selected commit as the new branch dialog shows it; the details if read already. */
    private CommitInfo commitInfo(LostWorkEvent event) {
        CommitDetails details = shownDetails;
        if (details != null && details.id().equals(event.before())) {
            return new CommitInfo(details.id(), details.parents(), details.message(), details.author().name(),
                    details.authorTime(), List.of(), false);
        }
        return new CommitInfo(event.before(), List.of(), event.beforeSubject(), "", event.time(), List.of(), false);
    }

    private void moveBranch() {
        Optional<LostWorkEvent> selected = eventsPane.selected();
        if (selected.isEmpty() || busy) {
            return;
        }
        LostWorkEvent event = selected.get();
        String title = Messages.get("lostWork.move.title");
        busy = true;
        updateButtons();
        new SwingWorker<BranchMove, Void>() {
            @Override
            protected BranchMove doInBackground() {
                return git.branchMove(repository, event.before());
            }

            @Override
            protected void done() {
                busy = false;
                updateButtons();
                BranchMove move;
                try {
                    move = get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (ExecutionException e) {
                    Dialogs.showError(LostWorkWindow.this, Messages.get("lostWork.move.error.title"), e);
                    return;
                }
                switch (move.state()) {
                    case DETACHED:
                        Dialogs.showInfo(LostWorkWindow.this, title, Messages.get("lostWork.move.detached"));
                        return;
                    case OPERATION_IN_PROGRESS:
                        Dialogs.showInfo(LostWorkWindow.this, title, Messages.get("lostWork.move.inProgress"));
                        return;
                    case ALREADY_THERE:
                        Dialogs.showInfo(LostWorkWindow.this, title,
                                Messages.format("lostWork.move.alreadyThere", move.branch()));
                        return;
                    case POSSIBLE:
                    default:
                        if (Dialogs.confirmWarning(LostWorkWindow.this, title,
                                Dialogs.wrapped(MoveText.confirmation(move, event)))) {
                            runMove(event);
                        }
                }
            }
        }.execute();
    }

    private void runMove(LostWorkEvent event) {
        busy = true;
        updateButtons();
        new SwingWorker<List<String>, Void>() {
            @Override
            protected List<String> doInBackground() {
                return git.moveBranchTo(repository, event.before());
            }

            @Override
            protected void done() {
                busy = false;
                updateButtons();
                try {
                    List<String> busyFiles = get();
                    changed();
                    if (!busyFiles.isEmpty()) {
                        LocalProblems.offerBusyFiles(LostWorkWindow.this, git, repository, busyFiles,
                                LostWorkWindow.this::changed);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Dialogs.showError(LostWorkWindow.this, Messages.get("lostWork.move.error.title"), e);
                }
            }
        }.execute();
    }

    private void changed() {
        refresh();
        afterChange.run();
    }
}
