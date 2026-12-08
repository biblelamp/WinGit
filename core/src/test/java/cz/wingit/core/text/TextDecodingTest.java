package cz.wingit.core.text;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TextDecodingTest {

    private static final String RUSSIAN = "Привет, мир!\r\nВторая строка\n";

    private String nativeEncoding;

    @BeforeEach
    void rememberEncoding() {
        nativeEncoding = System.getProperty("native.encoding");
    }

    @AfterEach
    void restoreEncoding() {
        if (nativeEncoding == null) {
            System.clearProperty("native.encoding");
        } else {
            System.setProperty("native.encoding", nativeEncoding);
        }
    }

    @Test
    void readsUtf8AndKeepsLineEndings() {
        assertThat(TextDecoding.decode(RUSSIAN.getBytes(StandardCharsets.UTF_8))).isEqualTo(RUSSIAN);
    }

    @Test
    void readsOtherTextInTheSystemEncoding() {
        System.setProperty("native.encoding", "windows-1251");

        assertThat(TextDecoding.decode(RUSSIAN.getBytes(Charset.forName("windows-1251")))).isEqualTo(RUSSIAN);
    }

    @Test
    void fallsBackToLatin1WhenNothingFits() {
        System.setProperty("native.encoding", "UTF-8");
        byte[] bytes = {'a', (byte) 0xE9, 'b'};

        assertThat(TextDecoding.decode(bytes)).isEqualTo("aéb");
    }
}
