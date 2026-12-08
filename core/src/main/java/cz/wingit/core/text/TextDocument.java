package cz.wingit.core.text;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.github.difflib.DiffUtils;
import com.github.difflib.patch.AbstractDelta;

/**
 * The text of a file as an editor shows it, and how to write an edited text back the way the file was
 * written: the same encoding (and byte order mark) and the same line endings. The text itself has only
 * {@code \n}; each line keeps the ending it had in the file (also in a file with mixed endings), new lines
 * get the most common one. Saving the unchanged text gives the very same bytes.
 * <p>
 * The encoding is read from a byte order mark (UTF-8, UTF-16); without one the file is UTF-8 if it is valid
 * UTF-8, otherwise in the encoding chosen for its repository or the system's encoding (or ISO-8859-1, which
 * reads any bytes).
 */
public final class TextDocument {

    /** Larger files are not opened: a simple editor would be slow with them. */
    public static final long MAX_SIZE = 20L * 1024 * 1024;

    /** Bytes looked at to tell text from binary data, as Git does. */
    private static final int SAMPLE = 8000;

    private static final byte[] UTF8_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    private static final byte[] UTF16LE_BOM = {(byte) 0xFF, (byte) 0xFE};
    private static final byte[] UTF16BE_BOM = {(byte) 0xFE, (byte) 0xFF};

    /** The line endings of a file. */
    public enum LineEndings {
        /** {@code \r\n} (Windows). */
        CRLF,
        /** {@code \n} (Linux, macOS). */
        LF,
        /** {@code \r} alone (old Mac files). */
        CR,
        /** More than one kind. */
        MIXED,
        /** No line break at all (one line). */
        NONE
    }

    private final Charset charset;
    private final byte[] bom;
    private final String text;
    /** The lines of {@link #text} (split at {@code \n}; the last one has no ending). */
    private final List<String> lines;
    /** The ending of each line but the last, as in the file. */
    private final List<String> endings;
    /** The ending of added lines. */
    private final String newLine;

    private TextDocument(Charset charset, byte[] bom, List<String> lines, List<String> endings) {
        this.charset = charset;
        this.bom = bom;
        this.lines = lines;
        this.endings = endings;
        this.text = String.join("\n", lines);
        this.newLine = mostCommon(endings);
    }

    /**
     * Reads {@code file}. Call off the EDT.
     *
     * @throws NotTextException if the file holds binary data or is larger than {@link #MAX_SIZE}
     * @throws IOException      if it cannot be read
     */
    public static TextDocument read(Path file) throws IOException {
        return read(file, TextDecoding.systemCharset());
    }

    /**
     * Reads {@code file}; without a byte order mark a text that is not UTF-8 is read in {@code fallback}
     * (the encoding chosen for its repository, see {@link RepositoryEncoding}). Call off the EDT.
     *
     * @throws NotTextException if the file holds binary data or is larger than {@link #MAX_SIZE}
     * @throws IOException      if it cannot be read
     */
    public static TextDocument read(Path file, Charset fallback) throws IOException {
        if (Files.size(file) > MAX_SIZE) {
            throw new NotTextException(file.toString(), true);
        }
        try {
            return decode(Files.readAllBytes(file), fallback);
        } catch (NotTextException e) {
            throw new NotTextException(file.toString(), false);
        }
    }

    /** The document of the bytes of a file. */
    static TextDocument decode(byte[] bytes) throws NotTextException {
        return decode(bytes, TextDecoding.systemCharset());
    }

    /** The document of the bytes of a file; {@code fallback} for a text that is not UTF-8. */
    static TextDocument decode(byte[] bytes, Charset fallback) throws NotTextException {
        TextDocument marked = startsWith(bytes, UTF8_BOM) ? of(bytes, StandardCharsets.UTF_8, UTF8_BOM)
                : startsWith(bytes, UTF16LE_BOM) ? of(bytes, StandardCharsets.UTF_16LE, UTF16LE_BOM)
                : startsWith(bytes, UTF16BE_BOM) ? of(bytes, StandardCharsets.UTF_16BE, UTF16BE_BOM)
                : null;
        if (marked != null) {
            return marked; // otherwise the mark was a coincidence
        }
        if (hasNul(bytes)) {
            throw new NotTextException("", false);
        }
        for (Charset charset : new Charset[] {StandardCharsets.UTF_8, fallback}) {
            TextDocument document = of(bytes, charset, new byte[0]);
            if (document != null) {
                return document;
            }
        }
        return of(bytes, StandardCharsets.ISO_8859_1, new byte[0]); // any bytes, and back to the same ones
    }

    /** The document if the bytes after {@code bom} are valid in {@code charset} and encode back to themselves. */
    private static TextDocument of(byte[] bytes, Charset charset, byte[] bom) {
        String decoded;
        try {
            CharsetDecoder decoder = charset.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT);
            decoded = decoder.decode(ByteBuffer.wrap(bytes, bom.length, bytes.length - bom.length)).toString();
        } catch (CharacterCodingException e) {
            return null;
        }
        List<String> lines = new ArrayList<>();
        List<String> endings = new ArrayList<>();
        int start = 0;
        int i = 0;
        while (i < decoded.length()) {
            char c = decoded.charAt(i);
            if (c == '\n' || c == '\r') {
                int end = c == '\r' && i + 1 < decoded.length() && decoded.charAt(i + 1) == '\n' ? i + 2 : i + 1;
                lines.add(decoded.substring(start, i));
                endings.add(decoded.substring(i, end));
                start = end;
                i = end;
            } else {
                i++;
            }
        }
        lines.add(decoded.substring(start));
        TextDocument document = new TextDocument(charset, bom, lines, endings);
        try {
            if (!Arrays.equals(document.encode(document.text), bytes)) {
                return null; // would not save as it was
            }
        } catch (UnencodableTextException e) {
            return null;
        }
        return document;
    }

    /** The text with {@code \n} line breaks. */
    public String text() {
        return text;
    }

    /** The encoding as shown to the user: {@code UTF-8}, {@code UTF-8 BOM}, {@code UTF-16 LE BOM}, {@code windows-1251}. */
    public String encodingName() {
        if (charset.equals(StandardCharsets.UTF_16LE)) {
            return "UTF-16 LE BOM";
        }
        if (charset.equals(StandardCharsets.UTF_16BE)) {
            return "UTF-16 BE BOM";
        }
        String name = charset.equals(StandardCharsets.UTF_8) ? "UTF-8" : charset.name();
        return bom.length > 0 ? name + " BOM" : name;
    }

    public LineEndings lineEndings() {
        if (endings.isEmpty()) {
            return LineEndings.NONE;
        }
        String first = endings.get(0);
        for (String ending : endings) {
            if (!ending.equals(first)) {
                return LineEndings.MIXED;
            }
        }
        return "\r\n".equals(first) ? LineEndings.CRLF : "\n".equals(first) ? LineEndings.LF : LineEndings.CR;
    }

    /**
     * The bytes of the file with {@code edited} (with {@code \n} line breaks) as its text: the encoding and
     * byte order mark of this document; the lines that stayed keep their endings.
     *
     * @throws UnencodableTextException if a character cannot be written in the encoding of the file
     */
    public byte[] encode(String edited) throws UnencodableTextException {
        List<String> editedLines = Arrays.asList(edited.split("\n", -1));
        List<String> editedEndings = endingsFor(editedLines);
        StringBuilder out = new StringBuilder(edited.length() + editedEndings.size());
        for (int i = 0; i < editedLines.size(); i++) {
            out.append(editedLines.get(i));
            if (i < editedEndings.size()) {
                out.append(editedEndings.get(i));
            }
        }
        CharsetEncoder encoder = charset.newEncoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        ByteBuffer encoded;
        try {
            encoded = encoder.encode(CharBuffer.wrap(out));
        } catch (CharacterCodingException e) {
            throw unencodable(editedLines);
        }
        byte[] bytes = new byte[bom.length + encoded.remaining()];
        System.arraycopy(bom, 0, bytes, 0, bom.length);
        encoded.get(bytes, bom.length, encoded.remaining());
        return bytes;
    }

    /**
     * Writes {@code edited} to {@code file} (see {@link #encode}) and returns the document of what is in the
     * file now. Call off the EDT.
     */
    public TextDocument write(Path file, String edited) throws IOException {
        byte[] bytes = encode(edited);
        Files.write(file, bytes);
        TextDocument saved = of(bytes, charset, bom);
        return saved != null ? saved : this;
    }

    /** The ending of each line of {@code editedLines} but the last. */
    private List<String> endingsFor(List<String> editedLines) {
        int count = editedLines.size() - 1;
        List<String> result = new ArrayList<>(count);
        LineEndings kind = lineEndings();
        if (kind != LineEndings.MIXED) {
            for (int i = 0; i < count; i++) {
                result.add(newLine);
            }
            return result;
        }
        // Mixed: the lines that stayed (or were only changed within) keep the ending they had.
        for (int i = 0; i < count; i++) {
            result.add(null);
        }
        int from = 0;
        int to = 0;
        for (AbstractDelta<String> delta : DiffUtils.diff(lines, editedLines).getDeltas()) {
            int sourceStart = delta.getSource().getPosition();
            while (from < sourceStart) {
                keep(result, from++, to++);
            }
            int changed = Math.min(delta.getSource().size(), delta.getTarget().size());
            for (int k = 0; k < changed; k++) {
                keep(result, from + k, to + k);
            }
            from += delta.getSource().size();
            to += delta.getTarget().size();
        }
        while (from < lines.size() && to < editedLines.size()) {
            keep(result, from++, to++);
        }
        result.replaceAll(ending -> ending == null ? newLine : ending);
        return result;
    }

    private void keep(List<String> result, int from, int to) {
        if (from < endings.size() && to < result.size()) {
            result.set(to, endings.get(from));
        }
    }

    /** Points at the first character of {@code editedLines} the encoding cannot write. */
    private UnencodableTextException unencodable(List<String> editedLines) {
        CharsetEncoder encoder = charset.newEncoder();
        for (int line = 0; line < editedLines.size(); line++) {
            String value = editedLines.get(line);
            int i = 0;
            while (i < value.length()) {
                int codePoint = value.codePointAt(i);
                String character = new String(Character.toChars(codePoint));
                if (!encoder.canEncode(character)) {
                    return new UnencodableTextException(character, line + 1, i + 1, encodingName());
                }
                i += Character.charCount(codePoint);
            }
        }
        return new UnencodableTextException("?", 1, 1, encodingName());
    }

    /** The most common ending; the system's for a text without line breaks. */
    private static String mostCommon(List<String> endings) {
        Map<String, Integer> counts = new HashMap<>();
        String best = null;
        for (String ending : endings) {
            int count = counts.merge(ending, 1, Integer::sum);
            if (best == null || count > counts.get(best)) {
                best = ending;
            }
        }
        return best != null ? best : System.lineSeparator();
    }

    /** Binary data as Git tells it: a NUL byte near the start (text in UTF-16 has a byte order mark). */
    private static boolean hasNul(byte[] bytes) {
        for (int i = 0; i < Math.min(bytes.length, SAMPLE); i++) {
            if (bytes[i] == 0) {
                return true;
            }
        }
        return false;
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix) {
        return bytes.length >= prefix.length && Arrays.equals(bytes, 0, prefix.length, prefix, 0, prefix.length);
    }
}
