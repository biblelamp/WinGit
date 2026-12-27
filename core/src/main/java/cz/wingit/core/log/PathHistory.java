package cz.wingit.core.log;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.eclipse.jgit.diff.DiffConfig;
import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.lib.FileMode;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.FollowFilter;
import org.eclipse.jgit.revwalk.RenameCallback;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.eclipse.jgit.treewalk.filter.AndTreeFilter;
import org.eclipse.jgit.treewalk.filter.PathFilterGroup;
import org.eclipse.jgit.treewalk.filter.TreeFilter;

import cz.wingit.core.GitCancelledException;

/**
 * The commits that changed a file or folder, as {@code git log <revision> -- <path>} lists them (merges that
 * took the path unchanged from a parent are left out). The history of a file goes on before it was renamed or
 * moved, as with {@code git log --follow}. For the path filter of the history window.
 */
public final class PathHistory {

    private PathHistory() {
    }

    /**
     * {@code path} as Git names paths in the repository: {@code /} separated, without {@code ./}, leading or
     * trailing slashes; empty if nothing is left or it leaves the repository ({@code ..}).
     */
    public static Optional<String> normalize(String path) {
        if (path == null) {
            return Optional.empty();
        }
        String normalized = path.strip().replace('\\', '/');
        while (normalized.startsWith("./")) {
            normalized = normalized.substring(2);
        }
        normalized = normalized.replaceAll("/+", "/");
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        if (normalized.isEmpty() || normalized.equals(".") || ("/" + normalized + "/").contains("/../")) {
            return Optional.empty();
        }
        return Optional.of(normalized);
    }

    /**
     * The commits reachable from {@code revision} that changed {@code path}, newest first: id (lower case) to
     * the path the change was made under. For a file (in {@code revision}) commits made before it was renamed
     * or moved are found too, with its earlier path; for a folder, or a path {@code revision} does not have,
     * every value is {@code path}. Reads every commit's tree: call off the EDT; stops when the thread is
     * interrupted.
     *
     * @param path a path as {@link #normalize} returns it
     * @throws GitCancelledException if the thread is interrupted
     */
    public static Map<String, String> commitsChanging(Repository repository, String revision, String path)
            throws IOException {
        Map<String, String> commits = new LinkedHashMap<>();
        ObjectId start = repository.resolve(revision);
        if (start == null) {
            return commits; // no commit yet
        }
        try (RevWalk walk = new RevWalk(repository)) {
            RevCommit tip = walk.parseCommit(start);
            walk.markStart(tip);
            // the names of the file, newest first; the walk may look a few commits ahead, so which one a commit
            // has is checked in its tree rather than taken from the order of the renames
            List<String> names = new ArrayList<>(List.of(path));
            boolean file = isFile(repository, tip, path);
            if (file) {
                FollowFilter follow = FollowFilter.create(path, repository.getConfig().get(DiffConfig.KEY));
                follow.setRenameCallback(new RenameCallback() {
                    @Override
                    public void renamed(DiffEntry entry) {
                        if (!names.contains(entry.getOldPath())) {
                            names.add(entry.getOldPath());
                        }
                    }
                });
                walk.setTreeFilter(follow);
            } else {
                walk.setTreeFilter(AndTreeFilter.create(PathFilterGroup.createFromStrings(path),
                        TreeFilter.ANY_DIFF));
            }
            walk.setRewriteParents(false); // only the commits are needed, not a graph of them
            for (RevCommit commit : walk) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new GitCancelledException();
                }
                commits.put(commit.name().toLowerCase(Locale.ROOT),
                        file ? nameIn(repository, walk, commit, names) : path);
            }
        }
        return commits;
    }

    /**
     * The first of {@code names} that {@code commit} has; if none (the commit deleted the file), the one its
     * first parent has; the oldest name if that fails too.
     */
    private static String nameIn(Repository repository, RevWalk walk, RevCommit commit, List<String> names)
            throws IOException {
        Optional<String> name = firstIn(repository, commit, names);
        if (name.isEmpty() && commit.getParentCount() > 0) {
            name = firstIn(repository, walk.parseCommit(commit.getParent(0)), names);
        }
        return name.orElse(names.get(names.size() - 1));
    }

    private static Optional<String> firstIn(Repository repository, RevCommit commit, List<String> names)
            throws IOException {
        for (String name : names) {
            try (TreeWalk entry = TreeWalk.forPath(repository, name, commit.getTree())) {
                if (entry != null) {
                    return Optional.of(name);
                }
            }
        }
        return Optional.empty();
    }

    /** True if {@code path} is a file (not a folder or submodule) in {@code commit}. */
    private static boolean isFile(Repository repository, RevCommit commit, String path) throws IOException {
        try (TreeWalk entry = TreeWalk.forPath(repository, path, commit.getTree())) {
            if (entry == null) {
                return false;
            }
            return (entry.getFileMode(0).getBits() & FileMode.TYPE_MASK) == FileMode.TYPE_FILE;
        }
    }
}
