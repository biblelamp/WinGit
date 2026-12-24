package cz.wingit.core.merge;

/**
 * Whether a commit can be copied to the checked-out branch now, for the question before it.
 *
 * @param state  whether the cherry-pick is possible
 * @param branch the checked-out branch; {@code null} for a detached HEAD
 */
public record CherryPickCheck(State state, String branch) {

    /** Whether the commit can be cherry-picked. */
    public enum State {
        POSSIBLE,
        /** The commit is already in the history of the checked-out branch (HEAD). */
        ALREADY_IN_BRANCH,
        /** A merge commit: it has no changes of its own to copy, the branch is to be merged instead. */
        MERGE_COMMIT,
        /** Something is staged: Git refuses, and aborting later would throw the staged changes away. */
        STAGED_CHANGES,
        /** A merge, rebase, cherry-pick or revert waits to be finished. */
        OPERATION_IN_PROGRESS
    }
}
