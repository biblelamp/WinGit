package cz.wingit.ui.history;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;

import org.junit.jupiter.api.Test;

class InitialsTest {

    @Test
    void firstLettersOfTheFirstAndLastWord() {
        assertThat(of("Jan Novák")).isEqualTo("JN");
        assertThat(of("Анна Сергеевна Петрова")).isEqualTo("АП");
        assertThat(of("john.smith")).isEqualTo("JS");
        assertThat(of("Šimon  Žák (external)")).isEqualTo("ŠŽ");
        assertThat(of("dependabot[bot]")).isEqualTo("DB");
    }

    @Test
    void singleWordGivesTwoLetters() {
        assertThat(of("root")).isEqualTo("RO");
        assertThat(of("x")).isEqualTo("X");
        assertThat(of("(nick)")).isEqualTo("NI");
        assertThat(of("山田太郎")).isEqualTo("山");
    }

    @Test
    void withoutANameTheEmailIsUsed() {
        assertThat(Initials.of("", "jan.novak@example.invalid")).isEqualTo("JN");
        assertThat(Initials.of("--", "")).isEqualTo("?");
    }

    @Test
    void colorFollowsTheEmailNotTheSpellingOfTheName() {
        assertThat(Initials.color("Jan Novák", "jan@example.invalid"))
                .isEqualTo(Initials.color("jnovak", "Jan@Example.invalid"));
    }

    @Test
    void whiteLettersAreReadableOnAllColors() {
        for (Color color : Initials.COLORS) {
            assertThat(1.05 / (luminance(color) + 0.05)).as(color.toString()).isGreaterThanOrEqualTo(4.5);
        }
    }

    private static String of(String name) {
        return Initials.of(name, "someone@example.invalid");
    }

    /** Relative luminance as defined by WCAG. */
    private static double luminance(Color color) {
        return 0.2126 * linear(color.getRed()) + 0.7152 * linear(color.getGreen())
                + 0.0722 * linear(color.getBlue());
    }

    private static double linear(int channel) {
        double c = channel / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
}
