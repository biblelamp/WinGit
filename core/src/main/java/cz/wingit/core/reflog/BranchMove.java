package cz.wingit.core.reflog;

/**
 * What moving the checked-out branch to another commit would do, for the warning before it.
 *
 * @param branch    the checked-out branch; {@code null} with a detached HEAD (nothing to move)
 * @param state     whether the move is possible now
 * @param leaving   commits now in the branch that would no longer be in it, counted up to
 *                  {@link LostWorkReader#MAX_COUNTED}
 * @param coming    commits that would come into the branch, counted the same way
 * @param pushed    the branch's current commit is already on the server: after the move it can only be
 *                  pushed with replacing (force push) if commits leave it
 */
public record BranchMove(String branch, State state, int leaving, int coming, boolean pushed) {

    /** Whether the branch can be moved. */
    public enum State {
        POSSIBLE,
        /** HEAD is not on a branch. */
        DETACHED,
        /** A merge, rebase, cherry-pick or revert waits to be finished. */
        OPERATION_IN_PROGRESS,
        /** The branch already is at the commit. */
        ALREADY_THERE
    }
}
