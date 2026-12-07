package cz.wingit.ui.common;

import java.awt.Color;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;

import javax.swing.UIManager;

import org.fife.ui.rsyntaxtextarea.FileTypeUtil;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.fife.ui.rtextarea.Gutter;

import cz.wingit.ui.Theme;

/** What the text areas of code (the diff, the text editor) share: syntax by file name, dark colors. */
public final class CodeAreas {

    private static final String DARK_SCHEME = "/org/fife/ui/rsyntaxtextarea/themes/dark.xml";

    private CodeAreas() {
    }

    /** Syntax highlighting by file name (extension); plain text if unknown. */
    public static String syntaxStyle(String path) {
        String name = path.substring(Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\')) + 1);
        String style = FileTypeUtil.get().guessContentType(new File(name), true);
        return style != null ? style : SyntaxConstants.SYNTAX_STYLE_NONE;
    }

    /**
     * RSyntaxTextArea's own dark scheme (text, syntax colors, gutter) in a dark theme; nothing in a light
     * one. The scroll pane of {@code area} must exist already. Sets the scheme's base font: set the font after.
     */
    public static void applyThemeColors(RSyntaxTextArea area, Gutter gutter) {
        if (!Theme.current().isDark()) {
            return;
        }
        try (InputStream in = RSyntaxTextArea.class.getResourceAsStream(DARK_SCHEME)) {
            if (in != null) {
                org.fife.ui.rsyntaxtextarea.Theme.load(in, area.getFont()).apply(area);
            }
        } catch (IOException e) {
            // keep the default colors; the text stays readable
        }
        if (Theme.current() == Theme.Mode.DARK_CONTRAST) {
            // the scheme's gray-blue background would stand out from the near-black lists around it
            Color background = UIManager.getColor("TextArea.background");
            area.setBackground(background);
            gutter.setBackground(background);
        }
    }
}
