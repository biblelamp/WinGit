package cz.wingit.core.merge;

import java.util.List;

/**
 * How a merge with automatic stash ended (put the local changes aside, merge, bring them back).
 *
 * @param outcome   what happened
 * @param merge     how the merge itself ended
 * @param conflicts repository-relative paths with conflicts ({@link Outcome#RESTORE_CONFLICTS},
 *                  {@link Outcome#MERGE_CONFLICTS}), else empty
 */
public record StashedMerge(Outcome outcome, MergeResult merge, List<String> conflicts) {

    /** The possible results. */
    public enum Outcome {
        /** Merged (or nothing to merge), and the changes are back; the stash is gone. */
        RESTORED,
        /** Merged, but the changes clash with what came: conflicts to resolve; the stash is kept as a copy. */
        RESTORE_CONFLICTS,
        /** Merged, but the changes could not be brought back; they stay in the stash. */
        STASH_KEPT,
        /** The merge itself stopped with conflicts; the changes stay in the stash until it is finished. */
        MERGE_CONFLICTS
    }

    /** Message of the stash this operation creates. */
    public static final String STASH_MESSAGE = "WinGit: automatic stash before merge";

    public StashedMerge {
        conflicts = List.copyOf(conflicts);
    }
}
