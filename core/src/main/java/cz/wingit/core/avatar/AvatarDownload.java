package cz.wingit.core.avatar;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Downloads pictures over HTTPS. Sends nothing but the address. */
final class AvatarDownload implements AvatarStore.Download {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final int TOTAL_TIMEOUT_SECONDS = 30;
    private static final int MAX_BYTES = 1024 * 1024;

    private HttpClient client;

    @Override
    public Optional<byte[]> get(URI address) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(address)
                .timeout(Duration.ofSeconds(TOTAL_TIMEOUT_SECONDS))
                .header("User-Agent", "WinGit")
                .build();
        // The request's own timeout ends with the headers; this one covers the body too.
        CompletableFuture<HttpResponse<byte[]>> answer =
                client().sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
        try {
            HttpResponse<byte[]> response = answer.get(TOTAL_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return picture(response.statusCode(), response.headers().firstValue("Content-Type").orElse(""),
                    response.body());
        } catch (ExecutionException e) {
            throw new IOException(e.getCause());
        } catch (TimeoutException e) {
            throw new IOException("No answer from " + address.getHost(), e);
        } finally {
            answer.cancel(true);
        }
    }

    /**
     * The picture of an answer; empty if the server has none. Anything else (an overloaded server, the
     * sign-in page of a public Wi-Fi, ...) says nothing about the picture.
     */
    static Optional<byte[]> picture(int status, String contentType, byte[] body) throws IOException {
        if (status == 404 || status == 410) {
            return Optional.empty();
        }
        if (status != 200 || !contentType.startsWith("image/") || body.length == 0 || body.length > MAX_BYTES) {
            throw new IOException("Not a picture: HTTP " + status + ", " + contentType);
        }
        return Optional.of(body);
    }

    /** Created with the first download: without pictures from the internet there is no client at all. */
    private synchronized HttpClient client() {
        if (client == null) {
            client = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .connectTimeout(CONNECT_TIMEOUT)
                    .build();
        }
        return client;
    }
}
