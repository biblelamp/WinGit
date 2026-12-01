package cz.wingit.core;

/**
 * An operation was refused because what it acts on changed after the user looked at it (a conflicted file
 * edited outside, the list of stashes changed); the user should look again and retry.
 */
public final class GitChangedMeanwhileException extends GitException {

    private static final long serialVersionUID = 1L;

    /** What changed. */
    public enum What {
        /** The file {@link #path()}. */
        FILE,
        /** The list of stashes. */
        STASHES
    }

    private final What what;
    private final String path;

    private GitChangedMeanwhileException(What what, String path, String message) {
        super(message);
        this.what = what;
        this.path = path;
    }

    /** @param path repository-relative path of the file */
    public static GitChangedMeanwhileException file(String path) {
        return new GitChangedMeanwhileException(What.FILE, path,
                "The file " + path + " was changed in the meantime; look at it again.");
    }

    public static GitChangedMeanwhileException stashes() {
        return new GitChangedMeanwhileException(What.STASHES, null,
                "The list of stashes has changed in the meantime. Look at it again and retry.");
    }

    public What what() {
        return what;
    }

    /** The changed file for {@link What#FILE}, otherwise {@code null}. */
    public String path() {
        return path;
    }
}
