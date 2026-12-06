package cz.wingit.ui.reset;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.io.File;
import java.util.List;
import java.util.Optional;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import cz.wingit.core.log.CommitInfo;
import cz.wingit.core.reflog.BranchMove;
import cz.wingit.core.reflog.LostWorkReader;
import cz.wingit.core.reflog.ResetMode;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Dialogs;

/**
 * "Reset Branch": says where the checked-out branch goes and what leaves it, and asks what to do with the changes
 * in the files: keep them unstaged (mixed, the default), keep them staged (soft) or delete them (hard). For hard
 * it lists the files whose uncommitted changes would be lost and asks to confirm that first. A dimmed line
 * above the buttons shows the Git command the chosen mode runs.
 */
final class ResetDialog extends JDialog {

    private static final long serialVersionUID = 1L;
    /** Longer commit messages are cut so the dialog keeps its width. */
    private static final int MESSAGE_LENGTH = 60;

    private final JRadioButton mixed = new JRadioButton(Messages.get("reset.mode.mixed"), true);
    private final JRadioButton soft = new JRadioButton(Messages.get("reset.mode.soft"));
    private final JRadioButton hard = new JRadioButton(Messages.get("reset.mode.hard"));
    private final JCheckBox understood = new JCheckBox(Messages.get("reset.hard.understood"));
    private final JButton resetButton = new JButton(Messages.get("reset.button"));
    /** The Git command of the chosen mode, e.g. {@code git reset --mixed 3f2a1c0}. */
    private final JLabel willRun = new JLabel();
    private final transient String targetShortId;
    private final transient List<String> hardLosses;
    private transient ResetMode result;

    ResetDialog(Window owner, BranchMove move, CommitInfo target, List<String> hardLosses) {
        super(owner, Messages.get("reset.title"), ModalityType.APPLICATION_MODAL);
        this.hardLosses = List.copyOf(hardLosses);
        this.targetShortId = target.shortId();
        Dialogs.showAppIcon(this);
        setContentPane(createContent(move, target));
        ButtonGroup group = new ButtonGroup();
        group.add(mixed);
        group.add(soft);
        group.add(hard);
        mixed.addActionListener(e -> update());
        soft.addActionListener(e -> update());
        hard.addActionListener(e -> update());
        understood.addActionListener(e -> update());
        resetButton.addActionListener(e -> {
            result = mode();
            dispose();
        });
        getRootPane().setDefaultButton(resetButton);
        getRootPane().registerKeyboardAction(e -> dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        update();
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    /** Shows the dialog; returns the chosen mode, unless cancelled. */
    static Optional<ResetMode> show(Component parent, BranchMove move, CommitInfo target, List<String> hardLosses) {
        ResetDialog dialog = new ResetDialog(SwingUtilities.getWindowAncestor(parent), move, target, hardLosses);
        dialog.setVisible(true);
        return Optional.ofNullable(dialog.result);
    }

    /** The mode chosen now. */
    ResetMode mode() {
        return hard.isSelected() ? ResetMode.HARD : soft.isSelected() ? ResetMode.SOFT : ResetMode.MIXED;
    }

    JRadioButton hardButton() {
        return hard;
    }

    JCheckBox understoodBox() {
        return understood;
    }

    JButton resetButton() {
        return resetButton;
    }

    /** The command shown above the buttons. */
    String willRunCommand() {
        return willRun.getText();
    }

    /** What the top of the dialog says: where the branch goes, what leaves or comes, the server. */
    static String summary(BranchMove move, CommitInfo target) {
        StringBuilder text = new StringBuilder(Messages.format(
                move.state() == BranchMove.State.ALREADY_THERE ? "reset.summary.same" : "reset.summary",
                move.branch(), target.shortId(), subject(target)));
        if (move.leaving() > 0) {
            text.append('\n').append(Messages.format("reset.leaving", count(move.leaving())));
        }
        if (move.coming() > 0) {
            text.append('\n').append(Messages.format("reset.coming", count(move.coming())));
        }
        if (move.leaving() > 0 && move.pushed()) {
            text.append('\n').append(Messages.get("reset.pushed"));
        }
        return text.toString();
    }

    private static String count(int commits) {
        return commits >= LostWorkReader.MAX_COUNTED ? commits + "+" : Integer.toString(commits);
    }

    private static String subject(CommitInfo commit) {
        String message = commit.message().strip();
        int line = message.indexOf('\n');
        if (line >= 0) {
            message = message.substring(0, line).strip();
        }
        return message.length() > MESSAGE_LENGTH
                ? message.substring(0, MESSAGE_LENGTH - 1).stripTrailing() + "…" : message;
    }

    private JPanel createContent(BranchMove move, CommitInfo target) {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(12, 12, 0, 12));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.LINE_START;
        form.add(Dialogs.wrapped(summary(move, target)), c);

        c.gridy++;
        c.insets = new Insets(14, 0, 4, 0);
        JLabel question = new JLabel(Messages.get("reset.question"));
        question.setFont(question.getFont().deriveFont(Font.BOLD));
        form.add(question, c);

        addOption(form, c, mixed, "reset.mode.mixed.description");
        addOption(form, c, soft, "reset.mode.soft.description");
        addOption(form, c, hard, hardLosses.isEmpty() ? "reset.mode.hard.description.clean"
                : "reset.mode.hard.description");
        if (!hardLosses.isEmpty()) {
            c.gridy++;
            c.insets = new Insets(2, indent(), 0, 0);
            JTextArea files = Dialogs.wrapped(Dialogs.pathList(hardLosses.stream()
                    .map(path -> path.replace('/', File.separatorChar)).toList()));
            form.add(files, c);
            c.gridy++;
            c.insets = new Insets(4, indent() - 4, 0, 0);
            form.add(understood, c);
        }

        c.gridy++;
        c.insets = new Insets(16, 0, 0, 0);
        form.add(willRunLine(), c);

        JButton cancel = new JButton(Messages.get("reset.cancel"));
        cancel.addActionListener(e -> dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.setBorder(BorderFactory.createEmptyBorder(14, 12, 12, 12));
        buttons.add(resetButton);
        buttons.add(cancel);

        JPanel root = new JPanel(new BorderLayout());
        root.add(form, BorderLayout.CENTER);
        root.add(buttons, BorderLayout.SOUTH);
        return root;
    }

    /** "Will run: git reset ..." in dimmed text, the command in a monospaced font. */
    private JPanel willRunLine() {
        JLabel label = new JLabel(Messages.get("reset.willRun"));
        Color dimmed = UIManager.getColor("Label.disabledForeground");
        label.setForeground(dimmed);
        willRun.setForeground(dimmed);
        Font font = label.getFont();
        willRun.setFont(new Font(Font.MONOSPACED, Font.PLAIN, font.getSize()));
        JPanel line = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        line.add(label);
        line.add(Box.createHorizontalStrut(6));
        line.add(willRun);
        return line;
    }

    private static void addOption(JPanel form, GridBagConstraints c, JRadioButton button, String descriptionKey) {
        c.gridy++;
        c.insets = new Insets(6, 0, 0, 0);
        form.add(button, c);
        c.gridy++;
        c.insets = new Insets(0, indent(), 0, 0);
        JTextArea description = Dialogs.wrapped(Messages.get(descriptionKey));
        description.setForeground(UIManager.getColor("Label.disabledForeground"));
        form.add(description, c);
    }

    /** Descriptions line up with the text of the radio buttons. */
    private static int indent() {
        return UIManager.getIcon("RadioButton.icon") == null ? 24
                : UIManager.getIcon("RadioButton.icon").getIconWidth() + 8;
    }

    /** Hard needs the confirmation when it would lose changes; the checkbox only counts for hard. */
    private void update() {
        understood.setEnabled(hard.isSelected());
        willRun.setText("git reset " + mode().option() + " " + targetShortId);
        resetButton.setEnabled(!hard.isSelected() || hardLosses.isEmpty() || understood.isSelected());
    }
}
