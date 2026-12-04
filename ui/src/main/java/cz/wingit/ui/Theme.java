package cz.wingit.ui;

import java.awt.Color;
import java.util.Locale;

import javax.swing.UIManager;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;

/**
 * Installs the FlatLaf look and feel. Lists, tables and trees get a light selection background on which
 * rows keep their normal text colors (dimmed branches, ref labels stay readable); while the component
 * has no focus the selection is gray.
 */
public final class Theme {

    public enum Mode {
        /** Light or dark as the operating system asks ({@link SystemTheme}); see {@link #resolve}. */
        SYSTEM,
        LIGHT, DARK,
        /** Near-black backgrounds and bright text ({@link WinGitDarkContrastLaf}). */
        DARK_CONTRAST;

        /** Value used in settings. */
        public String code() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** Whether this is one of the dark themes; {@code false} for {@link #SYSTEM} (resolve it first). */
        public boolean isDark() {
            return this == DARK || this == DARK_CONTRAST;
        }

        /** Parses a {@link #code()}; unknown or missing values give {@link #LIGHT}. */
        public static Mode fromCode(String code) {
            if (code != null) {
                for (Mode mode : values()) {
                    if (code.trim().equalsIgnoreCase(mode.code())) {
                        return mode;
                    }
                }
            }
            return LIGHT;
        }
    }

    /** Selection background of lists, tables and trees. */
    public static final Color SELECTION_LIGHT = new Color(0xCCE8FF);
    public static final Color SELECTION_DARK = new Color(0x2F4B6B);
    /** Selection background while the component has no focus. */
    public static final Color SELECTION_INACTIVE_LIGHT = new Color(0xDADADA);
    public static final Color SELECTION_INACTIVE_DARK = new Color(0x45484C);
    /** Inactive selection of the high-contrast dark theme, on its darker lists. */
    public static final Color SELECTION_INACTIVE_DARK_CONTRAST = new Color(0x3A3A3E);

    private static volatile Mode current = Mode.LIGHT;

    private Theme() {
    }

    /** The installed mode. */
    public static Mode current() {
        return current;
    }

    /**
     * {@code mode} itself, or for {@link Mode#SYSTEM} {@link Mode#DARK} or {@link Mode#LIGHT} as the operating
     * system asks. May run a short process: call it before the window opens, not on every paint.
     */
    public static Mode resolve(Mode mode) {
        if (mode != Mode.SYSTEM) {
            return mode;
        }
        return SystemTheme.prefersDark() ? Mode.DARK : Mode.LIGHT;
    }

    /**
     * Must be called before any Swing component is created. {@link Mode#SYSTEM} is resolved here (see
     * {@link #resolve}); {@link #current()} is then the resolved mode.
     */
    public static void install(Mode requested) {
        Mode mode = resolve(requested);
        if (mode == Mode.DARK_CONTRAST) {
            WinGitDarkContrastLaf.setup();
        } else if (mode == Mode.DARK) {
            FlatDarkLaf.setup();
        } else {
            FlatLightLaf.setup();
        }
        current = mode;
        boolean dark = mode.isDark();
        Color selection = dark ? SELECTION_DARK : SELECTION_LIGHT;
        Color inactive = mode == Mode.DARK_CONTRAST ? SELECTION_INACTIVE_DARK_CONTRAST
                : dark ? SELECTION_INACTIVE_DARK : SELECTION_INACTIVE_LIGHT;
        for (String component : new String[] {"List", "Table", "Tree"}) {
            Color text = UIManager.getColor(component + ".foreground");
            UIManager.put(component + ".selectionBackground", selection);
            UIManager.put(component + ".selectionInactiveBackground", inactive);
            UIManager.put(component + ".selectionForeground", text);
            UIManager.put(component + ".selectionInactiveForeground", text);
        }
    }
}
