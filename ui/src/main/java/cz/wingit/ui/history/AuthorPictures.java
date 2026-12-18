package cz.wingit.ui.history;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import javax.swing.SwingUtilities;

import cz.wingit.core.avatar.AvatarAddress;

/**
 * Pictures of commit authors from the internet, for all history tables. Off until {@link #setDisplay chosen}: it
 * tells other servers whose commits are shown. Pictures are loaded in the background when they are first
 * painted, so only for authors the user sees.
 * <p>
 * Use on the EDT.
 */
public final class AuthorPictures {

    /** Where the pictures come from, e.g. {@code AvatarStore::load}; called off the EDT. */
    @FunctionalInterface
    public interface Source {

        /** The picture; empty if there is none. Fails if that is not known now (e.g. no connection). */
        Optional<byte[]> load(URI address) throws IOException, InterruptedException;
    }

    private static final int THREADS = 4;
    private static final int MAX_AUTHORS = 1000;
    private static final long RETRY_MILLIS = TimeUnit.MINUTES.toMillis(10);

    private static final AuthorPictures SHARED = new AuthorPictures(backgroundThreads(), SwingUtilities::invokeLater);

    private final Executor background;
    private final Executor eventThread;
    private final List<Runnable> listeners = new ArrayList<>();
    /** By e-mail; the authors not painted for the longest time are forgotten first. */
    private final Map<String, Entry> entries = new LinkedHashMap<>(16, 0.75f, true) {
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Entry> eldest) {
            return size() > MAX_AUTHORS;
        }
    };
    private Source source;
    /** Read by the background threads: what still waits there is not asked for once this is off. */
    private volatile AuthorDisplay display = AuthorDisplay.DEFAULT;

    /** What is known about the picture of one author. */
    private static final class Entry {
        /** {@code null}: none, or not loaded yet. */
        private AuthorPicture picture;
        /** When to ask again after a failure. */
        private long retryAt = Long.MAX_VALUE;
    }

    AuthorPictures(Executor background, Executor eventThread) {
        this.background = background;
        this.eventThread = eventThread;
    }

    /** The pictures used by the whole application. */
    public static AuthorPictures shared() {
        return SHARED;
    }

    private static Executor backgroundThreads() {
        ThreadPoolExecutor pool = new ThreadPoolExecutor(THREADS, THREADS, 30, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(), task -> {
                    Thread thread = new Thread(task, "wingit-author-pictures");
                    thread.setDaemon(true);
                    return thread;
                });
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }

    public void setSource(Source source) {
        this.source = source;
    }

    /** What the history shows before the names; applies to the open tables at once. */
    public void setDisplay(AuthorDisplay display) {
        if (this.display == display) {
            return;
        }
        this.display = display;
        entries.clear();
        changed();
    }

    AuthorDisplay display() {
        return display;
    }

    /** {@code listener} runs whenever tables should be painted again. */
    void addChangeListener(Runnable listener) {
        listeners.add(listener);
    }

    void removeChangeListener(Runnable listener) {
        listeners.remove(listener);
    }

    private void changed() {
        List.copyOf(listeners).forEach(Runnable::run);
    }

    /**
     * The picture of the author with {@code email}; {@code null} if there is none, pictures are off, or it is
     * still being loaded (the listeners are told when it is here).
     */
    AuthorPicture get(String email) {
        if (display != AuthorDisplay.PICTURES || source == null) {
            return null;
        }
        String key = AvatarAddress.normalize(email);
        Entry entry = entries.get(key);
        if (entry == null) {
            entry = new Entry();
            entries.put(key, entry);
            load(key, entry);
        } else if (System.currentTimeMillis() >= entry.retryAt) {
            entry.retryAt = Long.MAX_VALUE;
            load(key, entry);
        }
        return entry.picture;
    }

    private void load(String email, Entry entry) {
        Optional<URI> address = AvatarAddress.of(email);
        if (address.isEmpty()) {
            return;
        }
        Source from = source;
        background.execute(() -> {
            if (display != AuthorDisplay.PICTURES) {
                return;
            }
            try {
                Optional<byte[]> content = from.load(address.get());
                if (content.isPresent()) {
                    AuthorPicture picture = AuthorPicture.read(content.get());
                    eventThread.execute(() -> {
                        entry.picture = picture;
                        changed();
                    });
                }
            } catch (IOException | RuntimeException e) {
                // Not worth a message: the initials stay, and the picture is tried again later.
                eventThread.execute(() -> entry.retryAt = System.currentTimeMillis() + RETRY_MILLIS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }
}
