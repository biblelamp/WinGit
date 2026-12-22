package cz.wingit.core.log;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.treewalk.TreeWalk;

import cz.wingit.core.status.ChangeType;

/**
 * Reads what a stash holds. Git keeps a stash as a commit whose first parent is the commit it was made on, with
 * the working tree of that moment as its tree; new (untracked) files, if stashed, are in a commit of their own,
 * its third parent, which has no parent.
 */
public final class StashReader {

    private StashReader() {
    }

    /** The files the stash {@code stashId} changed, new ones included, sorted by path. */
    public static List<CommitFile> files(Repository repository, ObjectId stashId) throws IOException {
        try (RevWalk walk = new RevWalk(repository)) {
            RevCommit stash = walk.parseCommit(stashId);
            RevCommit base = walk.parseCommit(stash.getParent(0));
            List<CommitFile> files = new ArrayList<>(CommitReader.files(repository, base, stash));
            RevCommit untracked = untracked(walk, stash);
            if (untracked != null) {
                Set<String> known = new HashSet<>();
                files.forEach(f -> known.add(f.path()));
                try (TreeWalk tree = new TreeWalk(repository)) {
                    tree.addTree(untracked.getTree());
                    tree.setRecursive(true);
                    while (tree.next()) {
                        if (known.add(tree.getPathString())) {
                            files.add(new CommitFile(tree.getPathString(), ChangeType.ADDED));
                        }
                    }
                }
            }
            files.sort(Comparator.comparing(CommitFile::path));
            return files;
        }
    }

    /** The commit with the stashed new files, {@code null} if they were not stashed. */
    public static RevCommit untracked(RevWalk walk, RevCommit stash) throws IOException {
        return stash.getParentCount() > 2 ? walk.parseCommit(stash.getParent(2)) : null;
    }
}
