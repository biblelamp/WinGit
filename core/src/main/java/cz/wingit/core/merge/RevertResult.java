package cz.wingit.core.merge;

import java.util.List;

/**
 * How a revert ended.
 *
 * @param conflicts files with conflicts; not empty: the revert waits for them to be resolved (then continue or
 *                  abort it)
 * @param busyFiles files another program kept open, so Git could not update them
 */
public record RevertResult(List<String> conflicts, List<String> busyFiles) {

    public RevertResult {
        conflicts = List.copyOf(conflicts);
        busyFiles = List.copyOf(busyFiles);
    }
}
