package cz.wingit.core.ignore;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Adds patterns to a {@code .gitignore} file: at its end, each on its own line, skipping those already
 * there; keeps the file's line endings (CRLF or LF) and creates it if needed.
 */
public final class GitIgnoreFile {

    private GitIgnoreFile() {
    }

    /**
     * Appends those of {@code patterns} that the file does not contain yet.
     *
     * @return the patterns added (empty if all were there)
     * @throws IOException if the file cannot be read or written
     */
    public static List<String> append(Path file, List<String> patterns) throws IOException {
        // lenient decoding, and the file is only appended to: other encodings stay intact
        String text = Files.exists(file) ? new String(Files.readAllBytes(file), StandardCharsets.UTF_8) : "";
        Set<String> present = new HashSet<>();
        text.lines().map(GitIgnoreFile::stripEnd).forEach(present::add);
        List<String> added = new ArrayList<>();
        for (String pattern : patterns) {
            if (present.add(pattern)) {
                added.add(pattern);
            }
        }
        if (added.isEmpty()) {
            return added;
        }
        String eol = text.contains("\r\n") || (text.isEmpty() && "\r\n".equals(System.lineSeparator()))
                ? "\r\n" : "\n";
        StringBuilder out = new StringBuilder();
        if (!text.isEmpty() && !text.endsWith("\n")) {
            out.append(eol);
        }
        for (String pattern : added) {
            out.append(pattern).append(eol);
        }
        Files.write(file, out.toString().getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE,
                StandardOpenOption.APPEND);
        return added;
    }

    /** A line as Git compares it: trailing spaces (unless escaped) do not count. */
    private static String stripEnd(String line) {
        int end = line.length();
        while (end > 0 && (line.charAt(end - 1) == ' ' || line.charAt(end - 1) == '\t')
                && !(end > 1 && line.charAt(end - 2) == '\\')) {
            end--;
        }
        return line.substring(0, end);
    }
}
