package cz.wingit.core.refs;

/**
 * A local branch.
 *
 * @param name         short name, e.g. {@code feature/login}
 * @param upstream     short name of the tracked remote branch (e.g. {@code origin/main}), or {@code null}
 * @param ahead        commits on this branch not in the upstream (0 without upstream)
 * @param behind       commits in the upstream not on this branch (0 without upstream)
 * @param current      whether this branch is checked out
 * @param upstreamGone the branch still tracks {@code upstream}, but it is no longer on the server (deleted
 *                     there, as the last fetch saw); {@code ahead} and {@code behind} are 0 then
 */
public record LocalBranch(String name, String upstream, int ahead, int behind, boolean current,
                          boolean upstreamGone) {

    /** A branch whose upstream (if any) is on the server. */
    public LocalBranch(String name, String upstream, int ahead, int behind, boolean current) {
        this(name, upstream, ahead, behind, current, false);
    }
}
