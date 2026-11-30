package cz.wingit.core;

/**
 * A push, pull or fetch cannot even start because the repository is not set up for it: no remote,
 * no upstream branch, no branch checked out, ...
 */
public final class GitRemoteSetupException extends GitException {

    private static final long serialVersionUID = 1L;

    /** What is missing. */
    public enum Problem {
        /** The repository has no remote at all. */
        NO_REMOTE,
        /** Several remotes and none is obviously the one to use. */
        SEVERAL_REMOTES,
        /** The remote has no URL. */
        NO_URL,
        /** The current branch does not track a branch on the server (pull). */
        NO_UPSTREAM,
        /** No branch is checked out (HEAD is detached). */
        DETACHED_HEAD
    }

    private final Problem problem;
    private final String branch;
    private final String remote;

    /**
     * @param branch the current branch, if it matters
     * @param remote the remote, if it matters
     */
    public GitRemoteSetupException(Problem problem, String branch, String remote, String message) {
        super(message);
        this.problem = problem;
        this.branch = branch;
        this.remote = remote;
    }

    public Problem problem() {
        return problem;
    }

    /** The current branch, {@code null} if not known or not relevant. */
    public String branch() {
        return branch;
    }

    /** The remote, {@code null} if not known or not relevant. */
    public String remote() {
        return remote;
    }
}
