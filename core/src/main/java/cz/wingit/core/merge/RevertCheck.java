package cz.wingit.core.merge;

/**
 * Whether a commit can be reverted now, for the question before it.
 *
 * @param state whether the revert is possible
 * @param merge the commit is a merge: its first parent is kept as the main line ({@code -m 1}), so what came in
 *              by the merge is undone
 */
public record RevertCheck(State state, boolean merge) {

    /** Whether the commit can be reverted. */
    public enum State {
        POSSIBLE,
        /** The commit is not in the history of the checked-out branch (HEAD). */
        NOT_IN_BRANCH,
        /** A merge, rebase, cherry-pick or revert waits to be finished. */
        OPERATION_IN_PROGRESS
    }
}
