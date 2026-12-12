package cz.wingit.core.reflog;

import java.util.List;

import cz.wingit.core.status.FileChange;

/** What a reset does with the files besides moving the branch. */
public enum ResetMode {
    /** The changes of the commits leaving the branch stay staged ({@code --soft}). */
    SOFT("--soft"),
    /** They stay in the files, nothing is staged ({@code --mixed}). */
    MIXED("--mixed"),
    /** The files become those of the commit; uncommitted changes are lost ({@code --hard}). */
    HARD("--hard");

    private final String option;

    ResetMode(String option) {
        this.option = option;
    }

    /** Git's option for the mode. */
    public String option() {
        return option;
    }

    /**
     * The files whose uncommitted changes a {@link #HARD} reset loses for good: every changed file Git knows
     * (also one only staged, e.g. a new file added), but not untracked ones, which Git leaves alone. A rename in the
     * working tree only loses nothing: the original comes back and the file under the new name stays.
     */
    public static List<String> lostByHard(List<FileChange> changes) {
        return changes.stream()
                .filter(c -> !(c.staged() == null && c.untrackedFile()))
                .map(FileChange::path)
                .toList();
    }
}
