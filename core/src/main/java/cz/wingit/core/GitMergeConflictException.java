package cz.wingit.core;

import java.util.List;

/**
 * A pull downloaded the new commits but stopped while joining them with the local ones: some files have
 * conflicts to resolve. The repository is left in the middle of the merge (or rebase).
 */
public final class GitMergeConflictException extends GitException {

    private static final long serialVersionUID = 1L;

    private final List<String> conflicts;
    private final boolean rebase;

    public GitMergeConflictException(List<String> conflicts, boolean rebase, Throwable cause) {
        super("The pull stopped with conflicts in " + conflicts.size() + " file(s)", cause);
        this.conflicts = List.copyOf(conflicts);
        this.rebase = rebase;
    }

    /** Repository-relative paths with conflicts. */
    public List<String> conflicts() {
        return conflicts;
    }

    /** {@code true} if the pull rebases ({@code pull.rebase}), so a rebase (not a merge) is in progress. */
    public boolean rebase() {
        return rebase;
    }
}
