package cz.wingit.ui.commit;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.nio.file.Path;
import java.util.Optional;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import cz.wingit.core.GitIdentity;
import cz.wingit.core.GitService;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.DialogHeader;
import cz.wingit.ui.common.Dialogs;
import cz.wingit.ui.common.OffEdt;

/**
 * Asks for the Git user (name and e-mail) before the first commit when it is not set, so the commit does not
 * fail with Git's own error. What is entered is saved globally by the caller.
 */
public final class GitUserDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    private final DialogHeader header = new DialogHeader(Messages.get("gitUser.header"),
            Messages.get("gitUser.description"));
    private final JTextField nameField = new JTextField(28);
    private final JTextField emailField = new JTextField(28);
    private final JButton saveButton = new JButton(Messages.get("gitUser.save"));
    private transient GitIdentity result;

    /** @param current what is set so far (one of the values may be there already) */
    GitUserDialog(Window owner, GitIdentity current) {
        super(owner, Messages.get("gitUser.title"), ModalityType.APPLICATION_MODAL);
        nameField.setText(current.name());
        emailField.setText(current.email());

        JPanel root = new JPanel(new BorderLayout());
        root.add(header, BorderLayout.NORTH);
        root.add(createForm(), BorderLayout.CENTER);
        root.add(createButtons(), BorderLayout.SOUTH);
        setContentPane(root);

        DocumentListener validate = new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                validateFields();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                validateFields();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                validateFields();
            }
        };
        nameField.getDocument().addDocumentListener(validate);
        emailField.getDocument().addDocumentListener(validate);
        validateFields();

        saveButton.addActionListener(e -> accept());
        getRootPane().setDefaultButton(saveButton);
        getRootPane().registerKeyboardAction(e -> dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
        SwingUtilities.invokeLater(() -> (nameField.getText().isBlank() ? nameField : emailField)
                .requestFocusInWindow());
    }

    /** Shows the dialog; returns what was entered, empty if cancelled. */
    static Optional<GitIdentity> show(Component parent, GitIdentity current) {
        Window owner = parent instanceof Window ? (Window) parent : SwingUtilities.getWindowAncestor(parent);
        GitUserDialog dialog = new GitUserDialog(owner, current);
        dialog.setVisible(true);
        return Optional.ofNullable(dialog.result);
    }

    /**
     * Git refused to make a commit (e.g. of a merge or pull) because the Git user is not set: asks for it and
     * saves it globally. Call on the EDT.
     *
     * @return {@code true} if it was saved, so the operation can be repeated
     */
    public static boolean askAndSave(Component parent, GitService git, Path repo) {
        GitIdentity current;
        try {
            current = OffEdt.call("wingit-git-user", () -> git.repositoryIdentity(repo).identity());
        } catch (RuntimeException e) {
            current = GitIdentity.NONE;
        }
        Optional<GitIdentity> entered = show(parent, current != null ? current : GitIdentity.NONE);
        if (entered.isEmpty()) {
            return false;
        }
        try {
            OffEdt.call("wingit-git-user", () -> {
                git.setGlobalIdentity(entered.get().name(), entered.get().email());
                return null;
            });
            return true;
        } catch (RuntimeException e) {
            Dialogs.showError(parent, Messages.get("gitUser.saveError.title"), e);
            return false;
        }
    }

    /** Why the values cannot be used, {@code null} if they can. */
    static String problem(String name, String email) {
        if (name.isBlank() || email.isBlank()) {
            return Messages.get("gitUser.description");
        }
        if ((name + email).matches(".*[<>].*")) {
            return Messages.get("gitUser.invalid");
        }
        return null;
    }

    private void validateFields() {
        String problem = problem(nameField.getText(), emailField.getText());
        saveButton.setEnabled(problem == null);
        if (problem == null || problem.equals(Messages.get("gitUser.description"))) {
            header.showDescription();
        } else {
            header.showError(problem);
        }
    }

    private JPanel createForm() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(12, 12, 0, 12));
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.WEST;
        addRow(form, c, 0, "settings.git.name", nameField);
        addRow(form, c, 1, "settings.git.email", emailField);
        int row = 2;
        for (String key : new String[] {"gitUser.note.global", "gitUser.note.public"}) {
            JLabel note = new JLabel(Messages.get(key));
            note.setForeground(UIManager.getColor("Label.disabledForeground"));
            c.gridx = 0;
            c.gridy = row++;
            c.gridwidth = 2;
            c.fill = GridBagConstraints.NONE;
            c.weightx = 0;
            c.insets = new Insets(row == 3 ? 10 : 4, 0, 0, 0);
            form.add(note, c);
        }
        return form;
    }

    private static void addRow(JPanel form, GridBagConstraints c, int row, String labelKey, JTextField field) {
        JLabel label = new JLabel(Messages.get(labelKey));
        label.setLabelFor(field);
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
        JButton cancel = new JButton(Messages.get("gitUser.cancel"));
        cancel.addActionListener(e -> dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        buttons.add(saveButton);
        buttons.add(cancel);
        return buttons;
    }

    private void accept() {
        if (problem(nameField.getText(), emailField.getText()) != null) {
            return;
        }
        result = new GitIdentity(nameField.getText().strip(), emailField.getText().strip());
        dispose();
    }

    // For tests.
    JTextField nameField() {
        return nameField;
    }

    JTextField emailField() {
        return emailField;
    }

    JButton saveButton() {
        return saveButton;
    }

    GitIdentity result() {
        return result;
    }
}
