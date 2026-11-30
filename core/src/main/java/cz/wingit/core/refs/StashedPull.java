package cz.wingit.core.refs;

import java.util.List;

/**
 * How a pull with automatic stash ended (put the local changes aside, pull, bring them back).
 *
 * @param outcome   what happened
 * @param conflicts repository-relative paths with conflicts ({@link Outcome#RESTORE_CONFLICTS},
 *                  {@link Outcome#PULL_CONFLICTS}), else empty
 * @param rebase    {@link Outcome#PULL_CONFLICTS} only: a rebase (not a merge) is in progress
 */
public record StashedPull(Outcome outcome, List<String> conflicts, boolean rebase) {

    /** The possible results. */
    public enum Outcome {
        /** Pulled, and the changes are back; the stash is gone. */
        RESTORED,
        /** Pulled, but the changes clash with what came: conflicts to resolve; the stash is kept as a copy. */
        RESTORE_CONFLICTS,
        /** Pulled, but the changes could not be brought back; they stay in the stash. */
        STASH_KEPT,
        /** The pull itself stopped with conflicts; the changes stay in the stash until it is finished. */
        PULL_CONFLICTS
    }

    /** Message of the stash this operation creates. */
    public static final String STASH_MESSAGE = "WinGit: automatic stash before pull";

    public StashedPull {
        conflicts = List.copyOf(conflicts);
    }

    /** A result that is not {@link Outcome#PULL_CONFLICTS}. */
    public StashedPull(Outcome outcome, List<String> conflicts) {
        this(outcome, conflicts, false);
    }
}
