package cz.wingit.core.status;

import java.util.List;
import java.util.Objects;

/**
 * A changed file of the working tree.
 *
 * @param path         repository-relative path with {@code /} separators (as Git reports it)
 * @param staged       change recorded in the index relative to HEAD, or {@code null}
 * @param unstaged     change in the working tree relative to the index, or {@code null}
 * @param originalPath for a {@link ChangeType#RENAMED rename}, the path it had: in HEAD for a staged one, in the
 *                     index for one only in the working tree; otherwise {@code null}
 */
public record FileChange(String path, ChangeType staged, ChangeType unstaged, String originalPath) {

    public FileChange {
        Objects.requireNonNull(path, "path");
        if (staged == null && unstaged == null) {
            throw new IllegalArgumentException("Unchanged file: " + path);
        }
        if ((staged == ChangeType.RENAMED || unstaged == ChangeType.RENAMED) != (originalPath != null)) {
            throw new IllegalArgumentException("Original path must be given exactly for a rename: " + path);
        }
        if (unstaged == ChangeType.RENAMED && staged != null) {
            throw new IllegalArgumentException("A rename in the working tree has nothing staged: " + path);
        }
    }

    /** A change that is not a rename. */
    public FileChange(String path, ChangeType staged, ChangeType unstaged) {
        this(path, staged, unstaged, null);
    }

    /** A staged rename from {@code originalPath}, possibly changed again in the working tree. */
    public static FileChange renamed(String originalPath, String path, ChangeType unstaged) {
        return new FileChange(path, ChangeType.RENAMED, unstaged, Objects.requireNonNull(originalPath));
    }

    /**
     * A file moved or renamed in the working tree only: {@code originalPath} is deleted there and {@code path} is
     * not tracked yet. Git itself shows the two separately until both are staged.
     */
    public static FileChange renamedInWorkingTree(String originalPath, String path) {
        return new FileChange(path, null, ChangeType.RENAMED, Objects.requireNonNull(originalPath));
    }

    /** The file at {@link #path()} is not tracked: an untracked file, or the new name of a rename in the working tree. */
    public boolean untrackedFile() {
        return unstaged == ChangeType.UNTRACKED || unstaged == ChangeType.RENAMED;
    }

    /** All paths this change touches: the original path of a rename first, then {@link #path()}. */
    public List<String> paths() {
        return originalPath == null ? List.of(path) : List.of(originalPath, path);
    }

    /** Last path segment. */
    public String fileName() {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /** Parent folder ({@code /}-separated), empty for files in the repository root. */
    public String directory() {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? "" : path.substring(0, slash);
    }
}
