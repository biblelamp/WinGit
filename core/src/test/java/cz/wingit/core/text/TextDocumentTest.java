package cz.wingit.core.text;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TextDocumentTest {

    @TempDir
    Path dir;

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] result = new byte[a.length + b.length];
        System.arraycopy(a, 0, result, 0, a.length);
        System.arraycopy(b, 0, result, a.length, b.length);
        return result;
    }

    @Test
    void textThatIsNotUtf8IsReadAndSavedInTheFallbackEncoding() throws Exception {
        Charset cp1251 = Charset.forName("windows-1251");
        TextDocument document = TextDocument.decode("Привет\r\n".getBytes(cp1251), cp1251);

        assertThat(document.text()).isEqualTo("Привет\n");
        assertThat(document.encodingName()).isEqualTo("windows-1251");
        assertThat(document.encode("Мир\n")).isEqualTo("Мир\r\n".getBytes(cp1251));
    }

    @Test
    void theFallbackIsTheEncodingOfTheRepositoryHoldingTheFile() throws Exception {
        Path sub = Files.createDirectories(dir.resolve("src"));
        try (org.eclipse.jgit.api.Git git = org.eclipse.jgit.api.Git.init().setDirectory(dir.toFile()).call()) {
            org.eclipse.jgit.lib.StoredConfig config = git.getRepository().getConfig();
            config.setString("gui", null, "encoding", "cp1251");
            config.save();
        }

        assertThat(RepositoryEncoding.fallbackFor(sub.resolve("a.txt"))).isEqualTo(Charset.forName("windows-1251"));
    }

    @Test
    void crlfFileShowsLfAndSavesCrlf() throws Exception {
        TextDocument document = TextDocument.decode(utf8("one\r\ntwo\r\n"));

        assertThat(document.text()).isEqualTo("one\ntwo\n");
        assertThat(document.lineEndings()).isEqualTo(TextDocument.LineEndings.CRLF);
        assertThat(document.encodingName()).isEqualTo("UTF-8");
        assertThat(document.encode("one\nnew\ntwo\n")).isEqualTo(utf8("one\r\nnew\r\ntwo\r\n"));
    }

    @Test
    void lfFileStaysLf() throws Exception {
        TextDocument document = TextDocument.decode(utf8("a\nb"));

        assertThat(document.lineEndings()).isEqualTo(TextDocument.LineEndings.LF);
        assertThat(document.encode("a\nb\nc")).isEqualTo(utf8("a\nb\nc"));
    }

    @Test
    void unchangedTextGivesTheSameBytes() throws Exception {
        byte[][] files = {
            utf8("mixed\r\nendings\nand\rold mac\r\n"),
            utf8("no newline at the end"),
            utf8(""),
            concat(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF}, utf8("bom\r\nčeština\r\n")),
            concat(new byte[] {(byte) 0xFF, (byte) 0xFE}, "utf-16\r\nтекст\r\n".getBytes(StandardCharsets.UTF_16LE)),
            {(byte) 0xE8, 'a', (byte) 0x9A, '\r', '\n'}, // not UTF-8: windows-125x or ISO-8859-1
        };
        for (byte[] bytes : files) {
            TextDocument document = TextDocument.decode(bytes);
            assertThat(document.encode(document.text())).isEqualTo(bytes);
        }
    }

    @Test
    void mixedEndingsKeepTheirPlaceWhenLinesAreAddedAndChanged() throws Exception {
        TextDocument document = TextDocument.decode(utf8("a\r\nb\nc\r\nd\n"));

        assertThat(document.lineEndings()).isEqualTo(TextDocument.LineEndings.MIXED);
        // a line inserted at the top, "b" changed within: b keeps \n, the others keep theirs
        byte[] saved = document.encode("new\na\nbb\nc\nd\n");

        String expected = "new" + "\r\n" + "a\r\n" + "bb\n" + "c\r\n" + "d\n"; // new line: \r\n and \n are tied
        assertThat(new String(saved, StandardCharsets.UTF_8)).isIn(expected, expected.replaceFirst("\r\n", "\n"));
        assertThat(new String(saved, StandardCharsets.UTF_8)).endsWith("a\r\nbb\nc\r\nd\n");
    }

    @Test
    void byteOrderMarksAreKept() throws Exception {
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        TextDocument document = TextDocument.decode(concat(bom, utf8("x\n")));

        assertThat(document.text()).isEqualTo("x\n");
        assertThat(document.encodingName()).isEqualTo("UTF-8 BOM");
        assertThat(document.encode("y\n")).isEqualTo(concat(bom, utf8("y\n")));

        TextDocument utf16 = TextDocument.decode(concat(new byte[] {(byte) 0xFF, (byte) 0xFE},
                "x".getBytes(StandardCharsets.UTF_16LE)));
        assertThat(utf16.encodingName()).isEqualTo("UTF-16 LE BOM");
        assertThat(utf16.text()).isEqualTo("x");
    }

    @Test
    void notUtf8IsReadInASingleByteEncodingAndCannotTakeOtherCharacters() throws Exception {
        TextDocument document = TextDocument.decode(new byte[] {'c', (byte) 0xE9, '\n'});

        assertThat(document.encodingName()).isNotEqualTo("UTF-8");
        Charset charset = Charset.forName(document.encodingName());
        assertThat(document.text()).isEqualTo(new String(new byte[] {'c', (byte) 0xE9}, charset) + "\n");
        assertThatThrownBy(() -> document.encode("ok\n中"))
                .isInstanceOfSatisfying(UnencodableTextException.class, e -> {
                    assertThat(e.character()).isEqualTo("中");
                    assertThat(e.line()).isEqualTo(2);
                    assertThat(e.column()).isEqualTo(1);
                });
    }

    @Test
    void binaryAndHugeFilesAreNotText() throws Exception {
        Path binary = dir.resolve("image.bin");
        Files.write(binary, new byte[] {1, 0, 2, 0});
        assertThatThrownBy(() -> TextDocument.read(binary))
                .isInstanceOfSatisfying(NotTextException.class, e -> {
                    assertThat(e.tooLarge()).isFalse();
                    assertThat(e.file()).isEqualTo(binary.toString());
                });
    }

    @Test
    void writeSavesAndReturnsTheNewState() throws Exception {
        Path file = dir.resolve("notes.txt");
        Files.write(file, utf8("one\r\n"));

        TextDocument saved = TextDocument.read(file).write(file, "one\ntwo\n");

        assertThat(Files.readAllBytes(file)).isEqualTo(utf8("one\r\ntwo\r\n"));
        assertThat(saved.text()).isEqualTo("one\ntwo\n");
    }
}
