package cz.wingit.ui.common;

import java.awt.EventQueue;
import java.awt.SecondaryLoop;
import java.awt.Toolkit;
import java.util.function.Supplier;

/**
 * Runs a short Git read or write off the EDT and waits for it there without freezing the window (a
 * secondary event loop keeps painting and input going), for code that needs the answer before going on,
 * e.g. to decide which dialog to show.
 */
public final class OffEdt {

    private OffEdt() {
    }

    /**
     * Returns what {@code work} returns; a {@link RuntimeException} it throws is thrown here. Call on the
     * EDT (elsewhere {@code work} simply runs in the calling thread).
     *
     * @param name name of the worker thread
     */
    public static <T> T call(String name, Supplier<T> work) {
        if (!EventQueue.isDispatchThread()) {
            return work.get();
        }
        SecondaryLoop loop = Toolkit.getDefaultToolkit().getSystemEventQueue().createSecondaryLoop();
        Object[] result = {null};
        RuntimeException[] failure = {null};
        Thread worker = new Thread(() -> {
            try {
                result[0] = work.get();
            } catch (RuntimeException e) {
                failure[0] = e;
            } finally {
                EventQueue.invokeLater(loop::exit);
            }
        }, name);
        worker.setDaemon(true);
        worker.start();
        loop.enter();
        if (failure[0] != null) {
            throw failure[0];
        }
        @SuppressWarnings("unchecked")
        T value = (T) result[0];
        return value;
    }
}
