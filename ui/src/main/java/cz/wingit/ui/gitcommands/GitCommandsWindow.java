package cz.wingit.ui.gitcommands;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.WindowConstants;

import com.formdev.flatlaf.extras.FlatSVGUtils;
import com.formdev.flatlaf.util.UIScale;

import cz.wingit.core.cli.CommandLog;
import cz.wingit.core.cli.CommandRecord;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.FrameGeometry;
import cz.wingit.ui.common.SplitPanes;
import cz.wingit.ui.common.TitledPane;

/**
 * "Git Command Log": the {@code git} commands WinGit ran in this session, newest first, with the output of the
 * selected one. Updated while it is open. Reads done by JGit (status, history, diff) run no command; the hint
 * at the bottom says so.
 * <pre>
 * +---------------------------------------------------------+
 * | Commands      [x] Only this repository [filter] [Clear] |
 * | Time  Command                         Result      Took  |
 * +---------------------------------------------------------+
 * | Details: command, folder, exit code, output             |
 * |                            [Copy Command] [Copy Output] |
 * +---------------------------------------------------------+
 * | hint                                            [Close] |
 * +---------------------------------------------------------+
 * </pre>
 * One window for the whole application; opening it again brings it to front. Esc closes it. EDT only.
 */
public final class GitCommandsWindow extends JFrame {

    private static final long serialVersionUID = 1L;
    private static GitCommandsWindow open;

    private final transient CommandLog log;
    private final CommandsPane commandsPane = new CommandsPane();
    private final JTextField command = new JTextField();
    private final JLabel info = new JLabel(" ");
    private final JTextArea output = new JTextArea();
    private final JButton copyCommand = new JButton(Messages.get("gitCommands.copyCommand"));
    private final JButton copyOutput = new JButton(Messages.get("gitCommands.copyOutput"));
    private final transient SplitPanes splits = new SplitPanes();
    private final transient CommandLog.Listener listener;
    /** A reload of the log is queued on the EDT; more changes until then need no other one. */
    private final transient AtomicBoolean reloadQueued = new AtomicBoolean();
    /** The command whose details are shown; {@code null} if none. */
    private transient CommandRecord shown;

    private GitCommandsWindow(CommandLog log, Optional<Path> repository) {
        super(Messages.get("gitCommands.window.title"));
        this.log = log;
        setIconImages(FlatSVGUtils.createWindowIconImages("/cz/wingit/ui/icons/app/wingit.svg"));
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(560, 380));

        command.setEditable(false);
        command.setBorder(BorderFactory.createEmptyBorder());
        command.setOpaque(false);
        command.setFont(command.getFont().deriveFont(Font.BOLD));
        output.setEditable(false);
        Font font = UIManager.getFont("TextArea.font");
        output.setFont(new Font(Font.MONOSPACED, Font.PLAIN, font != null ? font.getSize() : 12));
        copyCommand.addActionListener(e -> copy(shown == null ? "" : shown.command()));
        copyOutput.addActionListener(e -> copy(shown == null ? "" : shown.output()));

        JPanel top = new JPanel(new BorderLayout(0, UIScale.scale(4)));
        top.setOpaque(false);
        top.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        top.add(command, BorderLayout.NORTH);
        top.add(info, BorderLayout.CENTER);
        JScrollPane outputScroll = new JScrollPane(output);
        JPanel copyButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, UIScale.scale(6), 0));
        copyButtons.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        copyButtons.add(copyCommand);
        copyButtons.add(copyOutput);
        JPanel detailsContent = new JPanel(new BorderLayout());
        detailsContent.add(top, BorderLayout.NORTH);
        detailsContent.add(outputScroll, BorderLayout.CENTER);
        detailsContent.add(copyButtons, BorderLayout.SOUTH);
        TitledPane details = new TitledPane(Messages.get("gitCommands.details.title"), detailsContent);

        JSplitPane main = splits.create("main", JSplitPane.VERTICAL_SPLIT, commandsPane, details, 320, 0.6);

        JLabel hint = new JLabel(Messages.get("gitCommands.hint"));
        hint.setForeground(UIManager.getColor("Label.disabledForeground"));
        JButton close = new JButton(Messages.get("gitCommands.close"));
        close.addActionListener(e -> dispose());
        JPanel south = new JPanel(new BorderLayout(UIScale.scale(12), 0));
        south.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        south.add(hint, BorderLayout.CENTER);
        south.add(close, BorderLayout.EAST);

        JPanel content = new JPanel(new BorderLayout());
        content.add(main, BorderLayout.CENTER);
        content.add(south, BorderLayout.SOUTH);
        setContentPane(content);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "closeGitCommands");
        getRootPane().getActionMap().put("closeGitCommands", new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                dispose();
            }
        });

        commandsPane.addSelectionListener(this::showDetails);
        commandsPane.addClearListener(log::clear);
        commandsPane.addCopyReportListener(() -> copy(report(commandsPane.shown())));
        listener = new CommandLog.Listener() {
            @Override
            public void changed(CommandRecord record) {
                queueReload();
            }

            @Override
            public void cleared() {
                queueReload();
            }
        };
        log.addListener(listener);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                log.removeListener(listener);
                if (open == GitCommandsWindow.this) {
                    open = null;
                }
            }
        });
        commandsPane.setRepository(repository);
        commandsPane.showRecords(log.records());
        commandsPane.selectNewest();
        showDetails(commandsPane.selected());
    }

    /**
     * Shows the Git command log next to {@code owner}, with "Only this repository" referring to
     * {@code repository}; a window already open is brought to front.
     */
    public static void open(Component owner, CommandLog log, Optional<Path> repository) {
        open(owner, log, repository, -1);
    }

    /**
     * Like {@link #open(Component, CommandLog, Optional)}, with the command of log number {@code select}
     * selected (-1: the selection is left as it is).
     */
    public static void open(Component owner, CommandLog log, Optional<Path> repository, long select) {
        if (open != null) {
            if (select >= 0) {
                open.commandsPane.select(select);
            }
            open.commandsPane.setRepository(repository);
            if ((open.getExtendedState() & Frame.ICONIFIED) != 0) {
                open.setExtendedState(open.getExtendedState() & ~Frame.ICONIFIED);
            }
            open.toFront();
            return;
        }
        GitCommandsWindow window = new GitCommandsWindow(log, repository);
        window.setSize(FrameGeometry.fitToScreen(UIScale.scale(1000), UIScale.scale(680)));
        window.setLocationRelativeTo(owner instanceof Window ? owner
                : owner == null ? null : SwingUtilities.getWindowAncestor(owner));
        open = window;
        if (select >= 0) {
            window.commandsPane.select(select);
        }
        window.setVisible(true);
    }

    /** The repository opened in the main window changed: "Only this repository" now refers to it. */
    public static void showRepository(Optional<Path> repository) {
        if (open != null) {
            open.commandsPane.setRepository(repository);
        }
    }

    CommandsPane commandsPane() {
        return commandsPane;
    }

    String shownOutput() {
        return output.getText();
    }

    /** Called on the thread that ran Git: reloads the log on the EDT, once for many changes in a row. */
    private void queueReload() {
        if (reloadQueued.compareAndSet(false, true)) {
            SwingUtilities.invokeLater(() -> {
                reloadQueued.set(false);
                if (isDisplayable()) {
                    commandsPane.showRecords(log.records());
                    showDetails(commandsPane.selected());
                }
            });
        }
    }

    private void showDetails(Optional<CommandRecord> selected) {
        CommandRecord record = selected.orElse(null);
        if (record != null && record.equals(shown)) {
            return; // unchanged: keep the scroll position of the output
        }
        shown = record;
        copyCommand.setEnabled(record != null);
        copyOutput.setEnabled(record != null && !record.output().isEmpty());
        if (record == null) {
            command.setText("");
            info.setText(" ");
            output.setText(Messages.get("gitCommands.details.placeholder"));
            output.setEnabled(false);
            return;
        }
        command.setText(record.command());
        command.setCaretPosition(0);
        info.setText(infoText(record));
        output.setEnabled(!record.output().isEmpty());
        output.setText(outputText(record));
        output.setCaretPosition(0);
    }

    /** "Folder: C:\repo · Exit code: 128 · 14:01:40, 3.0 s" (parts that apply). */
    static String infoText(CommandRecord record) {
        StringBuilder text = new StringBuilder(record.workDir() == null
                ? Messages.get("gitCommands.details.noFolder")
                : Messages.format("gitCommands.details.folder", record.workDir().toString()));
        if (record.state() == CommandRecord.State.SUCCEEDED || record.state() == CommandRecord.State.FAILED) {
            text.append("   ·   ").append(Messages.format("gitCommands.details.exitCode",
                    String.valueOf(record.exitCode())));
        } else {
            text.append("   ·   ").append(GitCommandsText.result(record));
        }
        text.append("   ·   ").append(GitCommandsText.time(record, ZoneId.systemDefault()));
        if (record.took() != null) {
            text.append(", ").append(GitCommandsText.took(record.took()));
        }
        return text.toString();
    }

    /**
     * The commands as text for a bug report, oldest first: each with its line, folder, result and time, then
     * what Git printed. Passwords and tokens are masked already.
     */
    static String report(List<CommandRecord> newestFirst) {
        StringBuilder text = new StringBuilder();
        for (int i = newestFirst.size() - 1; i >= 0; i--) {
            CommandRecord record = newestFirst.get(i);
            text.append(GitCommandsText.command(record)).append('\n').append(infoText(record)).append('\n');
            if (!record.output().isEmpty() || record.outputHidden()) {
                text.append(outputText(record)).append('\n');
            }
            text.append('\n');
        }
        return text.toString().strip() + '\n';
    }

    static String outputText(CommandRecord record) {
        if (record.outputHidden()) {
            return Messages.get("gitCommands.details.hiddenOutput");
        }
        if (!record.output().isEmpty()) {
            return record.output();
        }
        return Messages.get(record.running() ? "gitCommands.details.running" : "gitCommands.details.noOutput");
    }

    private static void copy(String text) {
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
    }
}
