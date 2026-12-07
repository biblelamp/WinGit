package cz.wingit.core.diff;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.eclipse.jgit.diff.RawText;

/** Whether a file of the working tree holds text, judged as the diff view judges it. */
public final class TextFiles {

    /** Bytes looked at from the start of the file, as Git does. */
    static final int SAMPLE = 8000;

    private TextFiles() {
    }

    /**
     * Whether {@code file} is a regular file whose first bytes look like text (an empty file does). Reads
     * at most {@value #SAMPLE} bytes: call off the EDT.
     */
    public static boolean isText(Path file) {
        if (!Files.isRegularFile(file)) {
            return false;
        }
        try (InputStream in = Files.newInputStream(file)) {
            byte[] sample = in.readNBytes(SAMPLE);
            return !RawText.isBinary(Arrays.copyOf(sample, sample.length));
        } catch (IOException e) {
            return false; // unreadable (locked, no access): nothing an editor could open either
        }
    }
}
