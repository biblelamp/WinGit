package cz.wingit.ui.settings;

import java.awt.Component;
import java.awt.Insets;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JRadioButton;

import cz.wingit.ui.Language;
import cz.wingit.ui.Messages;
import cz.wingit.ui.Theme;
import cz.wingit.ui.history.AuthorDisplay;

/**
 * Settings page "Appearance": language and theme, both applied after a restart, and the circles of commit
 * authors in the history (applied at once).
 */
final class AppearancePage implements SettingsPage {

    private final JComboBox<Language> languageBox = new JComboBox<>(Language.values());
    /** One radio button per theme, in the order of {@link Theme.Mode}. */
    private final Map<Theme.Mode, JRadioButton> themeButtons = new EnumMap<>(Theme.Mode.class);
    private final JLabel restartHint = new JLabel(Messages.get("settings.restart"));
    private final JCheckBox initialsBox = new JCheckBox(Messages.get("settings.authors.initials"));
    private final JCheckBox picturesBox = new JCheckBox(Messages.get("settings.authors.pictures"));
    private final SettingsForm form = new SettingsForm();

    AppearancePage(Preferences preferences) {
        Appearance saved = preferences.appearance();
        languageBox.setSelectedItem(saved.language());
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
        themeButtons.get(saved.theme()).setSelected(true);

        initialsBox.setSelected(preferences.authorDisplay() != AuthorDisplay.NAME_ONLY);
        picturesBox.setSelected(preferences.authorDisplay() == AuthorDisplay.PICTURES);
        picturesBox.setEnabled(initialsBox.isSelected());
        initialsBox.addActionListener(e -> {
            picturesBox.setEnabled(initialsBox.isSelected());
            if (!initialsBox.isSelected()) {
                picturesBox.setSelected(false); // pictures are shown only in the circles
            }
        });

        form.section(Messages.get("settings.appearance.header"))
                .row("settings.language", languageBox)
                .row("settings.theme", themeRow())
                .note(restartHint) // always shown: the language and theme need a restart
                .section(Messages.get("settings.authors.header"))
                .wide(initialsBox, new Insets(0, 0, 0, 0))
                .wide(picturesBox, new Insets(4, 0, 0, 0))
                .note("settings.authors.note")
                .end();
    }

    @Override
    public String title() {
        return Messages.get("settings.page.appearance");
    }

    @Override
    public JComponent content() {
        return form;
    }

    @Override
    public Preferences applyTo(Preferences chosen) {
        return chosen.withAppearance(new Appearance((Language) languageBox.getSelectedItem(), themeSelection()))
                .withAuthorDisplay(authorDisplay());
    }

    private AuthorDisplay authorDisplay() {
        if (!initialsBox.isSelected()) {
            return AuthorDisplay.NAME_ONLY;
        }
        return picturesBox.isSelected() ? AuthorDisplay.PICTURES : AuthorDisplay.INITIALS;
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

    // For tests.
    JComboBox<Language> languageBox() {
        return languageBox;
    }

    JCheckBox initialsBox() {
        return initialsBox;
    }

    JCheckBox picturesBox() {
        return picturesBox;
    }

    JRadioButton themeButton(Theme.Mode mode) {
        return themeButtons.get(mode);
    }
}
