package cz.wingit.ui;

import java.awt.Font;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

import org.fife.ui.rtextarea.RTextAreaBase;

/**
 * Font of the text in the diff, as chosen in the Settings dialog. Family and size can each stay at the
 * default: the monospaced font of RSyntaxTextArea (Consolas 13 on Windows, if installed).
 * <p>
 * The font in use is kept for the whole application ({@link #current()}); text areas follow a change
 * through {@link #addChangeListener}, so a new font applies without a restart.
 *
 * @param family the font family; empty for the default
 * @param size   in points, {@link #MIN_SIZE}..{@link #MAX_SIZE}; 0 for the default size
 */
public record EditorFont(String family, int size) {

    public static final int MIN_SIZE = 6;
    public static final int MAX_SIZE = 48;
    public static final EditorFont DEFAULT = new EditorFont("", 0);

    private static volatile EditorFont current = DEFAULT;
    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();

    public EditorFont {
        family = Objects.requireNonNull(family, "family").strip();
        if (size != 0 && (size < MIN_SIZE || size > MAX_SIZE)) {
            throw new IllegalArgumentException("size out of range: " + size);
        }
    }

    /** Clamps a stored or typed size into the allowed range. */
    public static int clamp(int size) {
        return Math.max(MIN_SIZE, Math.min(MAX_SIZE, size));
    }

    /** The default font of the diff (family and size). */
    public static Font defaultFont() {
        return RTextAreaBase.getDefaultFont();
    }

    /** Whether {@code family} is an installed font family (Java otherwise falls back to "Dialog"). */
    public static boolean installed(String family) {
        return !family.isBlank() && new Font(family, Font.PLAIN, 12).getFamily().equalsIgnoreCase(family);
    }

    /** The size in points: the chosen one, or that of the default font. */
    public int effectiveSize() {
        return size == 0 ? defaultFont().getSize() : size;
    }

    /** The font to paint with: the default family where none is chosen or the chosen one is not installed. */
    public Font toFont() {
        Font base = defaultFont();
        Font font = installed(family) ? new Font(family, Font.PLAIN, base.getSize()) : base;
        return size == 0 ? font : font.deriveFont((float) size);
    }

    /** The font the diff uses now. */
    public static EditorFont current() {
        return current;
    }

    /** Uses {@code font} from now on and tells the listeners if it changed. Call on the EDT. */
    public static void setCurrent(EditorFont font) {
        Objects.requireNonNull(font, "font");
        if (font.equals(current)) {
            return;
        }
        current = font;
        LISTENERS.forEach(Runnable::run);
    }

    /** {@code listener} runs on the EDT after each change of {@link #current()}. */
    public static void addChangeListener(Runnable listener) {
        LISTENERS.add(listener);
    }

    public static void removeChangeListener(Runnable listener) {
        LISTENERS.remove(listener);
    }
}
