package cz.wingit.ui.about;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the latest WinGit release on GitHub. {@code /releases/latest} redirects to the page of the
 * newest release that is not a pre-release ({@code .../releases/tag/vX.Y.Z}); the version is read from
 * that address, so no API (and no JSON) is needed. Nothing about the user is sent.
 */
final class UpdateCheck {

    static final String LATEST = Links.SOURCE + "/releases/latest";
    private static final Duration TIMEOUT = Duration.ofSeconds(15);
    private static final Pattern TAG = Pattern.compile("/releases/tag/v?(\\d+(?:\\.\\d+)*(?:-[^/?#]*)?)/?$");
    private static final Pattern VERSION = Pattern.compile("(\\d+(?:\\.\\d+)*)(-.*)?");

    /** The latest release: its version and the address of its page. */
    record Release(String version, String url) {
    }

    private UpdateCheck() {
    }

    /** Asks GitHub for the latest release; blocking, call off the EDT. */
    static Release latest() throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(TIMEOUT)
                .build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(LATEST))
                .timeout(TIMEOUT)
                .header("User-Agent", "WinGit")
                .method("HEAD", HttpRequest.BodyPublishers.noBody())
                .build();
        HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
        String location = response.headers().firstValue("location")
                .orElseThrow(() -> new IOException("HTTP " + response.statusCode() + " without a redirect"));
        String url = URI.create(LATEST).resolve(location).toString();
        return release(url).orElseThrow(() -> new IOException("Unexpected release address: " + url));
    }

    /** {@code .../releases/tag/v0.5.0} -> release 0.5.0 at that address; empty for other addresses. */
    static Optional<Release> release(String url) {
        Matcher matcher = TAG.matcher(url);
        return matcher.find() ? Optional.of(new Release(matcher.group(1), url)) : Optional.empty();
    }

    /**
     * Whether {@code latest} is newer than {@code current}. Numbers are compared part by part
     * (0.10.0 > 0.9.9); with equal numbers a version with a suffix (0.5.0-SNAPSHOT, 0.5.0-beta) is
     * older than the plain one. An unknown current version (development build) is older than any release.
     */
    static boolean isNewer(String latest, String current) {
        if (current == null || current.isBlank()) {
            return true;
        }
        Matcher l = VERSION.matcher(latest.strip());
        Matcher c = VERSION.matcher(current.strip());
        if (!l.matches() || !c.matches()) {
            return !latest.strip().equals(current.strip());
        }
        String[] lp = l.group(1).split("\\.");
        String[] cp = c.group(1).split("\\.");
        for (int i = 0; i < Math.max(lp.length, cp.length); i++) {
            long a = i < lp.length ? Long.parseLong(lp[i]) : 0;
            long b = i < cp.length ? Long.parseLong(cp[i]) : 0;
            if (a != b) {
                return a > b;
            }
        }
        return l.group(2) == null && c.group(2) != null;
    }

    /** Whether this copy runs from a Microsoft Store (MSIX) install, which the Store updates itself. */
    static boolean installedFromStore() {
        String home = System.getProperty("java.home", "");
        return home.replace('/', '\\').toLowerCase(java.util.Locale.ROOT).contains("\\windowsapps\\");
    }
}
