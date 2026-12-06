package cz.wingit.ui.main;

import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import cz.wingit.core.cli.CommandLog;
import cz.wingit.core.cli.CommandRecord;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.SeparatorBorder;
import cz.wingit.ui.gitcommands.GitCommandsText;

/**
 * Single-line status bar at the bottom of the main window: the last Git command the user started (not the
 * automatic ones, e.g. the background fetch) and how it ended; a command still running after a moment is
 * shown as running. A click opens the Git command log.
 */
public final class StatusBar extends JPanel {

    private static final long serialVersionUID = 1L;
    /** A command is shown as running only after this time, so quick ones do not flicker. */
    static final int RUNNING_DELAY_MS = 400;

    private final JLabel message = new JLabel(Messages.get("status.ready"));
    /** The newest command started by the user; written on Git's threads, read on the EDT. */
    private final transient AtomicReference<CommandRecord> latest = new AtomicReference<>();
    private final Timer runningTimer = new Timer(RUNNING_DELAY_MS, e -> showLatest(true));

    /** A status bar that only says "Ready". */
    public StatusBar() {
        super(new BorderLayout());
        setBorder(SeparatorBorder.top(2, 6));
        add(message, BorderLayout.WEST);
        runningTimer.setRepeats(false);
    }

    /** Shows the commands of {@code log}; a click runs {@code openLog} (on the EDT). */
    public StatusBar(CommandLog log, Runnable openLog) {
        this();
        message.setToolTipText(Messages.get("status.command.tooltip"));
        message.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        message.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) {
                    openLog.run();
                }
            }
        });
        log.addListener(new CommandLog.Listener() {
            @Override
            public void changed(CommandRecord record) {
                if (record.automatic()) {
                    return;
                }
                latest.accumulateAndGet(record, (old, now) -> old == null || now.id() >= old.id() ? now : old);
                SwingUtilities.invokeLater(() -> showLatest(false));
            }

            @Override
            public void cleared() {
                latest.set(null);
                SwingUtilities.invokeLater(() -> message.setText(Messages.get("status.ready")));
            }
        });
    }

    public void setMessage(String text) {
        message.setText(text);
    }

    String message() {
        return message.getText();
    }

    /** @param delayed the running delay is over */
    private void showLatest(boolean delayed) {
        CommandRecord record = latest.get();
        if (record == null) {
            return;
        }
        if (!record.running()) {
            runningTimer.stop();
            message.setText(GitCommandsText.status(record));
        } else if (delayed) {
            message.setText(GitCommandsText.status(record));
        } else {
            runningTimer.restart();
        }
    }
}
