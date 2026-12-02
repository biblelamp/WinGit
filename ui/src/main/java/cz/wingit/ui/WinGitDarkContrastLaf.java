package cz.wingit.ui;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;

/**
 * FlatLaf's dark theme with near-black backgrounds and brighter text, for long work in a dark room.
 * The colors are in {@code WinGitDarkContrastLaf.properties} next to this class, which FlatLaf loads on top
 * of {@code FlatDarkLaf.properties}.
 */
public class WinGitDarkContrastLaf extends FlatDarkLaf {

    private static final long serialVersionUID = 1L;

    public static final String NAME = "WinGit Contrast Dark";

    /** Installs this look and feel. */
    public static boolean setup() {
        return FlatLaf.setup(new WinGitDarkContrastLaf());
    }

    @Override
    public String getName() {
        return NAME;
    }
}
