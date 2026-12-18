package cz.wingit.ui.settings;

import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

import javax.swing.Box;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.UIManager;

import cz.wingit.ui.Messages;
import cz.wingit.ui.common.SshKeyField;

/**
 * The form of one page of the Settings dialog: titled sections of label–field rows with grey notes,
 * laid out top-down; extra height stays empty below the last row.
 */
final class SettingsForm extends JPanel {

    private static final long serialVersionUID = 1L;

    private final GridBagConstraints c = new GridBagConstraints();
    private int row;

    SettingsForm() {
        super(new GridBagLayout());
        c.anchor = GridBagConstraints.WEST;
    }

    /**
     * A bold title with a line to its right that separates it from the section above; the first section of
     * the page has neither the line nor space above.
     */
    SettingsForm section(String title) {
        boolean first = row == 0;
        JLabel section = new JLabel(title);
        section.setFont(section.getFont().deriveFont(Font.BOLD));
        JPanel heading = new JPanel(new GridBagLayout());
        GridBagConstraints h = new GridBagConstraints();
        h.anchor = GridBagConstraints.WEST;
        h.weightx = first ? 1 : 0; // alone (no line), the title would be centered
        heading.add(section, h);
        if (!first) {
            h.gridx = 1;
            h.weightx = 1;
            h.fill = GridBagConstraints.HORIZONTAL;
            h.insets = new Insets(0, 8, 0, 0);
            heading.add(new JSeparator(), h);
        }
        place(0, 2, GridBagConstraints.HORIZONTAL, 1, new Insets(first ? 0 : 16, 0, 6, 0), heading);
        return this;
    }

    /** A label and its field. */
    SettingsForm row(String labelKey, JComponent field) {
        JLabel label = new JLabel(Messages.get(labelKey));
        label.setLabelFor(field instanceof SshKeyField key ? key.textField()
                : field instanceof GitExecutableField gitField ? gitField.textField() : field);
        return row(label, field);
    }

    /** Any component in place of the label (e.g. a radio button), and the field. */
    SettingsForm row(JComponent label, JComponent field) {
        int top = row == 0 ? 0 : 6;
        c.gridy = row;
        c.gridx = 0;
        c.gridwidth = 1;
        c.fill = GridBagConstraints.NONE;
        c.weightx = 0;
        c.insets = new Insets(top, 0, 0, 8);
        add(label, c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new Insets(top, 0, 0, 0);
        add(field, c);
        row++;
        return this;
    }

    /** A component across both columns, at its preferred width (e.g. a check box with a spinner). */
    SettingsForm wide(JComponent component, Insets insets) {
        place(0, 2, GridBagConstraints.NONE, 0, insets, component);
        return this;
    }

    /** A component across both columns, as wide as the form. */
    SettingsForm full(JComponent component, int top) {
        place(0, 2, GridBagConstraints.HORIZONTAL, 1, new Insets(top, 0, 0, 0), component);
        return this;
    }

    /** A grey explanation across both columns. */
    SettingsForm note(JLabel note) {
        note.setForeground(UIManager.getColor("Label.disabledForeground"));
        place(0, 2, GridBagConstraints.NONE, 0, new Insets(6, 0, 0, 0), note);
        return this;
    }

    /** As {@link #note(JLabel)}; a label does not wrap, so a long text has its line breaks in the resources. */
    SettingsForm note(String key) {
        return note(new JLabel(lines(Messages.get(key))));
    }

    private static String lines(String text) {
        if (!text.contains("\n")) {
            return text;
        }
        return "<html>" + text.replace("&", "&amp;").replace("<", "&lt;").replace("\n", "<br>") + "</html>";
    }

    /** A line under the field of the row above (not under its label), e.g. a check result. */
    SettingsForm underField(JComponent component) {
        place(1, 1, GridBagConstraints.NONE, 0, new Insets(2, 0, 0, 0), component);
        return this;
    }

    /** Ends the form: the space left below goes to an empty filler, so the rows stay at the top. */
    SettingsForm end() {
        c.gridy = row++;
        c.gridx = 0;
        c.gridwidth = 2;
        c.weighty = 1;
        c.fill = GridBagConstraints.VERTICAL;
        c.insets = new Insets(0, 0, 0, 0);
        add(Box.createVerticalGlue(), c);
        c.weighty = 0;
        return this;
    }

    private void place(int x, int width, int fill, double weightx, Insets insets, JComponent component) {
        c.gridy = row++;
        c.gridx = x;
        c.gridwidth = width;
        c.fill = fill;
        c.weightx = weightx;
        c.insets = insets;
        add(component, c);
    }
}
