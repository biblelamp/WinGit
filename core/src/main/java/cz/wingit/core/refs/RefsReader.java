package cz.wingit.core.refs;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.lib.BranchConfig;
import org.eclipse.jgit.lib.BranchTrackingStatus;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.lib.RefDatabase;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.errors.MissingObjectException;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevObject;
import org.eclipse.jgit.revwalk.RevWalk;

/**
 * Reads {@link RepositoryRefs} with JGit. Names are sorted case-insensitively.
 */
public final class RefsReader {

    private static final Comparator<String> BY_NAME =
            String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder());
    private static final int ABBREV_LENGTH = 7;

    private RefsReader() {
    }

    public static RepositoryRefs read(Git git) throws IOException, GitAPIException {
        Repository repository = git.getRepository();
        RefDatabase refs = repository.getRefDatabase();
        String head = repository.getFullBranch();

        List<LocalBranch> local = new ArrayList<>();
        for (Ref ref : refs.getRefsByPrefix(Constants.R_HEADS)) {
            String name = Repository.shortenRefName(ref.getName());
            BranchTrackingStatus tracking = BranchTrackingStatus.of(repository, name);
            boolean current = ref.getName().equals(head);
            if (tracking != null) {
                local.add(new LocalBranch(name, Repository.shortenRefName(tracking.getRemoteTrackingBranch()),
                        tracking.getAheadCount(), tracking.getBehindCount(), current));
            } else {
                String gone = goneUpstream(repository, refs, name);
                local.add(new LocalBranch(name, gone, 0, 0, current, gone != null));
            }
        }
        local.sort(Comparator.comparing(LocalBranch::name, BY_NAME));

        String detachedAt = head != null && ObjectId.isId(head) ? head.substring(0, ABBREV_LENGTH) : null;

        return new RepositoryRefs(local, detachedAt, remoteBranches(repository, refs), tags(refs),
                stashes(git), tagSubjects(repository, refs));
    }

    /**
     * Short name of the remote branch {@code branch} is set to track (e.g. {@code origin/feature}) when that
     * remote-tracking branch is missing, i.e. the branch was deleted on the server and a fetch pruned it
     * ({@code [gone]} in {@code git branch -vv}); {@code null} if the branch tracks nothing on a remote.
     */
    private static String goneUpstream(Repository repository, RefDatabase refs, String branch) throws IOException {
        String tracking = new BranchConfig(repository.getConfig(), branch).getRemoteTrackingBranch();
        if (tracking == null || !tracking.startsWith(Constants.R_REMOTES) || refs.exactRef(tracking) != null) {
            return null; // no upstream, a local one, or (unexpectedly) present
        }
        return Repository.shortenRefName(tracking);
    }

    private static List<RemoteBranches> remoteBranches(Repository repository, RefDatabase refs) throws IOException {
        Map<String, List<String>> byRemote = new TreeMap<>(BY_NAME);
        for (String remote : repository.getRemoteNames()) {
            byRemote.put(remote, new ArrayList<>());
        }
        for (Ref ref : refs.getRefsByPrefix(Constants.R_REMOTES)) {
            if (ref.isSymbolic()) {
                continue; // e.g. origin/HEAD -> origin/main
            }
            String rest = ref.getName().substring(Constants.R_REMOTES.length());
            String remote = remoteOf(rest, byRemote.keySet());
            if (remote == null) {
                continue; // under refs/remotes/ but of no configured remote
            }
            String branch = rest.substring(remote.length() + 1);
            if (!branch.equals(Constants.HEAD)) {
                byRemote.get(remote).add(branch);
            }
        }
        List<RemoteBranches> result = new ArrayList<>();
        byRemote.forEach((remote, branches) -> {
            branches.sort(BY_NAME);
            result.add(new RemoteBranches(remote, branches,
                    repository.getConfig().getString("remote", remote, "url")));
        });
        return result;
    }

    /**
     * The configured remote that prefixes {@code rest} (longest match, remote names may contain '/'), or
     * {@code null} for a ref under {@code refs/remotes/} of no configured remote (e.g. {@code pr/7} left by
     * {@code git fetch origin pull/7/head:refs/remotes/pr/7}): such a ref is no remote branch to check out.
     */
    private static String remoteOf(String rest, Iterable<String> knownRemotes) {
        String best = null;
        for (String remote : knownRemotes) {
            if (rest.startsWith(remote + "/") && (best == null || remote.length() > best.length())) {
                best = remote;
            }
        }
        return best;
    }

    private static List<String> tags(RefDatabase refs) throws IOException {
        List<String> tags = new ArrayList<>();
        for (Ref ref : refs.getRefsByPrefix(Constants.R_TAGS)) {
            tags.add(Repository.shortenRefName(ref.getName()));
        }
        tags.sort(BY_NAME);
        return tags;
    }

    /** Subject of the commit each tag points to (through annotated tags); tags of trees/blobs are left out. */
    private static Map<String, String> tagSubjects(Repository repository, RefDatabase refs) throws IOException {
        Map<String, String> subjects = new HashMap<>();
        try (RevWalk walk = new RevWalk(repository)) {
            for (Ref ref : refs.getRefsByPrefix(Constants.R_TAGS)) {
                try {
                    RevObject target = walk.peel(walk.parseAny(ref.getObjectId()));
                    if (target instanceof RevCommit commit) {
                        walk.parseBody(commit);
                        subjects.put(Repository.shortenRefName(ref.getName()), commit.getShortMessage());
                    }
                } catch (MissingObjectException e) {
                    // broken tag (e.g. object pruned): show the name only
                }
            }
        }
        return subjects;
    }

    private static List<Stash> stashes(Git git) throws GitAPIException {
        List<Stash> stashes = new ArrayList<>();
        int index = 0;
        for (RevCommit commit : git.stashList().call()) {
            stashes.add(new Stash(index++, commit.name(), commit.getShortMessage()));
        }
        return stashes;
    }
}
