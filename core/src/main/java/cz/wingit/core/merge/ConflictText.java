package cz.wingit.core.merge;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The conflict markers Git writes into a file ({@code <<<<<<<}, optional {@code |||||||}, {@code =======},
 * {@code >>>>>>>}): splits the text into common parts and conflicts, and resolves one conflict with a chosen
 * side. Pure.
 * <p>
 * The text is a "byte string": the file's bytes decoded as ISO-8859-1, so every byte is one char and writing
 * it back (encoded the same way) gives exactly the original bytes, whatever the file's encoding and line
 * endings. Lines keep their line terminators. {@link #forDisplay} turns segments into UTF-8 text lines.
 */
public final class ConflictText {

    /** How to resolve one conflict. */
    public enum Choice {
        /** Keep the "ours" lines (the target side). */
        OURS,
        /** Keep the "theirs" lines (the source side). */
        THEIRS,
        /** Keep both: "ours" first, then "theirs". */
        BOTH
    }

    /**
     * A part of the file: lines both sides share ({@code conflict == false}; {@code ours} and {@code theirs}
     * are the same lines), or a conflict with each side's lines and, if Git wrote it (diff3), the base.
     *
     * @param raw the lines as they are in the file (with the markers for a conflict)
     */
    public record Segment(boolean conflict, List<String> ours, List<String> base, List<String> theirs,
                          List<String> raw) {

        public Segment {
            ours = List.copyOf(ours);
            base = List.copyOf(base);
            theirs = List.copyOf(theirs);
            raw = List.copyOf(raw);
        }

        static Segment common(List<String> lines) {
            return new Segment(false, lines, List.of(), lines, lines);
        }
    }

    private ConflictText() {
    }

    /** {@code bytes} as a byte string (see the class description). */
    public static String fromBytes(byte[] bytes) {
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }

    /** A byte string back as bytes. */
    public static byte[] toBytes(String text) {
        return text.getBytes(StandardCharsets.ISO_8859_1);
    }

    /** The common parts and conflicts of {@code text}, in order. A conflict without its end stays plain text. */
    public static List<Segment> parse(String text) {
        List<Segment> segments = new ArrayList<>();
        List<String> common = new ArrayList<>();
        List<String> lines = lines(text);
        int i = 0;
        while (i < lines.size()) {
            if (!isMarker(lines.get(i), '<')) {
                common.add(lines.get(i++));
                continue;
            }
            int end = conflictEnd(lines, i);
            if (end < 0) {
                common.add(lines.get(i++));
                continue;
            }
            if (!common.isEmpty()) {
                segments.add(Segment.common(common));
                common = new ArrayList<>();
            }
            segments.add(conflict(lines.subList(i, end + 1)));
            i = end + 1;
        }
        if (!common.isEmpty()) {
            segments.add(Segment.common(common));
        }
        return segments;
    }

    /** How many conflicts {@code segments} have. */
    public static int conflictCount(List<Segment> segments) {
        return (int) segments.stream().filter(Segment::conflict).count();
    }

    /**
     * {@code text} with its conflict number {@code index} (0-based, in file order) replaced by the lines of
     * {@code choice}; the other conflicts stay as they are.
     *
     * @throws IllegalArgumentException if there is no such conflict
     */
    public static String resolve(String text, int index, Choice choice) {
        StringBuilder out = new StringBuilder(text.length());
        int seen = 0;
        boolean done = false;
        for (Segment segment : parse(text)) {
            if (!segment.conflict() || seen++ != index) {
                segment.raw().forEach(out::append);
                continue;
            }
            done = true;
            if (choice != Choice.THEIRS) {
                segment.ours().forEach(out::append);
            }
            if (choice == Choice.BOTH && !segment.ours().isEmpty() && !segment.theirs().isEmpty()) {
                String last = segment.ours().get(segment.ours().size() - 1);
                if (!last.endsWith("\n")) {
                    out.append(lineEnd(segment.raw()));
                }
            }
            if (choice != Choice.OURS) {
                segment.theirs().forEach(out::append);
            }
        }
        if (!done) {
            throw new IllegalArgumentException("No conflict number " + index);
        }
        return out.toString();
    }

    /** {@code segments} with UTF-8 decoded lines without line terminators, for showing them. */
    public static List<Segment> forDisplay(List<Segment> segments) {
        List<Segment> shown = new ArrayList<>(segments.size());
        for (Segment s : segments) {
            shown.add(new Segment(s.conflict(), display(s.ours()), display(s.base()), display(s.theirs()),
                    display(s.raw())));
        }
        return shown;
    }

    private static List<String> display(List<String> lines) {
        List<String> shown = new ArrayList<>(lines.size());
        for (String line : lines) {
            String bare = line.endsWith("\r\n") ? line.substring(0, line.length() - 2)
                    : line.endsWith("\n") ? line.substring(0, line.length() - 1) : line;
            shown.add(new String(toBytes(bare), StandardCharsets.UTF_8));
        }
        return shown;
    }

    /** The lines of {@code text}, each with its terminator ({@code \n} or {@code \r\n}; the last may have none). */
    static List<String> lines(String text) {
        List<String> lines = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int newline = text.indexOf('\n', start);
            int end = newline < 0 ? text.length() : newline + 1;
            lines.add(text.substring(start, end));
            start = end;
        }
        return lines;
    }

    /** Index of the {@code >>>>>>>} line closing the conflict that starts at {@code start}, -1 if none. */
    private static int conflictEnd(List<String> lines, int start) {
        boolean separator = false;
        for (int i = start + 1; i < lines.size(); i++) {
            String line = lines.get(i);
            if (isMarker(line, '<')) {
                return -1; // a new conflict before this one ended: not a conflict
            }
            if (isSeparator(line)) {
                separator = true;
            } else if (isMarker(line, '>')) {
                return separator ? i : -1;
            }
        }
        return -1;
    }

    private static Segment conflict(List<String> block) {
        List<String> ours = new ArrayList<>();
        List<String> base = new ArrayList<>();
        List<String> theirs = new ArrayList<>();
        List<String> current = ours;
        for (int i = 1; i < block.size() - 1; i++) {
            String line = block.get(i);
            if (current == ours && isMarker(line, '|')) {
                current = base;
            } else if (current != theirs && isSeparator(line)) {
                current = theirs;
            } else {
                current.add(line);
            }
        }
        return new Segment(true, ours, base, theirs, block);
    }

    /** {@code <<<<<<<}, {@code |||||||} or {@code >>>>>>>} (seven of {@code c}, then the end or a space). */
    private static boolean isMarker(String line, char c) {
        if (line.length() < 7) {
            return false;
        }
        for (int i = 0; i < 7; i++) {
            if (line.charAt(i) != c) {
                return false;
            }
        }
        return line.length() == 7 || line.charAt(7) == ' ' || line.charAt(7) == '\r' || line.charAt(7) == '\n';
    }

    private static boolean isSeparator(String line) {
        return line.startsWith("=======") && line.substring(7).isBlank();
    }

    private static String lineEnd(List<String> raw) {
        return !raw.isEmpty() && raw.get(0).endsWith("\r\n") ? "\r\n" : "\n";
    }
}
