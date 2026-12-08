package cz.wingit.core.text;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnsupportedCharsetException;
import java.util.Optional;

/**
 * Reads the text of a file whose encoding nobody told us: UTF-8 if the bytes are valid UTF-8, otherwise the
 * fallback encoding (the one chosen for the repository, else the system's encoding of text files, for
 * example windows-1252 on an English Windows) if they are valid in it, otherwise ISO-8859-1, which reads
 * any bytes. Line endings are kept as they are.
 */
public final class TextDecoding {

    private TextDecoding() {
    }

    /** The text of {@code bytes} with the system's encoding as the fallback. */
    public static String decode(byte[] bytes) {
        return decode(bytes, systemCharset());
    }

    /** The text of {@code bytes} (see the class description). */
    public static String decode(byte[] bytes, Charset fallback) {
        for (Charset charset : new Charset[] {StandardCharsets.UTF_8, fallback}) {
            String text = decodeStrictly(bytes, charset);
            if (text != null) {
                return text;
            }
        }
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }

    /** The text of {@code bytes} in {@code charset}, {@code null} if they are not valid in it. */
    static String decodeStrictly(byte[] bytes, Charset charset) {
        try {
            return charset.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    /** The encoding named {@code name}; empty for a blank or unknown name. */
    public static Optional<Charset> charset(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Charset.forName(name.strip()));
        } catch (IllegalCharsetNameException | UnsupportedCharsetException e) {
            return Optional.empty();
        }
    }

    /** The encoding of text files of the system (Java 17 tells it in {@code native.encoding}). */
    public static Charset systemCharset() {
        return charset(System.getProperty("native.encoding")).orElse(Charset.defaultCharset());
    }
}
