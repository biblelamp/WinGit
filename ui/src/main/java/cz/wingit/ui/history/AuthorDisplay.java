package cz.wingit.ui.history;

/** What stands before the name of a commit author in the history. */
public enum AuthorDisplay {

    /** Nothing. */
    NAME_ONLY("none"),
    /** A colored circle with the initials. */
    INITIALS("initials"),
    /**
     * The author's picture from GitHub or Gravatar, the initials if there is none. Only by choice: it tells
     * these servers whose commits are shown.
     */
    PICTURES("internet");

    public static final AuthorDisplay DEFAULT = NAME_ONLY;

    private final String code;

    AuthorDisplay(String code) {
        this.code = code;
    }

    /** As stored in the settings. */
    public String code() {
        return code;
    }

    /** The default for a missing or unknown code. */
    public static AuthorDisplay fromCode(String code) {
        for (AuthorDisplay display : values()) {
            if (code != null && display.code.equals(code.strip())) {
                return display;
            }
        }
        return DEFAULT;
    }
}
