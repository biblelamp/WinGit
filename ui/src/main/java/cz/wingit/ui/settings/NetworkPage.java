package cz.wingit.ui.settings;

import java.awt.FlowLayout;
import java.awt.Insets;

import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;

import cz.wingit.ui.Messages;
import cz.wingit.ui.common.SshKeyField;

/** Settings page "Auto fetch & SSH": the automatic fetch and the SSH key, both applied at once. */
final class NetworkPage implements SettingsPage {

    private final JCheckBox fetchBox = new JCheckBox(Messages.get("settings.fetch.enabled"));
    private final JSpinner fetchMinutes = new JSpinner(new SpinnerNumberModel(FetchInterval.DEFAULT.minutes(),
            FetchInterval.MIN_MINUTES, FetchInterval.MAX_MINUTES, 1));
    private final SshKeyField sshKeyField = new SshKeyField(Messages.get("settings.ssh.key.default"));
    private final SettingsForm form = new SettingsForm();

    NetworkPage(Preferences saved) {
        fetchBox.setSelected(saved.fetch().enabled());
        fetchMinutes.setValue(saved.fetch().minutes());
        ((JSpinner.DefaultEditor) fetchMinutes.getEditor()).getTextField().setColumns(4);
        fetchMinutes.setEnabled(fetchBox.isSelected());
        fetchBox.addActionListener(e -> fetchMinutes.setEnabled(fetchBox.isSelected()));
        sshKeyField.setKey(saved.sshKey());

        JPanel fetchRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        fetchRow.add(fetchBox);
        fetchRow.add(fetchMinutes);
        fetchRow.add(new JLabel(Messages.get("settings.fetch.minutes")));
        form.section(Messages.get("settings.fetch.header"))
                .wide(fetchRow, new Insets(0, -6, 0, 0)) // the flow layout's own gap; keeps the check box in line
                .note("settings.fetch.note")
                .section(Messages.get("settings.ssh.header"))
                .row("settings.ssh.key", sshKeyField)
                .note("settings.ssh.note")
                .end();
    }

    @Override
    public String title() {
        return Messages.get("settings.page.network");
    }

    @Override
    public JComponent content() {
        return form;
    }

    @Override
    public void commitEdits() {
        try {
            fetchMinutes.commitEdit(); // a number typed without pressing Enter counts too
        } catch (java.text.ParseException e) {
            // not a number: the last valid value stays
        }
    }

    @Override
    public Preferences applyTo(Preferences chosen) {
        return chosen.withFetch(new FetchInterval(fetchBox.isSelected(),
                        FetchInterval.clamp((Integer) fetchMinutes.getValue())))
                .withSshKey(sshKeyField.key());
    }

    // For tests.
    JCheckBox fetchBox() {
        return fetchBox;
    }

    JSpinner fetchMinutes() {
        return fetchMinutes;
    }

    SshKeyField sshKeyField() {
        return sshKeyField;
    }
}
