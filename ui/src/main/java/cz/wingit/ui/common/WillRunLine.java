package cz.wingit.ui.common;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.util.ColorFunctions;
import com.formdev.flatlaf.util.UIScale;

import cz.wingit.ui.Messages;

/**
 * The Git logo and "Will run:" over the choices' Git commands, which the dialog's main button runs: each
 * command on its own line in a monospaced font, in the normal text colour on a rounded code plate, so it is
 * easy to notice.
 * Long commands wrap; a button copies them. The same commands appear in the Git command log afterwards.
 * EDT only.
 */
public final class WillRunLine extends JPanel {

    private static final long serialVersionUID = 1L;

    /** Commands wider than this (unscaled pixels) wrap, so a dialog does not grow past the screen. */
    private static final int MAX_WIDTH = 520;
    private static final String INDENT = "    ";
    private static final int COPIED_MILLIS = 1500;

    private final List<String> commands = new ArrayList<>();

    public WillRunLine() {
        super(new GridBagLayout());
        setOpaque(false);
    }

    public WillRunLine(List<String> commands) {
        this();
        setCommands(commands);
    }

    /** Shows {@code commands} (in the order they run). */
    public void setCommands(List<String> commands) {
        this.commands.clear();
        this.commands.addAll(commands);
        removeAll();
        JLabel label = new JLabel(Messages.get("common.willRun"), Icons.git(), JLabel.LEADING);
        label.setIconTextGap(UIScale.scale(5));
        label.setForeground(UIManager.getColor("Label.disabledForeground"));
        Font monospaced = new Font(Font.MONOSPACED, Font.PLAIN, label.getFont().getSize());
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.FIRST_LINE_START;
        c.gridx = 0;
        c.gridy = 0;
        c.weightx = 1;
        add(label, c);
        CodePlate plate = new CodePlate();
        GridBagConstraints line = new GridBagConstraints();
        line.anchor = GridBagConstraints.FIRST_LINE_START;
        line.gridx = 0;
        line.gridy = 0;
        line.weightx = 1;
        FontMetrics metrics = label.getFontMetrics(monospaced);
        for (String command : commands) {
            for (String part : wrap(command, UIScale.scale(MAX_WIDTH), metrics::stringWidth)) {
                JLabel text = new JLabel(part);
                text.setFont(monospaced);
                plate.add(text, line);
                line.gridy++;
            }
        }
        GridBagConstraints button = new GridBagConstraints();
        button.anchor = GridBagConstraints.FIRST_LINE_END;
        button.gridx = 1;
        button.gridy = 0;
        button.gridheight = Math.max(1, line.gridy);
        button.insets = new Insets(0, UIScale.scale(6), 0, 0);
        plate.add(copyButton(), button);
        c.gridy = 1;
        c.insets = new Insets(UIScale.scale(3), 0, 0, 0);
        add(plate, c);
        revalidate();
        repaint();
    }

    /** Copies the commands, one per line, and shows a check mark for a moment. */
    private JButton copyButton() {
        JButton copy = new JButton(Icons.copy());
        copy.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
        copy.setFocusable(false);
        String tooltip = Messages.get("common.willRun.copy");
        copy.setToolTipText(tooltip);
        copy.getAccessibleContext().setAccessibleName(tooltip);
        copy.addActionListener(e -> {
            Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(String.join("\n", commands)), null);
            copy.setIcon(Icons.copied());
            copy.setToolTipText(Messages.get("common.willRun.copied"));
            Timer back = new Timer(COPIED_MILLIS, done -> {
                copy.setIcon(Icons.copy());
                copy.setToolTipText(tooltip);
            });
            back.setRepeats(false);
            back.start();
        });
        return copy;
    }

    /**
     * {@code command} in lines no wider than {@code maxWidth}: broken between words, continuation lines indented;
     * a word wider than a line on its own is broken inside.
     */
    static List<String> wrap(String command, int maxWidth, ToIntFunction<String> textWidth) {
        List<String> lines = new ArrayList<>();
        if (textWidth.applyAsInt(command) <= maxWidth) {
            lines.add(command);
            return lines;
        }
        StringBuilder current = new StringBuilder();
        for (String word : command.split(" ")) {
            String prefix = lines.isEmpty() ? "" : INDENT;
            String candidate = current.length() == 0 ? prefix + word : current + " " + word;
            if (textWidth.applyAsInt(candidate) <= maxWidth) {
                current.setLength(0);
                current.append(candidate);
                continue;
            }
            if (current.length() > 0) {
                lines.add(current.toString());
                current.setLength(0);
                prefix = INDENT;
            }
            String rest = prefix + word;
            while (textWidth.applyAsInt(rest) > maxWidth && rest.length() > INDENT.length() + 1) {
                int cut = rest.length() - 1;
                while (cut > INDENT.length() + 1 && textWidth.applyAsInt(rest.substring(0, cut)) > maxWidth) {
                    cut--;
                }
                lines.add(rest.substring(0, cut));
                rest = INDENT + rest.substring(cut);
            }
            current.append(rest);
        }
        if (current.length() > 0) {
            lines.add(current.toString());
        }
        return lines;
    }

    /** Shows {@code command} alone. */
    public void setCommand(String command) {
        setCommands(List.of(command));
    }

    /** The commands shown. */
    public List<String> commands() {
        return List.copyOf(commands);
    }

    /** A rounded plate a shade off the dialog background, with a thin border, like code in documentation. */
    private static final class CodePlate extends JPanel {

        private static final long serialVersionUID = 1L;

        CodePlate() {
            super(new GridBagLayout());
            setOpaque(false);
            setBorder(new EmptyBorder(UIScale.scale(4), UIScale.scale(8), UIScale.scale(4), UIScale.scale(8)));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                float arc = UIScale.scale(8f);
                RoundRectangle2D shape = new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1f, getHeight() - 1f,
                        arc, arc);
                g2.setColor(plateColor());
                g2.fill(shape);
                g2.setColor(UIManager.getColor("Component.borderColor"));
                g2.draw(shape);
            } finally {
                g2.dispose();
            }
            super.paintComponent(g);
        }

        private static Color plateColor() {
            Color background = UIManager.getColor("Panel.background");
            return FlatLaf.isLafDark() ? ColorFunctions.lighten(background, 0.05f)
                    : ColorFunctions.darken(background, 0.04f);
        }
    }
}
