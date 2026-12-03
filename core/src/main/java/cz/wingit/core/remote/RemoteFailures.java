package cz.wingit.core.remote;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Recognizes the usual reasons why a push or pull is refused in Git's error output, so they can be
 * explained (and often fixed with one click) instead of shown raw.
 */
public final class RemoteFailures {

    /** The problems WinGit explains. */
    public enum Kind {
        /** Push refused: the server branch has commits that are not here (someone else pushed). */
        PUSH_BEHIND,
        /**
         * Force push refused: the server branch moved since the last fetch (someone pushed), so
         * replacing it could lose their commits.
         */
        FORCE_PUSH_STALE,
        /** Push refused by the server itself (protected branch, hook, permissions); see the reason. */
        PUSH_REFUSED_BY_SERVER,
        /** Pull refused: local changes of tracked files would be overwritten. */
        LOCAL_CHANGES_IN_WAY,
        /** Pull refused: new (untracked) files are in the way of files coming from the server. */
        UNTRACKED_IN_WAY,
        /** Pull refused: an earlier merge is not finished (unresolved conflicts or not committed yet). */
        UNFINISHED_MERGE,
        /** Pull found nothing to pull from: the tracked branch is no longer on the server (deleted there). */
        UPSTREAM_GONE
    }

    /**
     * @param kind   what went wrong
     * @param files  the files Git names (repository-relative, as Git prints them), else empty
     * @param reason the server's own reason ({@link Kind#PUSH_REFUSED_BY_SERVER}), if given
     */
    public record RemoteFailure(Kind kind, List<String> files, String reason) {

        public RemoteFailure {
            files = List.copyOf(files);
        }
    }

    private static final Pattern BEHIND = Pattern.compile(
            "^\\s*!\\s+\\[rejected\\].*\\((?:fetch first|non-fast-forward)\\)\\s*$", Pattern.MULTILINE);
    private static final Pattern STALE = Pattern.compile(
            "^\\s*!\\s+\\[rejected\\].*\\(stale info\\)\\s*$", Pattern.MULTILINE);
    private static final Pattern REFUSED = Pattern.compile(
            "^\\s*!\\s+\\[remote rejected\\].*?\\((.+)\\)\\s*$", Pattern.MULTILINE);
    private static final Pattern LOCAL_CHANGES = Pattern.compile(
            "Your local changes to the following files would be overwritten by \\w+:");
    private static final Pattern LOCAL_CHANGES_REBASE = Pattern.compile(
            "cannot pull with rebase: (?:You have unstaged changes|Your index contains uncommitted changes)");
    private static final Pattern UNTRACKED = Pattern.compile(
            "The following untracked working tree files would be (?:overwritten|removed) by \\w+:");
    /** {@code Your configuration specifies to merge with the ref '...' from the remote, but no such ref was fetched.} */
    private static final Pattern GONE = Pattern.compile("but no such ref was fetched");
    private static final Pattern UNFINISHED = Pattern.compile(
            "you have unmerged files|You have not concluded your merge", Pattern.CASE_INSENSITIVE);

    private RemoteFailures() {
    }

    /** The problem {@code stderr} reports, if WinGit knows it. */
    public static Optional<RemoteFailure> find(String stderr) {
        if (stderr == null || stderr.isBlank()) {
            return Optional.empty();
        }
        if (BEHIND.matcher(stderr).find()) {
            return Optional.of(new RemoteFailure(Kind.PUSH_BEHIND, List.of(), null));
        }
        if (STALE.matcher(stderr).find()) {
            return Optional.of(new RemoteFailure(Kind.FORCE_PUSH_STALE, List.of(), null));
        }
        Matcher refused = REFUSED.matcher(stderr);
        if (refused.find()) {
            return Optional.of(new RemoteFailure(Kind.PUSH_REFUSED_BY_SERVER, List.of(), refused.group(1).strip()));
        }
        if (GONE.matcher(stderr).find()) {
            return Optional.of(new RemoteFailure(Kind.UPSTREAM_GONE, List.of(), null));
        }
        if (UNFINISHED.matcher(stderr).find()) {
            return Optional.of(new RemoteFailure(Kind.UNFINISHED_MERGE, List.of(), null));
        }
        Matcher untracked = UNTRACKED.matcher(stderr);
        if (untracked.find()) {
            return Optional.of(new RemoteFailure(Kind.UNTRACKED_IN_WAY, filesAfter(stderr, untracked.end()), null));
        }
        Matcher local = LOCAL_CHANGES.matcher(stderr);
        if (local.find()) {
            return Optional.of(new RemoteFailure(Kind.LOCAL_CHANGES_IN_WAY, filesAfter(stderr, local.end()), null));
        }
        if (LOCAL_CHANGES_REBASE.matcher(stderr).find()) {
            return Optional.of(new RemoteFailure(Kind.LOCAL_CHANGES_IN_WAY, List.of(), null));
        }
        return Optional.empty();
    }

    /** The tab-indented lines right after a header, as Git lists files. */
    private static List<String> filesAfter(String text, int from) {
        List<String> files = new ArrayList<>();
        String[] lines = text.substring(from).split("\\R", -1);
        for (int i = 1; i < lines.length; i++) { // lines[0] is the rest of the header line
            String line = lines[i];
            if (!line.startsWith("\t")) {
                break;
            }
            if (!line.isBlank()) {
                files.add(line.strip());
            }
        }
        return files;
    }
}
