package cz.wingit.core.status;

/**
 * Kind of change of a file, either in the index (staged) or in the working tree (unstaged).
 */
public enum ChangeType {
    ADDED,
    MODIFIED,
    DELETED,
    /**
     * Moved or renamed (see {@link FileChange#originalPath()}): staged, or only in the working tree, where Git itself
     * shows a deleted file and an untracked one.
     */
    RENAMED,
    UNTRACKED,
    CONFLICTED
}
