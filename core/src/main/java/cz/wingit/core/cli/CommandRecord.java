package cz.wingit.core.cli;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;

/**
 * One {@code git} command that WinGit ran (or is running), as the Git command log shows it.
 *
 * @param id           number of the command, growing; an update of a running command keeps it
 * @param started      when the command was started
 * @param workDir      folder the command ran in; {@code null} for commands that need no repository
 * @param command      command line without WinGit's internal options, passwords and tokens masked,
 *                     e.g. {@code git push origin main}
 * @param automatic    started by WinGit itself (e.g. the background fetch), not by a click
 * @param state        running, or how it ended
 * @param exitCode     exit code of the process; -1 while running or if Git did not run
 * @param took         how long it ran; {@code null} while running
 * @param output       what Git printed (standard output, then error output), stripped, passwords and
 *                     tokens masked; for {@link State#NOT_STARTED} why it could not start
 * @param outputHidden the output is not kept because it may contain a password ({@code git credential})
 */
public record CommandRecord(long id, Instant started, Path workDir, String command, boolean automatic,
                            State state, int exitCode, Duration took, String output, boolean outputHidden) {

    /** Where a command is. */
    public enum State {
        RUNNING, SUCCEEDED, FAILED,
        /** Stopped by WinGit (e.g. the user cancelled a fetch); the process was killed. */
        CANCELLED,
        /** Git (or WSL) could not be started. */
        NOT_STARTED
    }

    public boolean running() {
        return state == State.RUNNING;
    }

    CommandRecord finished(State newState, int newExitCode, Duration newTook, String newOutput) {
        return new CommandRecord(id, started, workDir, command, automatic, newState, newExitCode, newTook,
                outputHidden ? "" : newOutput, outputHidden);
    }
}
