package cz.wingit.core.avatar;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Where the picture of a commit author is found by the e-mail of the commit. The e-mail itself is never part
 * of the address:
 * <ul>
 * <li>a GitHub "noreply" address names the account ({@code 123+name@users.noreply.github.com}): the picture
 * of that GitHub account, found by its number, or by its name if there is no number;</li>
 * <li>any other: Gravatar, found by the SHA-256 hash of the e-mail.</li>
 * </ul>
 */
public final class AvatarAddress {

    /** Requested width and height in pixels: enough for the history rows at 300% scaling and more. */
    static final int SIZE = 96;

    private static final Pattern GITHUB_NOREPLY =
            Pattern.compile("(?:(\\d+)\\+)?([a-z0-9-]+)(?:\\[bot])?@users\\.noreply\\.github\\.com");

    private AvatarAddress() {
    }

    /** The address of the picture; empty if {@code email} is not an e-mail address. */
    public static Optional<URI> of(String email) {
        String normalized = normalize(email);
        int at = normalized.indexOf('@');
        if (at <= 0 || at == normalized.length() - 1) {
            return Optional.empty();
        }
        Matcher github = GITHUB_NOREPLY.matcher(normalized);
        if (!github.matches()) {
            return Optional.of(URI.create("https://gravatar.com/avatar/" + sha256(normalized)
                    + "?s=" + SIZE + "&d=404"));
        }
        if (github.group(1) != null) {
            return Optional.of(URI.create("https://avatars.githubusercontent.com/u/" + github.group(1)
                    + "?s=" + SIZE));
        }
        return Optional.of(URI.create("https://github.com/"
                + URLEncoder.encode(github.group(2), StandardCharsets.UTF_8) + ".png?size=" + SIZE));
    }

    /** Without surrounding spaces and in lower case: the same person, the same picture. */
    public static String normalize(String email) {
        return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    }

    static String sha256(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every Java has SHA-256
        }
    }
}
