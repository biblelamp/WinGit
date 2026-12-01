package cz.wingit.core.merge;

import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * An operation that stopped halfway and waits for the user: a merge, rebase, cherry-pick or revert, usually
 * because of conflicts.
 * <p>
 * The two sides of a conflict are named the same way for every kind: {@code target} is what the changes are
 * applied to, Git's "ours" (index stage 2); {@code source} is what is applied, Git's "theirs" (stage 3). For a
 * merge that is the current branch and the merged one; for a rebase the branch rebased onto and the rebased
 * branch itself.
 *
 * @param kind   what is in progress
 * @param target name of the "ours" side (branch, or short commit id)
 * @param source name of the "theirs" side (branch, tag, or short commit id)
 */
public record MergeState(Kind kind, String target, String source) {

    /** The operations WinGit recognizes. */
    public enum Kind {
        MERGE,
        REBASE,
        CHERRY_PICK,
        REVERT
    }

    private static final Pattern BRANCH = Pattern.compile(
            "^Merge (?:remote-tracking )?branch '([^']+)'");
    private static final Pattern TAG = Pattern.compile("^Merge tag '([^']+)'");
    private static final Pattern COMMIT = Pattern.compile("^Merge commit '([0-9a-fA-F]+)'");

    public MergeState {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(source, "source");
    }

    /**
     * The merged branch, tag or commit as the first line of Git's merge message names it (e.g.
     * {@code Merge branch 'feature' into main}, {@code Merge branch 'main' of github.com:a/b}).
     */
    public static Optional<String> sourceFromMessage(String message) {
        if (message == null) {
            return Optional.empty();
        }
        String first = message.lines().findFirst().orElse("").strip();
        for (Pattern pattern : new Pattern[] {BRANCH, TAG}) {
            Matcher m = pattern.matcher(first);
            if (m.find()) {
                return Optional.of(m.group(1));
            }
        }
        Matcher commit = COMMIT.matcher(first);
        if (commit.find()) {
            String id = commit.group(1);
            return Optional.of(id.substring(0, Math.min(7, id.length())));
        }
        return Optional.empty();
    }
}
