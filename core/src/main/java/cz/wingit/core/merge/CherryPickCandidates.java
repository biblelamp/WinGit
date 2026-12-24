package cz.wingit.core.merge;

import java.util.List;
import java.util.Set;

import cz.wingit.core.log.CommitInfo;

/**
 * The commits of a branch that could be copied to the checked-out branch: those not in its history, newest
 * first, without merge commits (they cannot be copied).
 *
 * @param commits the newest of them, at most the limit asked for
 * @param copied  ids of those among {@code commits} whose changes the checked-out branch already has (copied
 *                before, e.g. by an earlier cherry-pick): copying them again would make no commit
 * @param more    there are older ones than {@code commits}
 */
public record CherryPickCandidates(List<CommitInfo> commits, Set<String> copied, boolean more) {

    public CherryPickCandidates {
        commits = List.copyOf(commits);
        copied = Set.copyOf(copied);
    }
}
