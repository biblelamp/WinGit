package cz.wingit.core.reflog;

import java.time.Instant;

/**
 * One thing that moved a branch or HEAD, read from Git's reflog, with the commit the branch was at
 * before: going back there undoes the event.
 *
 * @param time          when it happened
 * @param kind          what happened
 * @param branch        the branch it moved (short name, e.g. {@code main} or {@code origin/main});
 *                      {@code null} when only HEAD moved (detached HEAD) or for a switch
 * @param from          for {@link Kind#SWITCH}: the branch (or commit) left; else {@code null}
 * @param target        what the event names: the branch switched to, what a reset moved to, the merged
 *                      branch; else {@code null}
 * @param text          the rest of Git's note: the commit message for commits, Git's whole note for
 *                      {@link Kind#OTHER}; may be empty
 * @param before        full id of the commit the branch (or HEAD) was at before the event
 * @param beforeSubject first line of that commit's message
 * @param lostCommits   how many commits from {@code before} back are on no branch, tag or stash any more
 *                      (only here they can still be found), counted up to {@link LostWorkReader#MAX_COUNTED}
 * @param dropped       the event left {@code before} behind: it is not in the history the branch (or HEAD) had
 *                      after it (a reset back, an amend, a rebase, a force push, a switch to another branch);
 *                      {@code false} when the branch only grew (a commit, a fast-forward, a merge)
 */
public record LostWorkEvent(Instant time, Kind kind, String branch, String from, String target, String text,
                            String before, String beforeSubject, int lostCommits, boolean dropped) {

    /** What moved the branch. */
    public enum Kind {
        /** A new commit. */
        COMMIT,
        /** The last commit was replaced by an amended one. */
        AMEND,
        /** The branch was moved to another commit (reset, or {@code branch --force}). */
        RESET,
        /** Another branch (or commit) was checked out. */
        SWITCH,
        /** Another branch was merged in. */
        MERGE,
        /** Commits were pulled from the server. */
        PULL,
        /** The branch's commits were rebased (also a pull with rebase). */
        REBASE,
        /** A commit was copied here by cherry-pick. */
        CHERRY_PICK,
        /** A commit was reverted. */
        REVERT,
        /** The branch on the server was replaced by a force push from here. */
        FORCE_PUSH,
        /** A fetch found the branch on the server replaced (someone force-pushed). */
        REMOTE_REWRITTEN,
        /** Anything else; {@code text} holds Git's note. */
        OTHER
    }

    /** Whether going back to {@code before} would bring back commits that are on no branch any more. */
    public boolean lost() {
        return lostCommits > 0;
    }

    /**
     * Whether this event is where commits got lost: it left them behind, and they are on no branch now. A later
     * commit on top of commits a reset then removed is lost too, but did not lose them itself.
     */
    public boolean causedLoss() {
        return dropped && lost();
    }

    /** Abbreviated id of {@code before} (7 characters). */
    public String beforeShortId() {
        return before.substring(0, Math.min(7, before.length()));
    }
}
