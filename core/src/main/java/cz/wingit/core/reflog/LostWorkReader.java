package cz.wingit.core.reflog;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.eclipse.jgit.errors.IncorrectObjectTypeException;
import org.eclipse.jgit.errors.MissingObjectException;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.lib.ReflogEntry;
import org.eclipse.jgit.lib.ReflogReader;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevObject;
import org.eclipse.jgit.revwalk.RevWalk;

import cz.wingit.core.reflog.LostWorkEvent.Kind;

/**
 * Reads what moved the branches and HEAD from Git's reflogs (newest first) and finds the commits that are on
 * no branch, tag or stash any more: after a reset, an amend, a rebase or a force push they can only be found
 * here, and Git deletes them after a while (by default about 30 days).
 * <p>
 * Sources: the reflogs of the local branches, of HEAD (switches and work on a detached HEAD; entries the
 * branch's own reflog already has are left out, as are the single steps of a rebase) and of the
 * remote-tracking branches (only where the branch on the server was replaced, not when it grew).
 */
public final class LostWorkReader {

    /** Lost commits of one event are counted up to this number. */
    public static final int MAX_COUNTED = 100;
    /** Entries read from one reflog at most (newest first). */
    static final int MAX_PER_LOG = 500;
    /** Lost commits looked for in all at most, so a huge repository still answers quickly. */
    private static final int MAX_LOST = 20_000;
    /** Seconds by which the same entry in HEAD's and the branch's reflog may differ. */
    private static final long SAME_ENTRY_SECONDS = 2;

    private static final Pattern REBASE_STEP = Pattern.compile("^(?:rebase|pull)[^:]*\\([a-z-]+\\):");
    private static final Pattern SWITCH = Pattern.compile("^checkout: moving from (\\S+) to (\\S+)");
    private static final Pattern MERGE = Pattern.compile("^merge (\\S+?):");

    private LostWorkReader() {
    }

    /** Where an entry comes from. */
    private enum Source { BRANCH, HEAD, REMOTE }

    private record Raw(Instant time, String comment, ObjectId oldId, ObjectId newId, String branch,
                       Source source) {
    }

    /** What a reflog note says. */
    record Parsed(Kind kind, String from, String target, String text) {
    }

    /**
     * The newest {@code limit} events, newest first, without the ones whose earlier commit Git no longer has.
     */
    public static List<LostWorkEvent> read(Repository repository, int limit) throws IOException {
        List<Raw> raws = new ArrayList<>();
        for (Ref ref : repository.getRefDatabase().getRefsByPrefix(Constants.R_HEADS)) {
            collect(repository, ref.getName(), Repository.shortenRefName(ref.getName()), Source.BRANCH, raws);
        }
        for (Ref ref : repository.getRefDatabase().getRefsByPrefix(Constants.R_REMOTES)) {
            if (!ref.isSymbolic()) {
                collect(repository, ref.getName(), Repository.shortenRefName(ref.getName()), Source.REMOTE, raws);
            }
        }
        collect(repository, Constants.HEAD, null, Source.HEAD, raws);
        raws.sort(Comparator.comparing(Raw::time).reversed());

        List<Raw> kept = new ArrayList<>();
        Map<String, List<Instant>> branchEntries = new HashMap<>();
        for (Raw raw : raws) {
            if (raw.source() == Source.BRANCH) {
                branchEntries.computeIfAbsent(key(raw), k -> new ArrayList<>()).add(raw.time());
            }
        }
        try (RevWalk walk = new RevWalk(repository)) {
            for (Raw raw : raws) {
                if (raw.source() == Source.HEAD && (REBASE_STEP.matcher(raw.comment()).find()
                        || sameAsBranchEntry(raw, branchEntries))) {
                    continue;
                }
                RevCommit before = commit(walk, raw.oldId());
                if (before == null) {
                    continue; // already deleted by Git
                }
                if (raw.source() == Source.REMOTE) {
                    RevCommit after = commit(walk, raw.newId());
                    if (after == null || walk.isMergedInto(before, after)) {
                        continue; // the branch on the server only grew
                    }
                    walk.reset();
                }
                kept.add(raw);
                if (kept.size() >= limit) {
                    break;
                }
            }
        }

        Map<ObjectId, RevCommit[]> lost = lostCommits(repository, kept);
        List<LostWorkEvent> events = new ArrayList<>();
        try (RevWalk walk = new RevWalk(repository)) {
            for (Raw raw : kept) {
                Parsed parsed = raw.source() == Source.REMOTE ? remote(raw.comment()) : parse(raw.comment());
                String branch = parsed.kind() == Kind.SWITCH ? null : raw.branch();
                RevCommit before = walk.parseCommit(raw.oldId());
                String subject = before.getShortMessage();
                RevCommit after = commit(walk, raw.newId());
                boolean dropped = after == null || !walk.isMergedInto(before, after);
                walk.reset();
                events.add(new LostWorkEvent(raw.time(), parsed.kind(), branch, parsed.from(), parsed.target(),
                        parsed.text(), before.name(), subject, count(lost, raw.oldId()), dropped));
            }
        }
        return events;
    }

    /** What Git's note {@code comment} of a local branch or HEAD says. */
    static Parsed parse(String comment) {
        String text = comment == null ? "" : comment.strip();
        if (text.startsWith("commit (amend):")) {
            return new Parsed(Kind.AMEND, null, null, after(text));
        }
        if (text.startsWith("commit:") || text.startsWith("commit (")) {
            return new Parsed(Kind.COMMIT, null, null, after(text));
        }
        if (text.startsWith("reset: moving to ")) {
            return new Parsed(Kind.RESET, null, text.substring("reset: moving to ".length()).strip(), "");
        }
        if (text.startsWith("branch: Reset to ")) {
            return new Parsed(Kind.RESET, null, text.substring("branch: Reset to ".length()).strip(), "");
        }
        Matcher switched = SWITCH.matcher(text);
        if (switched.find()) {
            return new Parsed(Kind.SWITCH, switched.group(1), switched.group(2), "");
        }
        Matcher merged = MERGE.matcher(text);
        if (merged.find()) {
            return new Parsed(Kind.MERGE, null, merged.group(1), after(text));
        }
        if (text.startsWith("rebase") || text.startsWith("pull --rebase")
                || text.startsWith("pull") && text.contains("(finish)")) {
            return new Parsed(Kind.REBASE, null, null, "");
        }
        if (text.startsWith("pull")) {
            return new Parsed(Kind.PULL, null, null, after(text));
        }
        if (text.startsWith("cherry-pick")) {
            return new Parsed(Kind.CHERRY_PICK, null, null, after(text));
        }
        if (text.startsWith("revert:")) {
            return new Parsed(Kind.REVERT, null, null, after(text));
        }
        return new Parsed(Kind.OTHER, null, null, text);
    }

    /** A replaced branch on the server: pushed from here, or found so by a fetch. */
    static Parsed remote(String comment) {
        String text = comment == null ? "" : comment.strip();
        return new Parsed(text.startsWith("update by push") ? Kind.FORCE_PUSH : Kind.REMOTE_REWRITTEN,
                null, null, "");
    }

    private static String after(String text) {
        int colon = text.indexOf(": ");
        return colon < 0 ? "" : text.substring(colon + 2).strip();
    }

    private static void collect(Repository repository, String refName, String branch, Source source,
                                List<Raw> into) throws IOException {
        ReflogReader reader = repository.getRefDatabase().getReflogReader(refName);
        if (reader == null) {
            return;
        }
        for (ReflogEntry entry : reader.getReverseEntries(MAX_PER_LOG)) {
            ObjectId oldId = entry.getOldId();
            if (oldId == null || ObjectId.zeroId().equals(oldId) || oldId.equals(entry.getNewId())) {
                continue; // a branch created, renamed: nothing to go back to
            }
            into.add(new Raw(entry.getWho().getWhenAsInstant(), entry.getComment(), oldId.copy(),
                    entry.getNewId().copy(), branch, source));
        }
    }

    private static String key(Raw raw) {
        return raw.oldId().name() + ' ' + raw.newId().name() + ' ' + raw.comment();
    }

    private static boolean sameAsBranchEntry(Raw head, Map<String, List<Instant>> branchEntries) {
        List<Instant> times = branchEntries.get(key(head));
        if (times == null) {
            return false;
        }
        for (Instant time : times) {
            if (Math.abs(time.getEpochSecond() - head.time().getEpochSecond()) <= SAME_ENTRY_SECONDS) {
                return true;
            }
        }
        return false;
    }

    /** The commit {@code id}, or {@code null} if Git no longer has it (or it is no commit). */
    private static RevCommit commit(RevWalk walk, ObjectId id) throws IOException {
        try {
            return walk.parseCommit(id);
        } catch (MissingObjectException | IncorrectObjectTypeException e) {
            return null;
        }
    }

    /**
     * The commits reachable from the events' earlier commits but from no branch, tag, remote-tracking branch,
     * stash or HEAD, with their parents.
     */
    private static Map<ObjectId, RevCommit[]> lostCommits(Repository repository, List<Raw> events)
            throws IOException {
        Map<ObjectId, RevCommit[]> lost = new HashMap<>();
        if (events.isEmpty()) {
            return lost;
        }
        try (RevWalk walk = new RevWalk(repository)) {
            walk.setRetainBody(false);
            for (ObjectId root : roots(repository)) {
                RevObject object = peeled(walk, root);
                if (object instanceof RevCommit commit) {
                    walk.markUninteresting(commit);
                }
            }
            Set<ObjectId> starts = new LinkedHashSet<>();
            events.forEach(event -> starts.add(event.oldId()));
            for (ObjectId start : starts) {
                walk.markStart(walk.parseCommit(start));
            }
            for (RevCommit commit : walk) {
                lost.put(commit, commit.getParents());
                if (lost.size() >= MAX_LOST) {
                    break;
                }
            }
        }
        return lost;
    }

    /** Tips of all refs, HEAD and every stash entry. */
    private static Set<ObjectId> roots(Repository repository) throws IOException {
        Set<ObjectId> roots = new HashSet<>();
        for (Ref ref : repository.getRefDatabase().getRefs()) {
            if (ref.getObjectId() != null) {
                roots.add(ref.getObjectId());
            }
        }
        ObjectId head = repository.resolve(Constants.HEAD);
        if (head != null) {
            roots.add(head);
        }
        ReflogReader stashes = repository.getRefDatabase().getReflogReader(Constants.R_STASH);
        if (stashes != null) {
            for (ReflogEntry entry : stashes.getReverseEntries()) {
                roots.add(entry.getNewId());
            }
        }
        return roots;
    }

    private static RevObject peeled(RevWalk walk, ObjectId id) throws IOException {
        try {
            return walk.peel(walk.parseAny(id));
        } catch (MissingObjectException e) {
            return null;
        }
    }

    /** Lost commits reachable from {@code start}, up to {@link #MAX_COUNTED}. */
    private static int count(Map<ObjectId, RevCommit[]> lost, ObjectId start) {
        Set<ObjectId> seen = new HashSet<>();
        Deque<ObjectId> queue = new ArrayDeque<>();
        queue.add(start);
        while (!queue.isEmpty() && seen.size() < MAX_COUNTED) {
            ObjectId id = queue.remove();
            RevCommit[] parents = lost.get(id);
            if (parents == null || !seen.add(id.copy())) {
                continue;
            }
            for (RevCommit parent : parents) {
                queue.add(parent);
            }
        }
        return seen.size();
    }
}
