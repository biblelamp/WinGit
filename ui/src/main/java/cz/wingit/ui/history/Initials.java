package cz.wingit.ui.history;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cz.wingit.core.avatar.AvatarAddress;

/**
 * Stands for a commit author without a picture: one or two letters of the name, on a color that is always
 * the same for the author.
 */
final class Initials {

    /** Dark enough for white letters in both themes. */
    static final Color[] COLORS = {
            new Color(0x0E7490), new Color(0xB3501C), new Color(0x2E7D32), new Color(0xA8326A),
            new Color(0x6A4BB0), new Color(0x00756A), new Color(0x1F6FB5), new Color(0x4A5BC0),
            new Color(0xB93A32), new Color(0x546575), new Color(0x4D7C0F), new Color(0x8A3FA0),
    };

    private static final Pattern IN_PARENTHESES = Pattern.compile("\\([^)]*\\)");
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N}\\p{M}'’]*");

    private Initials() {
    }

    /**
     * First letters of the first and the last word of {@code name} ("Jan Novák" -> "JN"), the first two letters
     * of a single word ("root" -> "RO"), one character of a Chinese or Japanese name. Without a name taken
     * from the part of {@code email} before the "@"; "?" if there is nothing to take.
     */
    static String of(String name, String email) {
        List<String> words = words(IN_PARENTHESES.matcher(name).replaceAll(" "));
        if (words.isEmpty()) {
            words = words(name);
        }
        if (words.isEmpty()) {
            words = words(email.replaceFirst("@.*", ""));
        }
        if (words.isEmpty()) {
            return "?";
        }
        String first = words.get(0);
        if (Character.isIdeographic(first.codePointAt(0))) {
            return letters(first, 1);
        }
        String initials = words.size() == 1 ? letters(first, 2)
                : letters(first, 1) + letters(words.get(words.size() - 1), 1);
        return initials.toUpperCase(Locale.ROOT);
    }

    private static List<String> words(String text) {
        List<String> words = new ArrayList<>();
        Matcher matcher = WORD.matcher(text);
        while (matcher.find()) {
            words.add(matcher.group());
        }
        return words;
    }

    /** At most the first {@code count} characters, also those outside the basic plane. */
    private static String letters(String word, int count) {
        int length = word.codePointCount(0, word.length());
        return word.substring(0, word.offsetByCodePoints(0, Math.min(count, length)));
    }

    /** The color of the author: by the e-mail, so it stays when the name is written differently. */
    static Color color(String name, String email) {
        String key = AvatarAddress.normalize(email);
        int hash = (key.isEmpty() ? name : key).hashCode() * 0x9E3779B9; // mixes similar addresses apart
        return COLORS[Math.floorMod(hash >>> 16, COLORS.length)];
    }
}
