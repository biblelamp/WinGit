package cz.wingit.ui.files;

import java.awt.Component;
import java.awt.FontMetrics;
import java.awt.Insets;
import java.io.File;
import java.util.Arrays;
import java.util.function.ToIntFunction;
import java.util.regex.Pattern;
import javax.swing.JTable;
import javax.swing.table.DefaultTableCellRenderer;

/**
 * The Folder column of a file list. A folder too long for the column loses its middle, not its end
 * ({@code zaf-core\…\nsesss2017\pravidla02}): files of the same name usually differ in the last folders.
 * The tooltip shows the whole folder.
 */
public final class FolderCellRenderer extends DefaultTableCellRenderer {

    private static final long serialVersionUID = 1L;
    private static final String ELLIPSIS = "…";

    @Override
    public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                   boolean hasFocus, int row, int column) {
        super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
        String folder = value == null ? "" : value.toString();
        Insets insets = getInsets();
        int width = table.getColumnModel().getColumn(column).getWidth() - insets.left - insets.right;
        FontMetrics metrics = getFontMetrics(getFont());
        String shown = shorten(folder, File.separatorChar, width, metrics::stringWidth);
        setText(shown);
        setToolTipText(metrics.stringWidth(folder) > width ? folder : null);
        return this;
    }

    /**
     * {@code folder} as it fits in {@code width}: whole if it fits; else the first folder, "…" and as many
     * last folders as fit; else "…" and the last folders. When not even the last folder fits, the folder is
     * returned whole and the cell cuts its end as usual.
     */
    static String shorten(String folder, char separator, int width, ToIntFunction<String> textWidth) {
        if (textWidth.applyAsInt(folder) <= width) {
            return folder;
        }
        String[] parts = folder.split(Pattern.quote(String.valueOf(separator)), -1);
        if (parts.length < 2) {
            return folder;
        }
        String sep = String.valueOf(separator);
        for (int keep = parts.length - 2; keep >= 1; keep--) {
            String candidate = parts[0] + sep + ELLIPSIS + sep + tail(parts, keep, sep);
            if (textWidth.applyAsInt(candidate) <= width) {
                return candidate;
            }
        }
        for (int keep = parts.length - 1; keep >= 1; keep--) {
            String candidate = ELLIPSIS + sep + tail(parts, keep, sep);
            if (textWidth.applyAsInt(candidate) <= width) {
                return candidate;
            }
        }
        return folder;
    }

    private static String tail(String[] parts, int count, String sep) {
        return String.join(sep, Arrays.asList(parts).subList(parts.length - count, parts.length));
    }
}
