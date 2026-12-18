package cz.wingit.core.log;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.eclipse.jgit.lib.BranchConfig;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.lib.RefDatabase;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevObject;
import org.eclipse.jgit.revwalk.RevSort;
import org.eclipse.jgit.revwalk.RevWalk;

/**
 * Reads the newest commits reachable from HEAD with JGit, stopping after {@code limit}
 * (the whole history is never loaded), together with the branch/tag labels of each commit.
 * <p>
 * Commits are ordered by commit time, newest first (streamed; a topological sort would have to
 * read the whole history first). Commits a push of the current branch would send are marked as unpushed
 * ({@link #toPush}).
 * The commits of the current branch's upstream that the branch does not have yet (fetched, not
 * pulled) are included too and marked as unpulled.
 */
public final class LogReader {

    private static final Comparator<RefLabel> LABEL_ORDER = Comparator
            .comparing(RefLabel::kind)
            .thenComparing(label -> !label.current())
            .thenComparing(RefLabel::name, String.CASE_INSENSITIVE_ORDER);

    private LogReader() {
    }

    /** Newest first; empty for a repository without commits. */
    public static List<CommitInfo> recent(Repository repository, int limit) throws IOException {
        if (limit <= 0) {
            throw new IllegalArgumentException("limit must be positive: " + limit);
        }
        ObjectId head = repository.resolve(Constants.HEAD);
        if (head == null) {
            return List.of();
        }
        Map<ObjectId, List<RefLabel>> labels = labels(repository);
        ObjectId upstream = upstream(repository);
        Set<ObjectId> unpushed = toPush(repository, head, upstream, limit);
        Set<ObjectId> unpulled = upstream == null ? Set.of() : unpulled(repository, head, upstream, limit);
        List<CommitInfo> commits = new ArrayList<>(limit);
        try (RevWalk walk = new RevWalk(repository)) {
            walk.sort(RevSort.COMMIT_TIME_DESC);
            walk.markStart(walk.parseCommit(head));
            if (!unpulled.isEmpty()) {
                walk.markStart(walk.parseCommit(upstream));
            }
            for (RevCommit commit : walk) {
                if (commits.size() == limit) {
                    break;
                }
                List<String> parents = new ArrayList<>(commit.getParentCount());
                for (RevCommit parent : commit.getParents()) {
                    parents.add(parent.getName());
                }
                commits.add(new CommitInfo(
                        commit.getName(),
                        parents,
                        commit.getShortMessage(),
                        commit.getAuthorIdent().getName(),
                        commit.getAuthorIdent().getWhenAsInstant(),
                        labels.getOrDefault(commit.getId(), List.of()),
                        unpushed.contains(commit.getId()),
                        unpulled.contains(commit.getId()),
                        commit.getAuthorIdent().getEmailAddress()));
            }
        }
        return commits;
    }

    /**
     * Full messages (trimmed) of the newest non-merge commits on HEAD, newest first, without
     * duplicates; at most {@code limit} messages, looking at no more than {@code 20 * limit} commits.
     */
    public static List<String> recentMessages(Repository repository, int limit) throws IOException {
        ObjectId head = repository.resolve(Constants.HEAD);
        if (head == null || limit <= 0) {
            return List.of();
        }
        Set<String> messages = new LinkedHashSet<>();
        int scanned = 0;
        try (RevWalk walk = new RevWalk(repository)) {
            walk.sort(RevSort.COMMIT_TIME_DESC);
            walk.markStart(walk.parseCommit(head));
            for (RevCommit commit : walk) {
                if (messages.size() == limit || ++scanned > 20 * limit) {
                    break;
                }
                String message = commit.getFullMessage().strip();
                if (commit.getParentCount() <= 1 && !message.isEmpty()) {
                    messages.add(message);
                }
            }
        }
        return List.copyOf(messages);
    }

    /**
     * Number of commits a push of the checked-out branch would send, counted up to {@code max}: those on
     * HEAD but not on its upstream (as last fetched), as {@code git status} counts them, even if they are
     * on another remote branch (e.g. after merging main into release). Without an upstream (detached HEAD,
     * a branch not pushed yet): the commits on no remote-tracking branch ({@link CommitInfo#unpushed()}).
     * 0 without commits or without any remote-tracking branch.
     */
    public static int unpushedCount(Repository repository, int max) throws IOException {
        ObjectId head = repository.resolve(Constants.HEAD);
        if (head == null) {
            return 0;
        }
        return toPush(repository, head, upstream(repository), max).size();
    }

    /**
     * Commits a push of a branch at {@code tip} would send, at most {@code limit}: with an {@code upstream}
     * those not on it ({@code tip --not upstream}, also when another remote branch has them, e.g. after
     * merging main into release), otherwise those on no remote-tracking branch ({@link #unpushed}).
     */
    static Set<ObjectId> toPush(Repository repository, ObjectId tip, ObjectId upstream, int limit)
            throws IOException {
        return upstream == null ? unpushed(repository, tip, limit) : unpulled(repository, upstream, tip, limit);
    }

    /** Whether {@code commit} is on any remote-tracking branch, i.e. was pushed or fetched. */
    public static boolean isOnRemoteBranch(Repository repository, ObjectId commit) throws IOException {
        try (RevWalk walk = new RevWalk(repository)) {
            RevCommit target = walk.parseCommit(commit);
            for (Ref ref : repository.getRefDatabase().getRefsByPrefix(Constants.R_REMOTES)) {
                if (ref.isSymbolic() || ref.getObjectId() == null) {
                    continue;
                }
                RevObject tip = walk.peel(walk.parseAny(ref.getObjectId()));
                if (tip instanceof RevCommit remoteCommit && walk.isMergedInto(target, remoteCommit)) {
                    return true;
                }
                walk.reset();
            }
        }
        return false;
    }

    /**
     * Number of commits on the upstream of the checked-out branch (as last fetched) that are not on
     * HEAD, counted up to {@code max}. 0 without upstream, with a detached HEAD or without commits.
     */
    public static int unpulledCount(Repository repository, int max) throws IOException {
        ObjectId head = repository.resolve(Constants.HEAD);
        ObjectId upstream = upstream(repository);
        return head == null || upstream == null ? 0 : unpulled(repository, head, upstream, max).size();
    }

    /** The commit of the checked-out branch's remote-tracking upstream, {@code null} if none. */
    private static ObjectId upstream(Repository repository) throws IOException {
        String branch = repository.getBranch();
        if (branch == null || ObjectId.isId(branch)) {
            return null;
        }
        return upstream(repository, branch);
    }

    /** The commit of local {@code branch}'s (short name) remote-tracking upstream, {@code null} if none. */
    static ObjectId upstream(Repository repository, String branch) throws IOException {
        String tracking = new BranchConfig(repository.getConfig(), branch).getRemoteTrackingBranch();
        if (tracking == null) {
            return null;
        }
        Ref ref = repository.exactRef(tracking);
        return ref == null ? null : ref.getObjectId();
    }

    /** Commits reachable from {@code upstream} but not from {@code head} ({@code upstream --not HEAD}), at most {@code limit}. */
    static Set<ObjectId> unpulled(Repository repository, ObjectId head, ObjectId upstream, int limit)
            throws IOException {
        Set<ObjectId> result = new HashSet<>();
        try (RevWalk walk = new RevWalk(repository)) {
            walk.markStart(walk.parseCommit(upstream));
            walk.markUninteresting(walk.parseCommit(head));
            for (RevCommit commit : walk) {
                if (result.size() == limit) {
                    break;
                }
                result.add(commit.toObjectId());
            }
        }
        return result;
    }

    /**
     * Commits reachable from HEAD but from no remote-tracking branch ({@code HEAD --not --remotes}),
     * at most {@code limit}. The walk stops where the remote branches join the history, so it only
     * visits the local commits plus a small boundary, not the whole history.
     */
    static Set<ObjectId> unpushed(Repository repository, ObjectId head, int limit) throws IOException {
        List<Ref> remotes = repository.getRefDatabase().getRefsByPrefix(Constants.R_REMOTES);
        Set<ObjectId> result = new HashSet<>();
        try (RevWalk walk = new RevWalk(repository)) {
            boolean anyRemote = false;
            for (Ref ref : remotes) {
                if (ref.isSymbolic() || ref.getObjectId() == null) {
                    continue;
                }
                RevObject target = walk.peel(walk.parseAny(ref.getObjectId()));
                if (target instanceof RevCommit remoteCommit) {
                    walk.markUninteresting(remoteCommit);
                    anyRemote = true;
                }
            }
            if (!anyRemote) {
                return result;
            }
            walk.markStart(walk.parseCommit(head));
            for (RevCommit commit : walk) {
                if (result.size() == limit) {
                    break;
                }
                result.add(commit.toObjectId());
            }
        }
        return result;
    }

    static Map<ObjectId, List<RefLabel>> labels(Repository repository) throws IOException {
        Map<ObjectId, List<RefLabel>> labels = new HashMap<>();
        RefDatabase refs = repository.getRefDatabase();
        String head = repository.getFullBranch();

        if (head != null && ObjectId.isId(head)) {
            add(labels, ObjectId.fromString(head), new RefLabel(Constants.HEAD, RefLabel.Kind.DETACHED_HEAD, true));
        }
        for (Ref ref : refs.getRefsByPrefix(Constants.R_HEADS)) {
            add(labels, ref.getObjectId(), new RefLabel(Repository.shortenRefName(ref.getName()),
                    RefLabel.Kind.LOCAL_BRANCH, ref.getName().equals(head)));
        }
        for (Ref ref : refs.getRefsByPrefix(Constants.R_REMOTES)) {
            if (!ref.isSymbolic()) {
                add(labels, ref.getObjectId(), new RefLabel(Repository.shortenRefName(ref.getName()),
                        RefLabel.Kind.REMOTE_BRANCH, false));
            }
        }
        for (Ref ref : refs.getRefsByPrefix(Constants.R_TAGS)) {
            Ref peeled = refs.peel(ref);
            ObjectId target = peeled.getPeeledObjectId() != null ? peeled.getPeeledObjectId() : ref.getObjectId();
            add(labels, target, new RefLabel(Repository.shortenRefName(ref.getName()), RefLabel.Kind.TAG, false));
        }
        labels.values().forEach(list -> list.sort(LABEL_ORDER));
        return labels;
    }

    private static void add(Map<ObjectId, List<RefLabel>> labels, ObjectId target, RefLabel label) {
        if (target != null) {
            labels.computeIfAbsent(target, id -> new ArrayList<>()).add(label);
        }
    }
}
