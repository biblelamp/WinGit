package cz.wingit.core.text;

import java.io.IOException;

/** The edited text has a character that the encoding of the file cannot hold, so it is not saved. */
public final class UnencodableTextException extends IOException {

    private static final long serialVersionUID = 1L;

    private final String character;
    private final int line;
    private final int column;
    private final String encoding;

    public UnencodableTextException(String character, int line, int column, String encoding) {
        super("'" + character + "' at " + line + ":" + column + " cannot be written in " + encoding);
        this.character = character;
        this.line = line;
        this.column = column;
        this.encoding = encoding;
    }

    public String character() {
        return character;
    }

    /** From 1. */
    public int line() {
        return line;
    }

    /** From 1. */
    public int column() {
        return column;
    }

    public String encoding() {
        return encoding;
    }
}
