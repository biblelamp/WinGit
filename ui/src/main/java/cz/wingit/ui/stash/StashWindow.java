package cz.wingit.ui.stash;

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

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

import com.formdev.flatlaf.extras.FlatSVGUtils;
import com.formdev.flatlaf.util.UIScale;

import cz.wingit.core.GitService;
import cz.wingit.core.log.CommitFile;
import cz.wingit.core.refs.Stash;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.DialogHeader;
import cz.wingit.ui.common.FrameGeometry;
import cz.wingit.ui.common.LatestLoader;
import cz.wingit.ui.common.SplitPanes;
import cz.wingit.ui.diff.DiffPane;
import cz.wingit.ui.log.CommitFilesPane;

/**
 * What a stash holds, without applying it: its files and the diff of the selected one (the commit the stash was
 * made on vs the stashed version), with Apply, Apply and Delete, and Delete.
 * <pre>
 * +----------------------------------------------+
 * | description of the stash                     |
 * | viewing changes nothing                      |
 * +----------------+-----------------------------+
 * | Files          | Diff                        |
 * +----------------+-----------------------------+
 * |          [Apply] [Apply and Delete] [Delete] [Close] |
 * +----------------------------------------------+
 * </pre>
 * One window per stash; opening it again brings it to front. Esc closes it; so does deleting the stash. Use on
 * the EDT only.
 */
public final class StashWindow extends JFrame {

    private static final long serialVersionUID = 1L;
    private static final List<StashWindow> OPEN = new ArrayList<>();

    private final transient GitService git;
    private final transient Path repository;
    private final transient Stash stash;
    private final transient Runnable afterChange;
    private final CommitFilesPane filesPane = new CommitFilesPane();
    private final DiffPane diffPane;
    private final transient LatestLoader<List<CommitFile>> loader;
    private final List<JButton> actionButtons = new ArrayList<>();

    private StashWindow(GitService git, Path repository, Stash stash, Runnable afterChange) {
        super(title(repository, stash));
        this.git = git;
        this.repository = repository;
        this.stash = stash;
        this.afterChange = afterChange;
        this.diffPane = new DiffPane(git);
        setIconImages(FlatSVGUtils.createWindowIconImages("/cz/wingit/ui/icons/app/wingit.svg"));
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(640, 420));
        loader = new LatestLoader<>(filesPane::showFiles,
                error -> filesPane.showMessage(Messages.format("stashWindow.error", error.getMessage())));
        diffPane.showRepository(Optional.of(repository));
        filesPane.addSelectionListener(file -> diffPane.showStashFile(stash, file));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, UIScale.scale(6), 0));
        buttons.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        for (SelectedStashAction.Kind kind : List.of(SelectedStashAction.Kind.APPLY, SelectedStashAction.Kind.POP,
                SelectedStashAction.Kind.DELETE)) {
            JButton button = new JButton(Messages.get("menu.local." + kind.key));
            button.addActionListener(e -> perform(kind));
            actionButtons.add(button);
            buttons.add(button);
        }
        JButton close = new JButton(Messages.get("stashWindow.close"));
        close.addActionListener(e -> dispose());
        buttons.add(close);

        JSplitPane main = new SplitPanes().create("main", JSplitPane.HORIZONTAL_SPLIT, filesPane, diffPane, 380, 0.0);
        JPanel content = new JPanel(new BorderLayout());
        content.add(new DialogHeader(stash.message(), Messages.get("stashWindow.hint")), BorderLayout.NORTH);
        content.add(main, BorderLayout.CENTER);
        content.add(buttons, BorderLayout.SOUTH);
        setContentPane(content);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "closeStash");
        getRootPane().getActionMap().put("closeStash", new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                dispose();
            }
        });
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                OPEN.remove(StashWindow.this);
                loader.cancel();
            }
        });
        filesPane.showMessage(Messages.get("stashWindow.loading"));
        loader.load(() -> git.stashContents(repository, stash));
    }

    /**
     * Shows {@code stash} of {@code repository} next to {@code owner}; a window already open for it is brought to
     * front. {@code afterChange} runs on the EDT after the stash was applied or deleted.
     */
    public static void open(Component owner, GitService git, Path repository, Stash stash, Runnable afterChange) {
        for (StashWindow window : OPEN) {
            if (window.repository.equals(repository) && window.stash.id().equals(stash.id())) {
                if ((window.getExtendedState() & Frame.ICONIFIED) != 0) {
                    window.setExtendedState(window.getExtendedState() & ~Frame.ICONIFIED);
                }
                window.toFront();
                return;
            }
        }
        StashWindow window = new StashWindow(git, repository, stash, afterChange);
        window.setSize(FrameGeometry.fitToScreen(UIScale.scale(1100), UIScale.scale(720)));
        window.setLocationRelativeTo(owner instanceof Window ? owner
                : owner == null ? null : SwingUtilities.getWindowAncestor(owner));
        OPEN.add(window);
        window.setVisible(true);
    }

    /** E.g. "Stashed Changes: On main: half-done (project)". */
    static String title(Path repository, Stash stash) {
        Path name = repository.getFileName();
        return Messages.format("stashWindow.title", stash.message(),
                name == null ? repository.toString() : name.toString());
    }

    private void perform(SelectedStashAction.Kind kind) {
        setButtonsEnabled(false);
        SelectedStashAction.perform(git, this, repository, stash, kind, afterChange, succeeded -> {
            if (succeeded && kind != SelectedStashAction.Kind.APPLY) {
                dispose(); // the stash is gone
            } else {
                setButtonsEnabled(true);
            }
        });
    }

    private void setButtonsEnabled(boolean enabled) {
        actionButtons.forEach(b -> b.setEnabled(enabled));
    }
}
