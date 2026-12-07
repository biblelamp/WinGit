package cz.wingit.core.diff;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TextFilesTest {

    @TempDir
    Path tempDir;

    @Test
    void textFilesAreRecognized() throws Exception {
        Path text = Files.writeString(tempDir.resolve("index.php"), "<?= $title ?>\r\nПривет\n",
                StandardCharsets.UTF_8);
        Path empty = Files.createFile(tempDir.resolve("empty"));
        Path binary = Files.write(tempDir.resolve("logo.png"), new byte[] {(byte) 0x89, 'P', 'N', 'G', 0, 0, 1});
        // a zero byte after the sample: still text, as for Git
        byte[] late = new byte[TextFiles.SAMPLE + 10];
        java.util.Arrays.fill(late, (byte) 'a');
        late[late.length - 1] = 0;
        Path lateZero = Files.write(tempDir.resolve("big.txt"), late);

        assertThat(TextFiles.isText(text)).isTrue();
        assertThat(TextFiles.isText(empty)).isTrue();
        assertThat(TextFiles.isText(lateZero)).isTrue();
        assertThat(TextFiles.isText(binary)).isFalse();
        assertThat(TextFiles.isText(tempDir)).isFalse();
        assertThat(TextFiles.isText(tempDir.resolve("missing.txt"))).isFalse();
    }
}
