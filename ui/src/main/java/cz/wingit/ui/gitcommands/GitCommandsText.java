package cz.wingit.ui.gitcommands;

import java.time.Duration;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import cz.wingit.core.cli.CommandRecord;
import cz.wingit.ui.Messages;

/** Texts of the Git command log: time, result and duration of a command, the status bar line. */
public final class GitCommandsText {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private GitCommandsText() {
    }

    /** When the command started, e.g. {@code 14:02:11}. */
    static String time(CommandRecord record, ZoneId zone) {
        return TIME.format(record.started().atZone(zone));
    }

    /** The command line, with "(automatic)" if WinGit started it by itself. */
    static String command(CommandRecord record) {
        return record.automatic() ? record.command() + "  " + Messages.get("gitCommands.automatic")
                : record.command();
    }

    /** "OK", "Error 128", "Running…", "Cancelled" or "Not started". */
    static String result(CommandRecord record) {
        switch (record.state()) {
            case RUNNING:
                return Messages.get("gitCommands.result.running");
            case SUCCEEDED:
                return Messages.get("gitCommands.result.ok");
            case FAILED:
                return Messages.format("gitCommands.result.failed", String.valueOf(record.exitCode()));
            case CANCELLED:
                return Messages.get("gitCommands.result.cancelled");
            case NOT_STARTED:
            default:
                return Messages.get("gitCommands.result.notStarted");
        }
    }

    /** How long it ran, e.g. "45 ms" or "1.4 s"; empty while it runs. */
    static String took(Duration took) {
        if (took == null) {
            return "";
        }
        long millis = took.toMillis();
        if (millis < 1000) {
            return Messages.format("gitCommands.took.ms", String.valueOf(millis));
        }
        return Messages.format("gitCommands.took.s",
                String.format(Messages.language().locale(), "%.1f", millis / 1000.0));
    }

    /** The status bar line about {@code record}: running, or how it ended. */
    public static String status(CommandRecord record) {
        if (record.running()) {
            return Messages.format("status.command.running", record.command());
        }
        String result = record.state() == CommandRecord.State.SUCCEEDED
                ? Messages.format("status.command.okTook", result(record), took(record.took()))
                : result(record);
        return Messages.format("status.command", record.command(), result);
    }
}
