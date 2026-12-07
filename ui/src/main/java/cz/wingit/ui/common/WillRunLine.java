package cz.wingit.ui.common;

import java.awt.Color;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;

import com.formdev.flatlaf.util.UIScale;

import cz.wingit.ui.Messages;

/**
 * "Will run: git ..." under the choices of a dialog: the Git commands the dialog's main button runs, dimmed,
 * each on its own line in a monospaced font. The same command appears in the Git command log afterwards.
 * EDT only.
 */
public final class WillRunLine extends JPanel {

    private static final long serialVersionUID = 1L;

    private final List<String> commands = new ArrayList<>();
    private final Color dimmed = UIManager.getColor("Label.disabledForeground");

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
        JLabel label = new JLabel(Messages.get("common.willRun"));
        label.setForeground(dimmed);
        Font font = label.getFont();
        Font monospaced = new Font(Font.MONOSPACED, Font.PLAIN, font.getSize());
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.FIRST_LINE_START;
        c.gridx = 0;
        c.gridy = 0;
        add(label, c);
        c.gridx = 1;
        c.weightx = 1;
        c.insets = new Insets(0, UIScale.scale(6), 0, 0);
        for (String command : commands) {
            JLabel line = new JLabel(command);
            line.setForeground(dimmed);
            line.setFont(monospaced);
            add(line, c);
            c.gridy++;
        }
        revalidate();
        repaint();
    }

    /** Shows {@code command} alone. */
    public void setCommand(String command) {
        setCommands(List.of(command));
    }

    /** The commands shown. */
    public List<String> commands() {
        return List.copyOf(commands);
    }
}
