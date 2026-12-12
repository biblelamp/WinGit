package cz.wingit.core.status;

import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.eclipse.jgit.api.Status;
import org.eclipse.jgit.api.errors.CanceledException;
import org.eclipse.jgit.diff.ContentSource;
import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.diff.RenameDetector;
import org.eclipse.jgit.dircache.DirCacheIterator;
import org.eclipse.jgit.lib.NullProgressMonitor;
import org.eclipse.jgit.lib.ObjectReader;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.treewalk.FileTreeIterator;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.eclipse.jgit.treewalk.filter.PathFilterGroup;

/**
 * Finds files moved or renamed in the working tree only, which {@code git status} shows as a deleted file plus an
 * untracked one: a pair whose paths differ only in letter case (on Windows the same file; Git compares the case of
 * Latin letters only), or whose contents are similar enough. Only files deleted with nothing staged and untracked
 * files are compared.
 */
public final class WorkingTreeRenames {

    /**
     * With more untracked files only the letter case of names is compared: their contents are not read. Status is
     * read again after every change on disk, so this keeps it fast also with e.g. a build folder not ignored.
     */
    static final int MAX_UNTRACKED_COMPARED = 300;

    /**
     * Similar (not equal) contents are compared only for up to this many deleted × untracked pairs, as
     * {@link RenameDetector#setRenameLimit} counts them (its square); beyond, only equal contents pair up.
     */
    static final int SIMILARITY_LIMIT = 16;

    private WorkingTreeRenames() {
    }

    /** New path to original path, for each rename in the working tree; empty if there is nothing to pair. */
    public static Map<String, String> find(Repository repository, Status status) throws IOException {
        Set<String> deleted = new TreeSet<>(status.getMissing());
        deleted.removeAll(status.getAdded());
        deleted.removeAll(status.getChanged());
        deleted.removeAll(status.getConflicting());
        Set<String> untracked = new TreeSet<>(status.getUntracked());
        if (deleted.isEmpty() || untracked.isEmpty()) {
            return Map.of();
        }
        Map<String, String> renames = new LinkedHashMap<>();
        Map<String, String> deletedByLowerCase = new HashMap<>();
        for (String path : deleted) {
            deletedByLowerCase.putIfAbsent(path.toLowerCase(Locale.ROOT), path);
        }
        for (String path : untracked) {
            String original = deletedByLowerCase.remove(path.toLowerCase(Locale.ROOT));
            if (original != null) {
                renames.put(path, original);
            }
        }
        deleted.removeAll(renames.values());
        untracked.removeAll(renames.keySet());
        if (!deleted.isEmpty() && !untracked.isEmpty() && untracked.size() <= MAX_UNTRACKED_COMPARED) {
            renames.putAll(bySimilarContent(repository, deleted, untracked));
        }
        return renames;
    }

    /** Compares the index version of each deleted file with the untracked files, as Git compares renames. */
    private static Map<String, String> bySimilarContent(Repository repository, Set<String> deleted,
                                                        Set<String> untracked) throws IOException {
        Set<String> paths = new TreeSet<>(deleted);
        paths.addAll(untracked);
        Map<String, String> renames = new HashMap<>();
        try (ObjectReader reader = repository.newObjectReader(); TreeWalk walk = new TreeWalk(repository, reader)) {
            walk.setRecursive(true);
            walk.addTree(new DirCacheIterator(repository.readDirCache()));
            walk.addTree(new FileTreeIterator(repository));
            walk.setFilter(PathFilterGroup.createFromStrings(paths));
            RenameDetector detector = new RenameDetector(repository);
            detector.setRenameLimit(SIMILARITY_LIMIT);
            detector.addAll(DiffEntry.scan(walk));
            ContentSource.Pair contents = new ContentSource.Pair(ContentSource.create(reader),
                    ContentSource.create(new FileTreeIterator(repository)));
            for (DiffEntry entry : detector.compute(contents, NullProgressMonitor.INSTANCE)) {
                if (entry.getChangeType() == DiffEntry.ChangeType.RENAME
                        && deleted.contains(entry.getOldPath()) && untracked.contains(entry.getNewPath())) {
                    renames.put(entry.getNewPath(), entry.getOldPath());
                }
            }
        } catch (CanceledException e) {
            throw new IllegalStateException("Rename detection cannot be cancelled here", e); // no-op monitor
        }
        return renames;
    }
}
