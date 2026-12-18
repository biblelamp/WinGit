package cz.wingit.ui.common;

import java.awt.Frame;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

/**
 * Lays a window out again when the screen under it has changed: another resolution or scaling, or a monitor
 * disconnected (e.g. a laptop taken home from its dock, where Windows moves the window to the built-in display).
 * Java on Windows does not always handle that itself: the window keeps painting at its old size, and only a
 * corner of the new frame is drawn. The check runs when the window gets the screen configuration changed, is
 * activated or restored; a maximized window is restored and maximized again so that Windows gives it the new
 * size. Use on the EDT only.
 */
public final class ScreenChangeRepair {

    /** What of the window's screen matters for painting. */
    record ScreenState(Rectangle bounds, double scaleX, double scaleY, int screens) {

        static ScreenState of(Rectangle bounds, AffineTransform transform, int screens) {
            return new ScreenState(new Rectangle(bounds), transform.getScaleX(), transform.getScaleY(), screens);
        }
    }

    private final JFrame frame;
    private ScreenState last;

    private ScreenChangeRepair(JFrame frame) {
        this.frame = frame;
    }

    /** Starts watching {@code frame}; call once it is created. */
    public static void watch(JFrame frame) {
        ScreenChangeRepair repair = new ScreenChangeRepair(frame);
        frame.addPropertyChangeListener("graphicsConfiguration", e -> repair.check());
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                repair.last = repair.current(); // the starting point
            }

            @Override
            public void windowActivated(WindowEvent e) {
                repair.check();
            }

            @Override
            public void windowDeiconified(WindowEvent e) {
                repair.check();
            }
        });
    }

    private void check() {
        if (!frame.isDisplayable()) {
            return;
        }
        ScreenState now = current();
        if (last != null && !last.equals(now)) {
            relayout();
        }
        last = now;
    }

    private ScreenState current() {
        GraphicsConfiguration configuration = frame.getGraphicsConfiguration();
        int screens = GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices().length;
        return ScreenState.of(configuration.getBounds(), configuration.getDefaultTransform(), screens);
    }

    private void relayout() {
        int state = frame.getExtendedState();
        if ((state & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH && (state & Frame.ICONIFIED) == 0) {
            frame.setExtendedState(state & ~Frame.MAXIMIZED_BOTH);
            SwingUtilities.invokeLater(() -> {
                frame.setExtendedState(frame.getExtendedState() | Frame.MAXIMIZED_BOTH);
                repaint();
            });
        } else {
            repaint();
        }
    }

    private void repaint() {
        frame.getRootPane().revalidate();
        frame.repaint();
    }
}
