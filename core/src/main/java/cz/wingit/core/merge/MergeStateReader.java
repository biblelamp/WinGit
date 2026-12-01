package cz.wingit.core.merge;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.lib.RepositoryState;

/**
 * Reads the {@link MergeState} of a repository from its {@code .git} folder (JGit; no process).
 */
public final class MergeStateReader {

    private MergeStateReader() {
    }

    /** The operation in progress, empty if none. */
    public static Optional<MergeState> read(Repository repository) throws IOException {
        RepositoryState state = repository.getRepositoryState();
        switch (state) {
            case MERGING:
            case MERGING_RESOLVED:
                return Optional.of(merge(repository));
            case REBASING:
            case REBASING_REBASING:
            case REBASING_MERGE:
            case REBASING_INTERACTIVE:
            case APPLY:
                return Optional.of(rebase(repository));
            case CHERRY_PICKING:
            case CHERRY_PICKING_RESOLVED:
                return Optional.of(new MergeState(MergeState.Kind.CHERRY_PICK, currentBranch(repository),
                        shortId(repository.readCherryPickHead())));
            case REVERTING:
            case REVERTING_RESOLVED:
                return Optional.of(new MergeState(MergeState.Kind.REVERT, currentBranch(repository),
                        shortId(repository.readRevertHead())));
            default:
                return Optional.empty();
        }
    }

    private static MergeState merge(Repository repository) throws IOException {
        List<ObjectId> heads = repository.readMergeHeads();
        ObjectId head = heads == null || heads.isEmpty() ? null : heads.get(0);
        Optional<String> named = MergeState.sourceFromMessage(repository.readMergeCommitMsg());
        String source = head == null ? named.orElse("?") : nameOf(repository, head, named.orElse(null));
        return new MergeState(MergeState.Kind.MERGE, currentBranch(repository), source);
    }

    private static MergeState rebase(Repository repository) throws IOException {
        Path git = repository.getDirectory().toPath();
        Path dir = Files.isDirectory(git.resolve("rebase-merge")) ? git.resolve("rebase-merge")
                : git.resolve("rebase-apply");
        String headName = read(dir.resolve("head-name"));
        String branch = headName == null || headName.equals("detached HEAD") ? "HEAD"
                : Repository.shortenRefName(headName);
        String onto = read(dir.resolve("onto"));
        String target = onto != null && ObjectId.isId(onto)
                ? nameOf(repository, ObjectId.fromString(onto), null) : "?";
        return new MergeState(MergeState.Kind.REBASE, target, branch);
    }

    /**
     * A name for {@code id}: a branch or tag pointing at it, preferring one whose name ends with {@code hint}
     * (so a pull shows {@code origin/main}, not just {@code main}), then remote branches, then local ones;
     * else {@code hint} or the short id.
     */
    static String nameOf(Repository repository, ObjectId id, String hint) throws IOException {
        List<Ref> matching = new ArrayList<>();
        for (Ref ref : repository.getRefDatabase().getRefs()) {
            ObjectId target = ref.getPeeledObjectId() != null ? ref.getPeeledObjectId() : ref.getObjectId();
            String name = ref.getName();
            if (id.equals(target) && (name.startsWith(Constants.R_HEADS) || name.startsWith(Constants.R_REMOTES)
                    || name.startsWith(Constants.R_TAGS)) && !name.endsWith("/HEAD")) {
                matching.add(ref);
            }
        }
        Comparator<Ref> order = Comparator.comparingInt(ref -> rank(ref.getName(), hint));
        Optional<Ref> best = matching.stream().min(order.thenComparing(Ref::getName));
        if (best.isPresent()) {
            return Repository.shortenRefName(best.get().getName());
        }
        return hint != null ? hint : shortId(id);
    }

    private static int rank(String name, String hint) {
        String shortName = Repository.shortenRefName(name);
        boolean hinted = hint != null && (shortName.equals(hint) || shortName.endsWith("/" + hint));
        int kind = name.startsWith(Constants.R_REMOTES) ? 0 : name.startsWith(Constants.R_HEADS) ? 1 : 2;
        return (hinted ? 0 : 10) + kind;
    }

    private static String currentBranch(Repository repository) throws IOException {
        String branch = repository.getBranch();
        return branch == null ? "HEAD" : ObjectId.isId(branch) ? branch.substring(0, 7) : branch;
    }

    private static String shortId(ObjectId id) {
        return id == null ? "?" : id.name().substring(0, 7);
    }

    private static String read(Path file) throws IOException {
        return Files.isRegularFile(file) ? Files.readString(file, StandardCharsets.UTF_8).strip() : null;
    }
}
