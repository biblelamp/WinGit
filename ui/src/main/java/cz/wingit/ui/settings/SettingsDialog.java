package cz.wingit.ui.settings;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.Font;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JSeparator;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingWorker;
import javax.swing.UIManager;

import com.formdev.flatlaf.FlatClientProperties;

import cz.wingit.core.GitIdentity;
import cz.wingit.core.GitService;
import cz.wingit.ui.Language;
import cz.wingit.ui.Messages;
import cz.wingit.ui.Theme;
import cz.wingit.ui.common.DialogHeader;
import cz.wingit.ui.common.Dialogs;
import cz.wingit.ui.common.SshKeyField;

/**
 * Modal Settings dialog: language and theme, the automatic fetch interval, and the Git user of the global Git
 * configuration. Language and theme take effect after a restart (a hint says so whenever the selection
 * differs from what the running application uses); the fetch interval and the Git user at once.
 */
final class SettingsDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    private final JComboBox<Language> languageBox = new JComboBox<>(Language.values());
    /** One radio button per theme, in the order of {@link Theme.Mode}. */
    private final Map<Theme.Mode, JRadioButton> themeButtons = new EnumMap<>(Theme.Mode.class);
    private final JLabel restartHint = new JLabel(Messages.get("settings.restart"));
    private final JCheckBox fetchBox = new JCheckBox(Messages.get("settings.fetch.enabled"));
    private final JSpinner fetchMinutes = new JSpinner(new SpinnerNumberModel(FetchInterval.DEFAULT.minutes(),
            FetchInterval.MIN_MINUTES, FetchInterval.MAX_MINUTES, 1));
    private final JButton okButton = new JButton(Messages.get("settings.ok"));
    private final JTextField nameField = new JTextField();
    private final JTextField emailField = new JTextField();
    private final SshKeyField sshKeyField = new SshKeyField(Messages.get("settings.ssh.key.default"));
    private final GitExecutableField gitExecutableField;
    private final DialogHeader header = new DialogHeader(Messages.get("settings.header"),
            Messages.get("settings.description"));
    private final transient GitService git;
    /** The global Git user as read; {@code null} until read or if it could not be read (then not editable). */
    private transient GitIdentity readIdentity;
    /** How pulls join the commits: 0 merge, 1 rebase ({@code pull.rebase} of the global configuration). */
    private final JComboBox<String> pullBox = new JComboBox<>(new String[] {
        Messages.get("settings.pull.merge"), Messages.get("settings.pull.rebase")});
    /** {@code pull.rebase} as read ({@code false} if not set); {@code null} until read or if it cannot be read. */
    private transient Boolean readPullRebase;
    private transient Preferences result;

    /**
     * @param saved  what is stored in the settings (preselected)
     * @param git    reads the global Git user (off the EDT)
     */
    SettingsDialog(Window owner, Preferences saved, GitService git) {
        super(owner, Messages.get("settings.title"), ModalityType.APPLICATION_MODAL);
        this.git = git;
        this.gitExecutableField = new GitExecutableField(git, this::updateOkButton);
        readIdentity(git);
        readPullMode(git);
        languageBox.setSelectedItem(saved.appearance().language());
        languageBox.setRenderer(new DefaultListCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean isSelected, boolean cellHasFocus) {
                return super.getListCellRendererComponent(list, languageName((Language) value), index,
                        isSelected, cellHasFocus);
            }
        });
        ButtonGroup themes = new ButtonGroup();
        for (Theme.Mode mode : Theme.Mode.values()) {
            JRadioButton button = new JRadioButton(themeName(mode));
            themes.add(button);
            themeButtons.put(mode, button);
        }
        themeButtons.get(saved.appearance().theme()).setSelected(true);
        fetchBox.setSelected(saved.fetch().enabled());
        fetchMinutes.setValue(saved.fetch().minutes());
        ((JSpinner.DefaultEditor) fetchMinutes.getEditor()).getTextField().setColumns(4);
        fetchMinutes.setEnabled(fetchBox.isSelected());
        fetchBox.addActionListener(e -> fetchMinutes.setEnabled(fetchBox.isSelected()));
        sshKeyField.setKey(saved.sshKey());
        gitExecutableField.setExecutable(saved.gitExecutable());

        JPanel root = new JPanel(new BorderLayout());
        root.add(header, BorderLayout.NORTH);
        root.add(createForm(), BorderLayout.CENTER);
        root.add(createButtons(), BorderLayout.SOUTH);
        setContentPane(root);

        okButton.addActionListener(e -> accept());
        getRootPane().setDefaultButton(okButton);
        getRootPane().registerKeyboardAction(e -> dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    /** Shows the dialog; returns the chosen settings unless cancelled. */
    static Optional<Preferences> show(Component parent, Preferences saved, GitService git) {
        // The action passes the main window itself, and getWindowAncestor() of a window is null: without an
        // owner the dialog would get no icon and open in the middle of the screen.
        Window owner = parent instanceof Window ? (Window) parent : SwingUtilities.getWindowAncestor(parent);
        SettingsDialog dialog = new SettingsDialog(owner, saved, git);
        dialog.setVisible(true);
        return Optional.ofNullable(dialog.result);
    }

    /** "System (Čeština)" for {@link Language#SYSTEM}, otherwise the language's own name. */
    static String languageName(Language language) {
        if (language == null) {
            return "";
        }
        if (language == Language.SYSTEM) {
            Language system = Language.SYSTEM.resolve(Locale.getDefault());
            return Messages.format("settings.language.system", system.nativeName());
        }
        return language.nativeName();
    }

    static String themeName(Theme.Mode mode) {
        return mode == null ? "" : Messages.get("settings.theme." + mode.code());
    }

    private JPanel createForm() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(12, 12, 0, 12));
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.WEST;
        addSection(form, c, 0, Messages.get("settings.appearance.header"), true);
        addRow(form, c, 1, "settings.language", languageBox);
        addRow(form, c, 2, "settings.theme", themeRow());
        addNote(form, c, 3, restartHint); // always shown: the language and theme need a restart

        addSection(form, c, 5, Messages.get("settings.fetch.header"), false);
        JPanel fetchRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        fetchRow.add(fetchBox);
        fetchRow.add(fetchMinutes);
        fetchRow.add(new JLabel(Messages.get("settings.fetch.minutes")));
        c.gridx = 0;
        c.gridy = 6;
        c.gridwidth = 2;
        c.fill = GridBagConstraints.NONE;
        c.insets = new Insets(0, -6, 0, 0); // the flow layout's own gap; keeps the check box in line
        form.add(fetchRow, c);
        addNote(form, c, 7, new JLabel(Messages.get("settings.fetch.note")));

        addSection(form, c, 9, Messages.get("settings.pull.header"), false);
        addRow(form, c, 10, "settings.pull.mode", pullBox);
        addNote(form, c, 11, new JLabel(Messages.get("settings.pull.note")));
        addNote(form, c, 12, new JLabel(Messages.get("settings.pull.autostash")));

        addSection(form, c, 13, Messages.get("settings.gitExe.header"), false);
        addRow(form, c, 14, "settings.gitExe.path", gitExecutableField);
        addFieldStatus(form, c, 15, gitExecutableField.statusLabel());
        addNote(form, c, 16, new JLabel(Messages.get("settings.gitExe.note")));

        addSection(form, c, 18, Messages.get("settings.git.header"), false);
        addRow(form, c, 19, "settings.git.name", nameField);
        addRow(form, c, 20, "settings.git.email", emailField);
        addNote(form, c, 21, new JLabel(Messages.get("settings.git.note")));

        addSection(form, c, 23, Messages.get("settings.ssh.header"), false);
        addRow(form, c, 24, "settings.ssh.key", sshKeyField);
        addNote(form, c, 25, new JLabel(Messages.get("settings.ssh.note")));
        return form;
    }

    /** The theme radio buttons side by side. */
    private JPanel themeRow() {
        JPanel row = new JPanel();
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        for (JRadioButton button : themeButtons.values()) {
            if (row.getComponentCount() > 0) {
                row.add(Box.createHorizontalStrut(16));
            }
            row.add(button);
        }
        return row;
    }

    private Theme.Mode themeSelection() {
        return themeButtons.entrySet().stream().filter(e -> e.getValue().isSelected()).map(Map.Entry::getKey)
                .findFirst().orElse(Theme.Mode.LIGHT);
    }

    /** A bold title with a line to its right; {@code first}: the top section, without space above. */
    private static void addSection(JPanel form, GridBagConstraints c, int row, String title, boolean first) {
        JLabel section = new JLabel(title);
        section.setFont(section.getFont().deriveFont(Font.BOLD));
        // the title, then a line to the right edge: it separates the sections
        JPanel heading = new JPanel(new GridBagLayout());
        GridBagConstraints h = new GridBagConstraints();
        h.anchor = GridBagConstraints.WEST;
        h.weightx = first ? 1 : 0; // alone (no line), the title would be centered
        heading.add(section, h);
        h.gridx = 1;
        h.weightx = 1;
        h.fill = GridBagConstraints.HORIZONTAL;
        h.insets = new Insets(0, 8, 0, 0);
        if (!first) { // nothing above the top section to separate it from
            heading.add(new JSeparator(), h);
        }
        c.gridx = 0;
        c.gridy = row;
        c.gridwidth = 2;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new Insets(first ? 0 : 16, 0, 6, 0);
        form.add(heading, c);
    }

    /** A line under the field of the row above (not under its label), e.g. a check result. */
    private static void addFieldStatus(JPanel form, GridBagConstraints c, int row, JLabel status) {
        c.gridx = 1;
        c.gridy = row;
        c.gridwidth = 1;
        c.fill = GridBagConstraints.NONE;
        c.weightx = 0;
        c.insets = new Insets(2, 0, 0, 0);
        form.add(status, c);
    }

    private static void addNote(JPanel form, GridBagConstraints c, int row, JLabel note) {
        note.setForeground(UIManager.getColor("Label.disabledForeground"));
        c.gridx = 0;
        c.gridy = row;
        c.gridwidth = 2;
        c.fill = GridBagConstraints.NONE;
        c.weightx = 0;
        c.insets = new Insets(6, 0, 0, 0);
        form.add(note, c);
    }

    /** Git is run in the background; the fields say "reading…" until then. */
    private void readIdentity(GitService git) {
        for (JTextField field : new JTextField[] {nameField, emailField}) {
            field.setEditable(false);
            field.setColumns(26);
            field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, Messages.get("settings.git.loading"));
        }
        new SwingWorker<GitIdentity, Void>() {
            @Override
            protected GitIdentity doInBackground() {
                return git.globalIdentity();
            }

            @Override
            protected void done() {
                try {
                    showIdentity(get(), Messages.get("settings.git.notSet"));
                    readIdentity = get();
                    nameField.setEditable(true);
                    emailField.setEditable(true);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    showIdentity(GitIdentity.NONE, Messages.get("settings.git.error"));
                }
            }
        }.execute();
    }

    /** The choice is disabled until {@code pull.rebase} has been read (and stays so if it cannot be). */
    private void readPullMode(GitService git) {
        pullBox.setEnabled(false);
        new SwingWorker<java.util.Optional<Boolean>, Void>() {
            @Override
            protected java.util.Optional<Boolean> doInBackground() {
                return git.globalPullRebase();
            }

            @Override
            protected void done() {
                try {
                    readPullRebase = get().orElse(false);
                    pullBox.setSelectedIndex(readPullRebase ? 1 : 0);
                    pullBox.setEnabled(true);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    // stays disabled
                }
            }
        }.execute();
    }

    /** {@code true} if the pull mode was read and the user chose the other one. */
    boolean pullModeChanged() {
        return readPullRebase != null && readPullRebase != (pullBox.getSelectedIndex() == 1);
    }

    void showIdentity(GitIdentity global, String placeholder) {
        fill(nameField, global.name(), placeholder);
        fill(emailField, global.email(), placeholder);
    }

    private static void fill(JTextField field, String value, String placeholder) {
        field.setText(value);
        field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, placeholder);
        field.setCaretPosition(0);
    }

    private static void addRow(JPanel form, GridBagConstraints c, int row, String labelKey, JComponent field) {
        JLabel label = new JLabel(Messages.get(labelKey));
        label.setLabelFor(field instanceof SshKeyField key ? key.textField()
                : field instanceof GitExecutableField gitField ? gitField.textField() : field);
        c.gridx = 0;
        c.gridy = row;
        c.gridwidth = 1;
        c.fill = GridBagConstraints.NONE;
        c.weightx = 0;
        c.insets = new Insets(row == 0 ? 0 : 6, 0, 0, 8);
        form.add(label, c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new Insets(row == 0 ? 0 : 6, 0, 0, 0);
        form.add(field, c);
    }

    private JPanel createButtons() {
        JButton cancel = new JButton(Messages.get("settings.cancel"));
        cancel.addActionListener(e -> dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        buttons.add(okButton);
        buttons.add(cancel);
        return buttons;
    }

    private Appearance selection() {
        return new Appearance((Language) languageBox.getSelectedItem(), themeSelection());
    }

    private FetchInterval fetchSelection() {
        return new FetchInterval(fetchBox.isSelected(), FetchInterval.clamp((Integer) fetchMinutes.getValue()));
    }

    /** OK only while the chosen Git executable is usable (or none is chosen). */
    private void updateOkButton() {
        okButton.setEnabled(gitExecutableField.acceptable());
    }

    GitExecutableField gitExecutableField() {
        return gitExecutableField;
    }

    /** {@code true} if the Git user was read and the user changed it in the fields. */
    boolean identityChanged() {
        return readIdentity != null && (!nameField.getText().strip().equals(readIdentity.name())
                || !emailField.getText().strip().equals(readIdentity.email()));
    }

    private void accept() {
        try {
            fetchMinutes.commitEdit(); // a number typed without pressing Enter counts too
        } catch (java.text.ParseException e) {
            // not a number: the last valid value stays
        }
        if (!gitExecutableField.acceptable()) {
            return; // OK is disabled then; Enter in a field still lands here
        }
        Preferences chosen = new Preferences(selection(), fetchSelection(), sshKeyField.key(),
                gitExecutableField.executable());
        boolean writeIdentity = identityChanged();
        boolean writePull = pullModeChanged();
        if (!writeIdentity && !writePull) {
            result = chosen;
            dispose();
            return;
        }
        String name = nameField.getText();
        String email = emailField.getText();
        boolean rebase = pullBox.getSelectedIndex() == 1;
        okButton.setEnabled(false);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                if (writeIdentity) {
                    git.setGlobalIdentity(name, email);
                }
                if (writePull) {
                    git.setGlobalPullRebase(rebase);
                }
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    result = chosen;
                    dispose();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    okButton.setEnabled(true);
                    header.showError(Messages.format("settings.git.saveError", Dialogs.describe(e.getCause())));
                }
            }
        }.execute();
    }

    // For tests.
    JComboBox<Language> languageBox() {
        return languageBox;
    }

    JRadioButton themeButton(Theme.Mode mode) {
        return themeButtons.get(mode);
    }

    JComboBox<String> pullBox() {
        return pullBox;
    }

    JLabel restartHint() {
        return restartHint;
    }

    JButton okButton() {
        return okButton;
    }

    JCheckBox fetchBox() {
        return fetchBox;
    }

    JSpinner fetchMinutes() {
        return fetchMinutes;
    }

    JTextField nameField() {
        return nameField;
    }

    JTextField emailField() {
        return emailField;
    }

    SshKeyField sshKeyField() {
        return sshKeyField;
    }

    Preferences result() {
        return result;
    }
}
