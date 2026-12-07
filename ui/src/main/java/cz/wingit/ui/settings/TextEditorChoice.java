package cz.wingit.ui.settings;

import java.awt.BorderLayout;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Optional;

import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JTextField;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;

import cz.wingit.ui.Messages;
import cz.wingit.ui.common.SystemShell;

/**
 * Where text files open: WinGit's own editor, or another program chosen by its path (with a Browse button).
 * Another program must exist and, on Windows, be an {@code .exe}: a {@code .cmd} would read the file name
 * as commands.
 */
final class TextEditorChoice {

    private final JRadioButton builtIn = new JRadioButton(Messages.get("settings.textEditor.builtIn"));
    private final JRadioButton other = new JRadioButton(Messages.get("settings.textEditor.program"));
    private final JTextField field = new JTextField(26);
    private final JButton browse = new JButton(Messages.get("settings.textEditor.browse"));
    private final JPanel programRow = new JPanel(new BorderLayout(6, 0));
    private final JLabel problem = new JLabel(" ");
    private final Runnable onStateChange;

    /** @param onStateChange runs when {@link #acceptable()} may have changed */
    TextEditorChoice(Optional<Path> saved, Runnable onStateChange) {
        this.onStateChange = onStateChange;
        ButtonGroup group = new ButtonGroup();
        group.add(builtIn);
        group.add(other);
        (saved.isPresent() ? other : builtIn).setSelected(true);
        field.setText(saved.map(Path::toString).orElse(""));
        field.setCaretPosition(0);
        problem.putClientProperty("html.disable", Boolean.TRUE);
        problem.setForeground(UIManager.getColor("Component.error.focusedBorderColor"));
        programRow.setOpaque(false);
        programRow.add(field, BorderLayout.CENTER);
        programRow.add(browse, BorderLayout.EAST);

        builtIn.addActionListener(e -> update());
        other.addActionListener(e -> {
            update();
            field.requestFocusInWindow();
        });
        browse.addActionListener(e -> browse());
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                update();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                update();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                update();
            }
        });
        update();
    }

    /** The chosen program; empty for WinGit's own editor. */
    Optional<Path> selection() {
        return other.isSelected() ? typed() : Optional.empty();
    }

    /** Whether the choice can be saved: the own editor, or a program that can open the files. */
    boolean acceptable() {
        return problemKey() == null;
    }

    /** Why the chosen program cannot be used (a message key); null if it can. */
    private String problemKey() {
        if (!other.isSelected()) {
            return null;
        }
        Optional<Path> program = typed();
        if (program.isEmpty()) {
            return "settings.textEditor.missing";
        }
        if (!Files.exists(program.get())) {
            return "settings.textEditor.notFound";
        }
        if (SystemShell.isWindows() && !SystemShell.isExe(program.get())) {
            return "settings.textEditor.notExe";
        }
        return null;
    }

    private Optional<Path> typed() {
        String text = field.getText().strip();
        if (text.length() > 1 && text.startsWith("\"") && text.endsWith("\"")) {
            text = text.substring(1, text.length() - 1).strip(); // pasted with "Copy as path"
        }
        if (text.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Path.of(text));
        } catch (InvalidPathException e) {
            return Optional.of(Path.of("?")); // reported as not found
        }
    }

    private void update() {
        boolean chosen = other.isSelected();
        field.setEnabled(chosen);
        browse.setEnabled(chosen);
        String key = problemKey();
        problem.setText(key == null ? " " : Messages.get(key));
        onStateChange.run();
    }

    private void browse() {
        Path start = typed().map(Path::getParent).filter(Files::isDirectory).orElseGet(TextEditorChoice::programs);
        JFileChooser chooser = new JFileChooser(start.toFile());
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        chooser.setDialogTitle(Messages.get("settings.textEditor.browse.title"));
        if (SystemShell.isWindows()) {
            chooser.setFileFilter(new FileNameExtensionFilter(Messages.get("settings.gitExe.filter"), "exe"));
        }
        typed().map(Path::toFile).filter(File::isFile).ifPresent(chooser::setSelectedFile);
        if (chooser.showOpenDialog(field) == JFileChooser.APPROVE_OPTION && chooser.getSelectedFile() != null) {
            field.setText(chooser.getSelectedFile().toPath().toString());
            field.setCaretPosition(0);
        }
    }

    /** Where programs are installed (Program Files on Windows), else the home folder. */
    private static Path programs() {
        String programFiles = System.getenv("ProgramFiles");
        if (programFiles != null && Files.isDirectory(Path.of(programFiles))) {
            return Path.of(programFiles);
        }
        return Path.of(System.getProperty("user.home"));
    }

    JRadioButton builtInButton() {
        return builtIn;
    }

    JRadioButton otherButton() {
        return other;
    }

    JPanel programRow() {
        return programRow;
    }

    JTextField field() {
        return field;
    }

    JLabel problemLabel() {
        return problem;
    }
}
