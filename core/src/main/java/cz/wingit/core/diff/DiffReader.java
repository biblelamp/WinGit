package cz.wingit.core.diff;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.List;

import org.eclipse.jgit.diff.RawText;
import org.eclipse.jgit.dircache.DirCache;
import org.eclipse.jgit.dircache.DirCacheEntry;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.FileMode;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.ObjectLoader;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.treewalk.FileTreeIterator;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.eclipse.jgit.treewalk.TreeWalk.OperationType;
import org.eclipse.jgit.treewalk.WorkingTreeIterator;
import org.eclipse.jgit.treewalk.filter.PathFilter;

import cz.wingit.core.diff.FileVersion.Source;
import cz.wingit.core.log.CommitFile;
import cz.wingit.core.log.StashReader;
import cz.wingit.core.status.ChangeType;
import cz.wingit.core.status.FileChange;
import cz.wingit.core.text.RepositoryEncoding;
import cz.wingit.core.text.TextDecoding;

/**
 * Reads the two versions of a changed file with JGit and compares them.
 * <ul>
 *   <li>unstaged change: index (left) vs working tree (right);</li>
 *   <li>staged-only change: HEAD vs index;</li>
 *   <li>conflict: HEAD vs working tree (with conflict markers).</li>
 * </ul>
 * The working tree version goes through Git's "clean" conversion (core.autocrlf, .gitattributes),
 * exactly as {@code git add} would see it, so line endings are never normalized by us.
 */
public final class DiffReader {

    /** Larger versions are not shown. */
    public static final long MAX_BYTES = 5L * 1024 * 1024;

    private DiffReader() {
    }

    public static FileDiff read(Repository repository, FileChange change) throws IOException {
        Source leftSource;
        Source rightSource;
        if (change.unstaged() == ChangeType.CONFLICTED) {
            leftSource = Source.HEAD;
            rightSource = Source.WORKING_TREE;
        } else if (change.unstaged() != null) {
            leftSource = Source.INDEX;
            rightSource = Source.WORKING_TREE;
        } else {
            leftSource = Source.HEAD;
            rightSource = Source.INDEX;
        }
        // A rename compares the original file (in HEAD when staged, in the index when only in the working tree)
        // with the moved one.
        boolean fromOriginal = change.originalPath() != null
                && (leftSource == Source.HEAD || change.unstaged() == ChangeType.RENAMED);
        String leftPath = fromOriginal ? change.originalPath() : change.path();
        FileVersion left = version(repository, leftPath, leftSource);
        FileVersion right = version(repository, change.path(), rightSource);
        return compare(change.path(), left, right);
    }

    /**
     * A file changed by a commit: its version in the first parent of the commit (left; missing for a
     * root commit or an added file) and in the commit itself (right; missing for a deleted file).
     */
    public static FileDiff readCommit(Repository repository, String commitId, CommitFile file) throws IOException {
        ObjectId id = repository.resolve(commitId + "^{commit}");
        if (id == null) {
            throw new IOException("Unknown commit " + commitId);
        }
        try (RevWalk walk = new RevWalk(repository)) {
            RevCommit commit = walk.parseCommit(id);
            RevCommit parent = commit.getParentCount() > 0 ? walk.parseCommit(commit.getParent(0)) : null;
            FileVersion left = parent == null ? FileVersion.missing(Source.PARENT)
                    : fromTree(repository, file.parentPath(), parent.getTree(), Source.PARENT)
                            .inRevision(parent.getName());
            FileVersion right = fromTree(repository, file.path(), commit.getTree(), Source.COMMIT)
                    .inRevision(commit.getName());
            return compare(file.path(), left, right);
        }
    }

    /**
     * A file of stash {@code stashId} ({@link cz.wingit.core.log.StashReader#files}): its version in the commit
     * the stash was made on vs the stashed one; a stashed new file is read from the stash's own commit for them.
     */
    public static FileDiff readStash(Repository repository, ObjectId stashId, CommitFile file) throws IOException {
        try (RevWalk walk = new RevWalk(repository)) {
            RevCommit stash = walk.parseCommit(stashId);
            RevCommit base = walk.parseCommit(stash.getParent(0));
            FileVersion left = fromTree(repository, file.parentPath(), base.getTree(), Source.STASH_BASE)
                    .inRevision(base.getName());
            FileVersion right = fromTree(repository, file.path(), stash.getTree(), Source.STASH);
            RevCommit untracked = StashReader.untracked(walk, stash);
            if (!right.exists() && untracked != null) {
                right = fromTree(repository, file.path(), untracked.getTree(), Source.STASH);
            }
            return compare(file.path(), left, right);
        }
    }

    private static FileDiff compare(String path, FileVersion left, FileVersion right) {
        boolean comparable = !left.binary() && !right.binary() && !left.tooLarge() && !right.tooLarge();
        List<DiffRow> rows = comparable
                ? SideBySide.compute(left.comparableText(), right.comparableText())
                : List.of();
        return new FileDiff(path, left, right, rows);
    }

    static FileVersion version(Repository repository, String path, Source source) throws IOException {
        switch (source) {
            case HEAD:
                return fromHead(repository, path);
            case INDEX:
                return fromIndex(repository, path);
            case WORKING_TREE:
            default:
                return fromWorkingTree(repository, path);
        }
    }

    private static FileVersion fromHead(Repository repository, String path) throws IOException {
        ObjectId tree = repository.resolve(Constants.HEAD + "^{tree}");
        if (tree == null) {
            return FileVersion.missing(Source.HEAD); // no commits yet
        }
        return fromTree(repository, path, tree, Source.HEAD);
    }

    private static FileVersion fromTree(Repository repository, String path, ObjectId tree, Source source)
            throws IOException {
        try (TreeWalk walk = TreeWalk.forPath(repository, path, tree)) {
            if (walk == null) {
                return FileVersion.missing(source);
            }
            if (walk.getFileMode(0) == FileMode.GITLINK) {
                return submodule(source, walk.getObjectId(0));
            }
            return fromBlob(repository, source, walk.getObjectId(0));
        }
    }

    private static FileVersion fromIndex(Repository repository, String path) throws IOException {
        DirCache index = repository.readDirCache();
        DirCacheEntry entry = index.getEntry(path);
        if (entry == null) {
            return FileVersion.missing(Source.INDEX);
        }
        if (entry.getFileMode() == FileMode.GITLINK) {
            return submodule(Source.INDEX, entry.getObjectId());
        }
        return fromBlob(repository, Source.INDEX, entry.getObjectId());
    }

    private static FileVersion fromWorkingTree(Repository repository, String path) throws IOException {
        try (TreeWalk walk = new TreeWalk(repository)) {
            walk.setOperationType(OperationType.CHECKIN_OP);
            walk.addTree(new FileTreeIterator(repository));
            walk.setFilter(PathFilter.create(path));
            walk.setRecursive(true);
            while (walk.next()) {
                if (!walk.getPathString().equals(path)) {
                    continue;
                }
                WorkingTreeIterator entry = walk.getTree(0, WorkingTreeIterator.class);
                if (entry.getEntryLength() > MAX_BYTES) {
                    return new FileVersion(Source.WORKING_TREE, true, null, false, true);
                }
                try (InputStream in = entry.openEntryStream()) {
                    return decode(Source.WORKING_TREE, in.readAllBytes(),
                            RepositoryEncoding.fallback(repository));
                }
            }
            return FileVersion.missing(Source.WORKING_TREE);
        }
    }

    private static FileVersion fromBlob(Repository repository, Source source, ObjectId blob) throws IOException {
        ObjectLoader loader = repository.open(blob, Constants.OBJ_BLOB);
        if (loader.getSize() > MAX_BYTES) {
            return new FileVersion(source, true, null, false, true);
        }
        return decode(source, loader.getCachedBytes(Integer.MAX_VALUE), RepositoryEncoding.fallback(repository));
    }

    private static FileVersion submodule(Source source, ObjectId commit) {
        return new FileVersion(source, true, "Subproject commit " + commit.name() + "\n", false, false);
    }

    private static FileVersion decode(Source source, byte[] bytes, Charset fallback) {
        if (RawText.isBinary(bytes)) {
            return new FileVersion(source, true, null, true, false);
        }
        return new FileVersion(source, true, TextDecoding.decode(bytes, fallback), false, false);
    }
}
