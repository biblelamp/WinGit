package cz.wingit.ui.history;

import java.awt.Component;

import javax.swing.JTable;

import com.formdev.flatlaf.util.UIScale;

/** Author cell of the History table: the picture or the initials of the author (if chosen), and the name. */
final class AuthorRenderer extends CommitTextRenderer {

    private static final long serialVersionUID = 1L;

    private final CommitTableModel model;
    private final transient AuthorPictures pictures;
    private final transient AuthorIcon icon;

    AuthorRenderer(CommitTableModel model, AuthorPictures pictures) {
        super(model);
        this.model = model;
        this.pictures = pictures;
        this.icon = new AuthorIcon(pictures);
        setIconTextGap(UIScale.scale(6));
    }

    @Override
    public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                   boolean hasFocus, int row, int column) {
        super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
        if (pictures.display() == AuthorDisplay.NAME_ONLY) {
            setIcon(null);
            return this;
        }
        int size = Math.min(UIScale.scale(18), table.getRowHeight(row) - UIScale.scale(4));
        icon.set(model.getCommit(table.convertRowIndexToModel(row)), table.getFont(), size);
        setIcon(icon);
        return this;
    }
}
