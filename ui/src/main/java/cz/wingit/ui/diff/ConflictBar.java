package cz.wingit.ui.diff;

import java.awt.BorderLayout;
import java.awt.FlowLayout;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;

import cz.wingit.core.merge.ConflictFile;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.SeparatorBorder;

/**
 * Above the conflict view: what to do with the whole file — take one side's version, mark it as resolved as
 * it is, or open it in an editor. Hidden unless a file with a conflict is shown.
 */
final class ConflictBar extends JPanel {

    private static final long serialVersionUID = 1L;

    private final JLabel text = new JLabel();
    private final JButton takeTarget = new JButton();
    private final JButton takeSource = new JButton();
    private final JButton markResolved = new JButton(Messages.get("diff.conflict.markResolved"));
    private final JButton openEditor = new JButton(Messages.get("diff.conflict.openEditor"));

    ConflictBar() {
        super(new BorderLayout(0, 4));
        setBorder(BorderFactory.createCompoundBorder(SeparatorBorder.bottom(0, 0),
                BorderFactory.createEmptyBorder(4, 6, 4, 6)));
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        buttons.add(takeTarget);
        buttons.add(takeSource);
        buttons.add(markResolved);
        buttons.add(openEditor);
        add(text, BorderLayout.NORTH);
        add(buttons, BorderLayout.CENTER);
        markResolved.setToolTipText(Messages.get("diff.conflict.markResolved.tooltip"));
        openEditor.setToolTipText(Messages.get("diff.conflict.openEditor.tooltip"));
        setVisible(false);
    }

    /** What the buttons do. */
    interface Actions {
        /** @param target {@code true} for the target (left) side, {@code false} for the source (right) side */
        void takeSide(boolean target);

        void markResolved();

        void openEditor();
    }

    void setActions(Actions actions) {
        takeTarget.addActionListener(e -> actions.takeSide(true));
        takeSource.addActionListener(e -> actions.takeSide(false));
        markResolved.addActionListener(e -> actions.markResolved());
        openEditor.addActionListener(e -> actions.openEditor());
    }

    /** Shows the bar for {@code file}; {@code target} and {@code source} name its two sides. */
    void show(ConflictFile file, String target, String source) {
        configureSide(takeTarget, file.inTarget(), target);
        configureSide(takeSource, file.inSource(), source);
        openEditor.setEnabled(file.onDisk());
        text.setText(explanation(file, target, source));
        setVisible(true);
    }

    private static void configureSide(JButton button, boolean exists, String side) {
        button.setText(Messages.format(exists ? "diff.conflict.wholeSide" : "diff.conflict.deleteLikeSide", side));
        button.setToolTipText(Messages.format(exists ? "diff.conflict.wholeSide.tooltip"
                : "diff.conflict.deleteLikeSide.tooltip", side));
    }

    /** One line saying what the file's conflict is and how to resolve it. */
    static String explanation(ConflictFile file, String target, String source) {
        if (!file.inTarget()) {
            return Messages.format("diff.conflict.deletedIn", target, source);
        }
        if (!file.inSource()) {
            return Messages.format("diff.conflict.deletedIn", source, target);
        }
        if (file.binary() || file.tooLarge()) {
            return Messages.get("diff.conflict.binary");
        }
        int count = file.conflictCount();
        return count == 0 ? Messages.get("diff.conflict.noMarkers")
                : Messages.format("diff.conflict.places", count, target, source);
    }

    // For tests.
    JLabel textLabel() {
        return text;
    }

    JButton takeTargetButton() {
        return takeTarget;
    }

    JButton takeSourceButton() {
        return takeSource;
    }

    JButton markResolvedButton() {
        return markResolved;
    }
}
