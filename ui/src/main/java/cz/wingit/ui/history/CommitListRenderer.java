package cz.wingit.ui.history;

import java.awt.BorderLayout;
import java.awt.Component;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.ListCellRenderer;
import javax.swing.UIManager;

import cz.wingit.core.log.CommitInfo;

/**
 * One commit per row of a short commit list (in a dialog): the message on the left, author and date
 * greyed on the right.
 */
public final class CommitListRenderer implements ListCellRenderer<CommitInfo> {

    private final CommitDates dates = CommitDates.system();
    private final JPanel panel = new JPanel(new BorderLayout(12, 0));
    private final JLabel message = new JLabel();
    private final JLabel details = new JLabel();

    public CommitListRenderer() {
        panel.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));
        message.putClientProperty("html.disable", Boolean.TRUE);
        details.putClientProperty("html.disable", Boolean.TRUE);
        panel.add(message, BorderLayout.CENTER);
        panel.add(details, BorderLayout.EAST);
    }

    @Override
    public Component getListCellRendererComponent(JList<? extends CommitInfo> list, CommitInfo commit, int index,
                                                  boolean isSelected, boolean cellHasFocus) {
        message.setText(commit.message());
        details.setText(commit.author() + " · " + dates.format(commit.authorTime()));
        panel.setBackground(list.getBackground());
        message.setForeground(list.getForeground());
        details.setForeground(UIManager.getColor("Label.disabledForeground"));
        return panel;
    }
}
