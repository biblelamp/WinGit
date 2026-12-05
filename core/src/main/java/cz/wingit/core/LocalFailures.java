package cz.wingit.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Recognizes the usual reasons why a local operation (merge, switch, commit, ...) is refused in Git's
 * error output, so they can be explained in plain words instead of shown raw. Git runs with English
 * messages ({@code LC_MESSAGES=C}), so the texts below are stable enough to match.
 */
public final class LocalFailures {

    /** The problems WinGit explains. */
    public enum Kind {
        /** No user name or e-mail for the commit Git has to make (e.g. a merge commit). */
        IDENTITY_MISSING,
        /** A merge (or pull) of a branch that has no commit in common with the current one. */
        UNRELATED_HISTORIES,
        /** The branch is checked out in another working tree; the detail is its folder. */
        WORKTREE_IN_USE,
        /**
         * A switch refused because a merge, rebase, cherry-pick, revert, bisect or am is in progress; the
         * detail is Git's word for it ({@code merging}, {@code rebasing}, ..., {@code am}).
         */
        OPERATION_IN_PROGRESS,
        /** The branch or other reference no longer exists; the detail is its name. */
        MISSING_REF,
        /** A lock file of another (maybe crashed) Git process is in the way; the detail is its path. */
        LOCKED,
        /**
         * Moving the branch ({@code reset --keep}) refused: an uncommitted change is in a file that differs
         * between the two commits; the detail is the file.
         */
        CHANGES_IN_WAY
    }

    /**
     * @param kind   what went wrong
     * @param detail what the kind says it is (folder, operation, name, path), else {@code null}
     */
    public record LocalFailure(Kind kind, String detail) {
    }

    private static final Pattern IDENTITY = Pattern.compile(
            "Please tell me who you are|(?:Author|Committer) identity unknown|empty ident name");
    private static final Pattern UNRELATED = Pattern.compile("refusing to merge unrelated histories");
    private static final Pattern WORKTREE = Pattern.compile(
            "'[^'\\n]*' is already (?:used by worktree|checked out) at '([^'\\n]+)'");
    private static final Pattern IN_PROGRESS = Pattern.compile(
            "cannot switch branch (?:while (merging|rebasing|cherry-picking|reverting|bisecting)"
                    + "|in the middle of an (am) session)");
    private static final Pattern MISSING = Pattern.compile("invalid reference: (\\S+)");
    private static final Pattern NOT_UP_TO_DATE = Pattern.compile("Entry '([^'\\n]+)' not uptodate\\. Cannot merge");
    private static final Pattern LOCK = Pattern.compile("Unable to create '([^'\\n]+\\.lock)': File exists");
    /** Files Git could not replace or delete because another program holds them open (Windows). */
    private static final Pattern BUSY = Pattern.compile(
            "unable to unlink(?: old)? '([^'\\n]+)'|unable to create file ([^\\n]+?): (?:Permission denied|Invalid argument)");

    private LocalFailures() {
    }

    /** The problem {@code stderr} reports, if WinGit knows it. */
    public static Optional<LocalFailure> find(String stderr) {
        if (stderr == null || stderr.isBlank()) {
            return Optional.empty();
        }
        Matcher lock = LOCK.matcher(stderr);
        if (lock.find()) {
            return Optional.of(new LocalFailure(Kind.LOCKED, lock.group(1)));
        }
        if (IDENTITY.matcher(stderr).find()) {
            return Optional.of(new LocalFailure(Kind.IDENTITY_MISSING, null));
        }
        if (UNRELATED.matcher(stderr).find()) {
            return Optional.of(new LocalFailure(Kind.UNRELATED_HISTORIES, null));
        }
        Matcher worktree = WORKTREE.matcher(stderr);
        if (worktree.find()) {
            return Optional.of(new LocalFailure(Kind.WORKTREE_IN_USE, worktree.group(1)));
        }
        Matcher inProgress = IN_PROGRESS.matcher(stderr);
        if (inProgress.find()) {
            String what = inProgress.group(1) != null ? inProgress.group(1) : inProgress.group(2);
            return Optional.of(new LocalFailure(Kind.OPERATION_IN_PROGRESS, what));
        }
        Matcher notUpToDate = NOT_UP_TO_DATE.matcher(stderr);
        if (notUpToDate.find()) {
            return Optional.of(new LocalFailure(Kind.CHANGES_IN_WAY, notUpToDate.group(1)));
        }
        Matcher missing = MISSING.matcher(stderr);
        if (missing.find()) {
            return Optional.of(new LocalFailure(Kind.MISSING_REF, missing.group(1)));
        }
        return Optional.empty();
    }

    /**
     * Files Git could not update because another program keeps them open, as Git names them. Git reports
     * them as warnings even when the operation itself succeeded; such files then look changed.
     */
    public static List<String> busyFiles(String stderr) {
        List<String> files = new ArrayList<>();
        if (stderr == null) {
            return files;
        }
        Matcher busy = BUSY.matcher(stderr);
        while (busy.find()) {
            String file = (busy.group(1) != null ? busy.group(1) : busy.group(2)).strip();
            if (!files.contains(file)) {
                files.add(file);
            }
        }
        return files;
    }
}
