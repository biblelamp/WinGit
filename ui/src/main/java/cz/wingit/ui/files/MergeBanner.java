package cz.wingit.ui.files;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingWorker;
import javax.swing.UIManager;

import com.formdev.flatlaf.util.ColorFunctions;

import cz.wingit.core.GitMergeConflictException;
import cz.wingit.core.GitService;
import cz.wingit.core.merge.MergeState;
import cz.wingit.core.status.ChangeType;
import cz.wingit.core.status.RepositoryStatus;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Dialogs;

/**
 * Strip above the Files list while a merge, rebase, cherry-pick or revert waits for the user: what is in
 * progress, how many files still have conflicts, and buttons to finish (commit or continue) or abort it.
 * Hidden otherwise. Updated with every status the Files pane reads.
 */
public final class MergeBanner extends JPanel {

    private static final long serialVersionUID = 1L;

    private final transient GitService git;
    private final transient Runnable finishMerge;
    private final transient Runnable afterwards;
    private final JLabel title = new JLabel();
    /** Wraps to the width of the pane (a label would be cut off). */
    private final JTextArea hint = new JTextArea();
    private final JButton finish = new JButton();
    private final JButton abort = new JButton();
    private transient Path repository;
    private transient MergeState state;
    private int generation;
    private boolean busy;

    /**
     * @param finishMerge opens the commit dialog that finishes a merge
     * @param afterwards  runs on the EDT after continuing or aborting, e.g. to refresh the panes
     */
    public MergeBanner(GitService git, FilesPane pane, Runnable finishMerge, Runnable afterwards) {
        super(new BorderLayout(8, 2));
        this.git = git;
        this.finishMerge = finishMerge;
        this.afterwards = afterwards;
        Color warning = UIManager.getColor("Component.warning.focusedBorderColor");
        Color background = UIManager.getColor("Panel.background");
        if (warning != null && background != null) {
            setBackground(ColorFunctions.mix(warning, background, 0.25f));
        }
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UIManager.getColor("Component.borderColor")),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)));
        title.setFont(title.getFont().deriveFont(Font.BOLD));
        hint.setEditable(false);
        hint.setFocusable(false);
        hint.setLineWrap(true);
        hint.setWrapStyleWord(true);
        hint.setOpaque(false);
        hint.setBorder(null);
        hint.setFont(UIManager.getFont("Label.font"));
        hint.setForeground(UIManager.getColor("Label.foreground"));
        JPanel texts = new JPanel(new BorderLayout(0, 2));
        texts.setOpaque(false);
        texts.add(title, BorderLayout.NORTH);
        texts.add(hint, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        buttons.setOpaque(false);
        buttons.add(finish);
        buttons.add(abort);
        add(texts, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
        finish.addActionListener(e -> finish());
        abort.addActionListener(e -> abort());
        setVisible(false);
        pane.addStatusListener(this::update);
    }

    /** Hides the banner, e.g. when another repository is opened. */
    public void clear() {
        generation++;
        repository = null;
        state = null;
        setVisible(false);
    }

    /** Reads what is in progress for a new status of {@code path}; shows or hides the banner. */
    private void update(Path path, RepositoryStatus status) {
        int request = ++generation;
        int conflicts = (int) status.changes().stream().filter(c -> c.unstaged() == ChangeType.CONFLICTED).count();
        new SwingWorker<Optional<MergeState>, Void>() {
            @Override
            protected Optional<MergeState> doInBackground() {
                return git.mergeState(path);
            }

            @Override
            protected void done() {
                if (request != generation) {
                    return;
                }
                try {
                    repository = path;
                    show(get(), conflicts);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    show(Optional.empty(), 0); // nothing known: no banner
                }
            }
        }.execute();
    }

    void show(Optional<MergeState> inProgress, int conflicts) {
        state = inProgress.orElse(null);
        if (state == null) {
            setVisible(false);
            return;
        }
        String kind = state.kind().name().toLowerCase(java.util.Locale.ROOT).replace('_', '.');
        title.setText(Messages.format("banner." + kind, state.target(), state.source()));
        title.setToolTipText(title.getText());
        hint.setText(conflicts > 0 ? Messages.format("banner.conflicts", conflicts)
                : Messages.get(state.kind() == MergeState.Kind.MERGE ? "banner.resolved.merge" : "banner.resolved"));
        finish.setText(Messages.get(state.kind() == MergeState.Kind.MERGE ? "banner.finish.merge" : "banner.continue"));
        finish.setEnabled(conflicts == 0);
        finish.setToolTipText(conflicts == 0 ? null : Messages.get("banner.finish.disabled"));
        abort.setText(Messages.get("banner.abort." + kind));
        setVisible(true);
        revalidate();
    }

    private void finish() {
        MergeState current = state;
        Path repo = repository;
        if (current == null || repo == null || busy) {
            return;
        }
        if (current.kind() == MergeState.Kind.MERGE) {
            finishMerge.run();
            return;
        }
        run(repo, () -> git.continueOperation(repo, current.kind()), "banner.continue.error");
    }

    private void abort() {
        MergeState current = state;
        Path repo = repository;
        if (current == null || repo == null || busy) {
            return;
        }
        String kind = current.kind().name().toLowerCase(java.util.Locale.ROOT).replace('_', '.');
        if (!Dialogs.confirmWarning(this, Messages.get("banner.abort." + kind), new Object[] {
            Messages.get("banner.abort.confirm"), Dialogs.cannotUndo(Messages.get("banner.abort.lost")), " ",
            Messages.get("banner.abort.question")})) {
            return;
        }
        run(repo, () -> git.abortOperation(repo, current.kind()), "banner.abort.error");
    }

    private void run(Path repo, Runnable operation, String errorTitleKey) {
        busy = true;
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                operation.run();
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
                    if (e.getCause() instanceof GitMergeConflictException conflict) {
                        Dialogs.showWarning(MergeBanner.this, Messages.get("banner.stoppedAgain.title"),
                                Messages.format("banner.stoppedAgain", conflict.conflicts().size(),
                                        Dialogs.pathList(conflict.conflicts())));
                    } else {
                        Dialogs.showError(MergeBanner.this, Messages.get(errorTitleKey), e.getCause());
                    }
                }
                afterwards.run();
            }
        }.execute();
    }

    // For tests.
    JLabel titleLabel() {
        return title;
    }

    JTextArea hintLabel() {
        return hint;
    }

    JButton finishButton() {
        return finish;
    }

    JButton abortButton() {
        return abort;
    }

    List<JButton> buttons() {
        return List.of(finish, abort);
    }
}
