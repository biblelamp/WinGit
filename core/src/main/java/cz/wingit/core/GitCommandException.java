package cz.wingit.core;

/**
 * A {@code git} process finished with a non-zero exit code.
 */
public final class GitCommandException extends GitException {

    private static final long serialVersionUID = 1L;

    private final String command;
    private final int exitCode;
    private final String stderr;
    private final long logId;

    public GitCommandException(String command, int exitCode, String stderr) {
        this(command, exitCode, stderr, -1);
    }

    /** @param logId number of the command in the Git command log; -1 if not logged */
    public GitCommandException(String command, int exitCode, String stderr, long logId) {
        super("'" + command + "' failed with exit code " + exitCode
                + (stderr.isBlank() ? "" : ": " + stderr.strip()));
        this.command = command;
        this.exitCode = exitCode;
        this.stderr = stderr;
        this.logId = logId;
    }

    public String command() {
        return command;
    }

    public int exitCode() {
        return exitCode;
    }

    /** Number of the command in the Git command log ({@code CommandRecord.id()}); -1 if not logged. */
    public long logId() {
        return logId;
    }

    /** Raw error output of the process (may be empty). */
    public String stderr() {
        return stderr;
    }
}
