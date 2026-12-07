package cz.wingit.core.text;

import java.io.IOException;

/** A file that the text editor does not open: it holds binary data, or it is too large. */
public final class NotTextException extends IOException {

    private static final long serialVersionUID = 1L;

    private final String file;
    private final boolean tooLarge;

    /**
     * @param file     the path of the file
     * @param tooLarge larger than {@link TextDocument#MAX_SIZE}, otherwise binary data
     */
    public NotTextException(String file, boolean tooLarge) {
        super(file + (tooLarge ? ": the file is too large" : ": the file holds no text"));
        this.file = file;
        this.tooLarge = tooLarge;
    }

    public String file() {
        return file;
    }

    public boolean tooLarge() {
        return tooLarge;
    }
}
