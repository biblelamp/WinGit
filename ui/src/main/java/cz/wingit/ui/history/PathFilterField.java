package cz.wingit.ui.history;

import java.awt.BorderLayout;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.io.File;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;

import cz.wingit.core.log.PathHistory;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Dialogs;

/**
 * "Path" filter of the history window: a file or folder of the repository, typed or chosen with "…". The
 * path is passed on (normalized, empty for none) after a short pause in typing, at once on Enter or a choice;
 * a path that leaves the repository gets a red outline and filters nothing. Esc clears it. EDT only.
 */
final class PathFilterField extends JPanel {

    private static final long serialVersionUID = 1L;
    /** Pause in typing before the history is searched. */
    private static final int DELAY_MS = 500;

    private final JTextField field = new JTextField(14);
    private final JButton choose = new JButton("…");
    private final transient Consumer<Optional<String>> onChange;
    private final Timer delay;
    /** The path passed on last; {@code null} before the first. */
    private transient Optional<String> applied;
    private transient Path repository;

    PathFilterField(Consumer<Optional<String>> onChange) {
        super(new BorderLayout(UIScale.scale(2), 0));
        this.onChange = onChange;
        setOpaque(false);
        field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, Messages.get("history.path.placeholder"));
        field.putClientProperty(FlatClientProperties.TEXT_FIELD_SHOW_CLEAR_BUTTON, true);
        field.setToolTipText(Messages.get("history.path.tooltip"));
        choose.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
        choose.setToolTipText(Messages.get("history.path.choose.tooltip"));
        choose.addActionListener(e -> chooseFromDisk());
        delay = new Timer(DELAY_MS, e -> apply());
        delay.setRepeats(false);
        field.addActionListener(e -> apply());
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                typed();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                typed();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                typed();
            }
        });
        field.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "clearPath");
        field.getActionMap().put("clearPath", new AbstractAction() {
            private static final long serialVersionUID = 1L;

            /** Disabled when empty: Esc then goes on to the window (it closes). */
            @Override
            public boolean isEnabled() {
                return !field.getText().isEmpty();
            }

            @Override
            public void actionPerformed(ActionEvent e) {
                field.setText("");
                apply();
            }
        });
        add(field, BorderLayout.CENTER);
        add(choose, BorderLayout.EAST);
    }

    /** The repository whose files "…" offers; {@code null}: none open. */
    void setRepository(Path repository) {
        this.repository = repository;
        choose.setEnabled(repository != null);
    }

    JTextField field() {
        return field;
    }

    /** Puts {@code path} into the field and passes it on at once (e.g. "File History" of a file). */
    void setPath(String path) {
        field.setText(path);
        apply();
    }

    /** For tests: passes the typed path on without waiting. */
    void applyNow() {
        apply();
    }

    private void typed() {
        String text = field.getText();
        boolean invalid = !text.isBlank() && PathHistory.normalize(text).isEmpty();
        field.putClientProperty(FlatClientProperties.OUTLINE, invalid ? FlatClientProperties.OUTLINE_ERROR : null);
        if (text.isEmpty()) {
            apply(); // cleared (also with the clear button): show all at once
        } else {
            delay.restart();
        }
    }

    private void apply() {
        delay.stop();
        Optional<String> path = PathHistory.normalize(field.getText());
        if (Objects.equals(path, applied)) {
            return;
        }
        applied = path;
        onChange.accept(path);
    }

    /** "…": a file or folder of the repository, put into the field as a path relative to it. */
    private void chooseFromDisk() {
        if (repository == null) {
            return;
        }
        JFileChooser chooser = new JFileChooser(repository.toFile());
        chooser.setDialogTitle(Messages.get("history.path.choose.title"));
        chooser.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
        chooser.setAcceptAllFileFilterUsed(true);
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION || chooser.getSelectedFile() == null) {
            return;
        }
        Optional<String> relative = relative(repository, chooser.getSelectedFile());
        if (relative.isEmpty()) {
            Dialogs.showError(this, Messages.get("history.path.choose.title"),
                    Messages.format("history.path.outside", chooser.getSelectedFile().toString(),
                            repository.toString()));
            return;
        }
        field.setText(relative.get());
        apply();
    }

    /** {@code file} as a path of {@code repository} ({@code /} separated); empty if outside or the root. */
    static Optional<String> relative(Path repository, File file) {
        Path root = repository.toAbsolutePath().normalize();
        Path chosen = file.toPath().toAbsolutePath().normalize();
        if (!chosen.startsWith(root) || chosen.equals(root)) {
            return Optional.empty();
        }
        return PathHistory.normalize(root.relativize(chosen).toString());
    }
}
