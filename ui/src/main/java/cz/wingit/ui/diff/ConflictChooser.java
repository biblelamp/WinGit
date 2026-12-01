package cz.wingit.ui.diff;

import java.awt.FlowLayout;
import java.awt.Insets;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.UIManager;

import com.formdev.flatlaf.FlatClientProperties;

import cz.wingit.core.merge.ConflictText;
import cz.wingit.ui.Messages;

/**
 * The buttons above one conflict of the conflict view: keep the left (target) lines, both, or the right
 * (source) lines.
 */
final class ConflictChooser extends JPanel {

    private static final long serialVersionUID = 1L;

    private final JButton target;
    private final JButton both;
    private final JButton source;

    ConflictChooser(int index, String targetName, String sourceName, DiffView.ConflictChoiceListener listener) {
        super(new FlowLayout(FlowLayout.CENTER, 2, 0));
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UIManager.getColor("Component.borderColor")),
                BorderFactory.createEmptyBorder(0, 2, 0, 2)));
        setBackground(UIManager.getColor("Panel.background"));
        target = button(Messages.format("diff.conflict.takeTarget", targetName),
                Messages.format("diff.conflict.takeTarget.tooltip", targetName));
        both = button(Messages.get("diff.conflict.takeBoth"),
                Messages.format("diff.conflict.takeBoth.tooltip", targetName, sourceName));
        source = button(Messages.format("diff.conflict.takeSource", sourceName),
                Messages.format("diff.conflict.takeSource.tooltip", sourceName));
        target.addActionListener(e -> listener.choose(index, ConflictText.Choice.OURS));
        both.addActionListener(e -> listener.choose(index, ConflictText.Choice.BOTH));
        source.addActionListener(e -> listener.choose(index, ConflictText.Choice.THEIRS));
        add(target);
        add(both);
        add(source);
    }

    private static JButton button(String text, String tooltip) {
        JButton button = new JButton(text);
        button.setToolTipText(tooltip);
        button.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
        button.putClientProperty(FlatClientProperties.STYLE_CLASS, "small");
        button.setMargin(new Insets(0, 6, 0, 6));
        button.setFocusable(false);
        return button;
    }

    // For tests.
    JButton targetButton() {
        return target;
    }

    JButton bothButton() {
        return both;
    }

    JButton sourceButton() {
        return source;
    }
}
