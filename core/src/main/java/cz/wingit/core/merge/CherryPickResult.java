package cz.wingit.core.merge;

import java.util.List;

/**
 * How a cherry-pick ended.
 *
 * @param nothingToCopy the branch already has the changes of the commit: no commit was made, nothing changed
 * @param conflicts     files with conflicts; not empty: the cherry-pick waits for them to be resolved (then
 *                      continue or abort it)
 * @param busyFiles     files another program kept open, so Git could not update them
 */
public record CherryPickResult(boolean nothingToCopy, List<String> conflicts, List<String> busyFiles) {

    public CherryPickResult {
        conflicts = List.copyOf(conflicts);
        busyFiles = List.copyOf(busyFiles);
    }
}
