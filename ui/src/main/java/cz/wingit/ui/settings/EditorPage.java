package cz.wingit.ui.settings;

import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.font.FontRenderContext;
import java.util.ArrayList;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingWorker;
import javax.swing.UIManager;

import cz.wingit.ui.EditorFont;
import cz.wingit.ui.Messages;

/**
 * Settings page "Editor": where text files open (WinGit's own editor or another program), and family and
 * size of the font of the diff and of the editor, with a sample in the chosen font. Applied at once. The
 * list offers monospaced fonts (columns of code stay aligned), all on request.
 */
final class EditorPage implements SettingsPage {

    /** The text of the sample, a small change as the diff shows it. */
    private static final String SAMPLE = String.join("\n",
            "12   for (int i = 0; i < items.size(); i++) {",
            "13 -     total += items.get(i);",
            "13 +     total += items.get(i).price();",
            "14   }",
            "     0O 1lI {}[]() => != <= ->");

    /** Family {@code ""}: the default font. */
    private final DefaultComboBoxModel<String> families = new DefaultComboBoxModel<>();
    private final JComboBox<String> familyBox = new JComboBox<>(families);
    private final JCheckBox allFontsBox = new JCheckBox(Messages.get("settings.font.all"));
    private final JSpinner sizeSpinner = new JSpinner(new SpinnerNumberModel(EditorFont.DEFAULT.effectiveSize(),
            EditorFont.MIN_SIZE, EditorFont.MAX_SIZE, 1));
    private final JButton resetButton = new JButton(Messages.get("settings.font.reset"));
    private final JTextArea sample = new JTextArea(SAMPLE);
    private final SettingsForm form = new SettingsForm();
    private final TextEditorChoice textEditor;
    /** Installed families; empty until read in the background. */
    private List<String> allFamilies = List.of();
    private List<String> monospacedFamilies = List.of();

    /** With WinGit's own text editor chosen. */
    EditorPage(EditorFont saved) {
        this(saved, Optional.empty(), () -> { });
    }

    /**
     * @param savedEditor   the chosen text editor program; empty for WinGit's own
     * @param onStateChange runs when {@link #acceptable()} may have changed
     */
    EditorPage(EditorFont saved, Optional<Path> savedEditor, Runnable onStateChange) {
        textEditor = new TextEditorChoice(savedEditor, onStateChange);
        familyBox.setRenderer(new DefaultListCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean isSelected, boolean cellHasFocus) {
                return super.getListCellRendererComponent(list, familyName((String) value), index,
                        isSelected, cellHasFocus);
            }
        });
        families.addElement("");
        if (!saved.family().isEmpty()) {
            families.addElement(saved.family());
        }
        familyBox.setSelectedItem(saved.family());
        allFontsBox.setEnabled(false); // until the fonts are listed
        sizeSpinner.setValue(saved.effectiveSize());
        ((JSpinner.DefaultEditor) sizeSpinner.getEditor()).getTextField().setColumns(3);
        sample.setEditable(false);
        sample.setFocusable(false);
        sample.setRows(5);
        sample.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));

        familyBox.addActionListener(e -> updateSample());
        sizeSpinner.addChangeListener(e -> updateSample());
        allFontsBox.addActionListener(e -> fillFamilies());
        resetButton.addActionListener(e -> {
            familyBox.setSelectedItem("");
            sizeSpinner.setValue(EditorFont.DEFAULT.effectiveSize());
        });
        listFamilies();
        updateSample();

        JPanel sizeRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        sizeRow.add(sizeSpinner);
        sizeRow.add(Box.createHorizontalStrut(6));
        sizeRow.add(new JLabel(Messages.get("settings.font.points")));
        sizeRow.add(Box.createHorizontalStrut(16));
        sizeRow.add(resetButton);
        JScrollPane sampleScroll = new JScrollPane(sample);
        java.awt.Color border = UIManager.getColor("Component.borderColor");
        if (border != null) {
            sampleScroll.setBorder(BorderFactory.createLineBorder(border));
        }
        form.section(Messages.get("settings.textEditor.header"))
                .wide(textEditor.builtInButton(), new Insets(0, 0, 0, 0))
                .row(textEditor.otherButton(), textEditor.programRow())
                .underField(textEditor.problemLabel())
                .note("settings.textEditor.note")
                .note("settings.textEditor.note2");
        form.section(Messages.get("settings.font.header"))
                .row("settings.font.family", familyBox)
                .underField(allFontsBox)
                .row("settings.font.size", sizeRow)
                .full(new JLabel(Messages.get("settings.font.sample")), 12)
                .full(sampleScroll, 4)
                .note("settings.font.note")
                .end();
    }

    @Override
    public String title() {
        return Messages.get("settings.page.editor");
    }

    @Override
    public JComponent content() {
        return form;
    }

    @Override
    public void commitEdits() {
        try {
            sizeSpinner.commitEdit();
        } catch (java.text.ParseException e) {
            // not a number: the last valid value stays
        }
    }

    @Override
    public boolean acceptable() {
        return textEditor.acceptable();
    }

    @Override
    public Preferences applyTo(Preferences chosen) {
        return chosen.withEditorFont(selection()).withTextEditor(textEditor.selection());
    }

    /** The chosen font; the default size is stored as "default", so it follows the default font. */
    EditorFont selection() {
        String family = (String) familyBox.getSelectedItem();
        int size = (Integer) sizeSpinner.getValue();
        return new EditorFont(family == null ? "" : family,
                size == EditorFont.DEFAULT.effectiveSize() ? 0 : EditorFont.clamp(size));
    }

    /** "Default (Consolas)", the family itself, or "Name (not installed)". */
    private static String familyName(String family) {
        if (family == null) {
            return "";
        }
        if (family.isEmpty()) {
            return Messages.format("settings.font.default", EditorFont.defaultFont().getFamily());
        }
        return EditorFont.installed(family) ? family : Messages.format("settings.font.missing", family);
    }

    private void updateSample() {
        sample.setFont(selection().toFont());
    }

    /** Lists the installed families off the EDT: telling the monospaced ones measures each font. */
    private void listFamilies() {
        new SwingWorker<List<List<String>>, Void>() {
            @Override
            protected List<List<String>> doInBackground() {
                List<String> all = List.of(GraphicsEnvironment.getLocalGraphicsEnvironment()
                        .getAvailableFontFamilyNames());
                List<String> monospaced = new ArrayList<>();
                for (String family : all) {
                    if (monospaced(family)) {
                        monospaced.add(family);
                    }
                }
                return List.of(all, monospaced);
            }

            @Override
            protected void done() {
                try {
                    allFamilies = get().get(0);
                    monospacedFamilies = get().get(1);
                    allFontsBox.setEnabled(true);
                    fillFamilies();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    // only the default and the saved font stay offered
                }
            }
        }.execute();
    }

    /** The default, the selected family (even if not in the list), then the listed families. */
    private void fillFamilies() {
        String selected = (String) familyBox.getSelectedItem();
        List<String> listed = allFontsBox.isSelected() ? allFamilies : monospacedFamilies;
        families.removeAllElements();
        families.addElement("");
        if (selected != null && !selected.isEmpty() && !listed.contains(selected)) {
            families.addElement(selected);
        }
        listed.forEach(families::addElement);
        familyBox.setSelectedItem(selected == null ? "" : selected);
    }

    /** Whether narrow and wide letters of {@code family} are equally wide. */
    static boolean monospaced(String family) {
        Font font = new Font(family, Font.PLAIN, 12);
        if (!font.canDisplay('W')) {
            return false; // symbol fonts
        }
        FontRenderContext context = new FontRenderContext(null, true, true);
        double width = font.getStringBounds("W", context).getWidth();
        for (String letter : new String[] {"i", "l", "m", ".", "0"}) {
            if (Math.abs(font.getStringBounds(letter, context).getWidth() - width) > 0.01) {
                return false;
            }
        }
        return width > 0;
    }

    // For tests.
    TextEditorChoice textEditor() {
        return textEditor;
    }

    JComboBox<String> familyBox() {
        return familyBox;
    }

    JSpinner sizeSpinner() {
        return sizeSpinner;
    }

    JButton resetButton() {
        return resetButton;
    }
}
