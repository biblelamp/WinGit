package cz.wingit.core.log;

import java.io.IOException;
import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.treewalk.filter.AndTreeFilter;
import org.eclipse.jgit.treewalk.filter.PathFilterGroup;
import org.eclipse.jgit.treewalk.filter.TreeFilter;

import cz.wingit.core.GitCancelledException;

/**
 * The commits that changed a file or folder, as {@code git log <revision> -- <path>} lists them (merges that
 * took the path unchanged from a parent are left out). For the path filter of the history window.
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
     * Ids of the commits reachable from {@code revision} that changed {@code path} (a file, or anything in a
     * folder). Reads every commit's tree: call off the EDT; stops when the thread is interrupted.
     *
     * @param path a path as {@link #normalize} returns it
     * @throws GitCancelledException if the thread is interrupted
     */
    public static Set<String> commitsChanging(Repository repository, String revision, String path)
            throws IOException {
        Set<String> ids = new HashSet<>();
        ObjectId start = repository.resolve(revision);
        if (start == null) {
            return ids; // no commit yet
        }
        try (RevWalk walk = new RevWalk(repository)) {
            walk.markStart(walk.parseCommit(start));
            walk.setTreeFilter(AndTreeFilter.create(PathFilterGroup.createFromStrings(path), TreeFilter.ANY_DIFF));
            walk.setRewriteParents(false); // only the commits are needed, not a graph of them
            for (RevCommit commit : walk) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new GitCancelledException();
                }
                ids.add(commit.name().toLowerCase(Locale.ROOT));
            }
        }
        return ids;
    }
}
