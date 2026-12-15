package cz.wingit.ui.reposettings;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JRadioButton;
import javax.swing.JSeparator;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;

import cz.wingit.core.GitIdentity;
import cz.wingit.core.GitService;
import cz.wingit.core.RepositoryIdentity;
import cz.wingit.core.remote.Credentials;
import cz.wingit.core.remote.RemoteUrls;
import cz.wingit.core.remote.SshCommand;
import cz.wingit.core.text.TextDecoding;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.DialogHeader;
import cz.wingit.ui.common.Dialogs;
import cz.wingit.ui.common.WillRunLine;
import cz.wingit.ui.common.SshKeyField;

/**
 * Settings of one repository: the Git user its commits get, the URL of {@code origin} (with the sign-in
 * saved for it, which can be shown, copied or forgotten) and the SSH key used for its remotes
 * ({@code core.sshCommand}). The current values are read and the new ones written
 * off the EDT; only what the user changed is written.
 */
final class RepositorySettingsDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    static final String REMOTE = "origin";

    private final transient GitService git;
    private final transient Path repository;
    private final DialogHeader header;
    private final JTextField nameField = new JTextField();
    private final JTextField emailField = new JTextField();
    private final JLabel identityNote = new JLabel(" ");
    /** The repository's own {@code user.name} / {@code user.email} as read ({@code ""}: not set there). */
    private String readName = "";
    private String readEmail = "";
    private final JTextField urlField = new JTextField(36);
    private final JLabel urlNote = new JLabel(" ");
    private final JButton removeButton = new JButton(Messages.get("repoSettings.remote.remove"));
    /** The sign-in saved for an HTTPS origin (Git's credential helper); hidden for other URLs. */
    private final JLabel loginLabel = new JLabel(Messages.get("repoSettings.login"));
    private final JPanel loginRow = new JPanel(new BorderLayout(UIScale.scale(6), 0));
    private final JLabel loginUser = new JLabel();
    private final JPasswordField passwordField = new JPasswordField(12);
    private final JButton showButton = new JButton(Messages.get("repoSettings.login.show"));
    private final JButton copyButton = new JButton(Messages.get("repoSettings.login.copy"));
    private final JButton forgetButton = new JButton(Messages.get("repoSettings.login.forget"));
    private final char echoChar = passwordField.getEchoChar();
    /** The URL whose sign-in is shown; {@code null}: none. */
    private transient String loginUrl;
    /** The saved sign-in shown; {@code null}: none (yet). */
    private transient Credentials login;
    private final JRadioButton inheritButton = new JRadioButton(Messages.get("repoSettings.ssh.inherit"));
    private final JRadioButton ownButton = new JRadioButton(Messages.get("repoSettings.ssh.own"));
    private final SshKeyField keyField = new SshKeyField(Messages.get("repoSettings.ssh.key.placeholder"));
    private final JLabel inheritNote = new JLabel();
    private final JLabel manualNote = new JLabel(" ");
    private final JButton okButton = new JButton(Messages.get("settings.ok"));
    /** URL of origin as read; {@code null} until read or if there is no origin. */
    private transient String readUrl;
    /** {@code core.sshCommand} as read; {@code null} until read or if not set. */
    private transient String readCommand;
    /** How pulls join the commits here: 0 as in Settings, 1 merge, 2 rebase. */
    private final JComboBox<String> pullBox = new JComboBox<>(new String[] {
        Messages.get("repoSettings.pull.inherit"), Messages.get("settings.pull.merge"),
        Messages.get("settings.pull.rebase")});
    /** The repository's own {@code pull.rebase} as read; {@code null} until read. */
    private transient Optional<Boolean> readPull;
    /** Encoding of text files that are not UTF-8; the first item: not set (the system's encoding). */
    private final JComboBox<String> encodingBox = new JComboBox<>(encodingItems());
    /** The repository's own {@code gui.encoding} as read; {@code null} until read. */
    private transient Optional<String> readEncoding;
    /** Shown only for a repository the user trusts: the trust can be taken back here. */
    private JPanel trustHeading;
    private final JPanel trustRow = new JPanel(new BorderLayout(8, 0));
    private final JLabel trustNote = new JLabel(Messages.get("repoSettings.trust.note"));
    private final JButton trustButton = new JButton(Messages.get("repoSettings.trust.forget"));
    private boolean loaded;
    private boolean saved;
    private transient SwingWorker<Current, Void> reader;

    /** What the background read found ({@code null}: not set). */
    private record Current(GitIdentity global, RepositoryIdentity identity, String url, String sshCommand,
                           Optional<Boolean> globalPull, Optional<Boolean> ownPull, Optional<String> encoding,
                           boolean trusted) {
    }

    /** Common encodings of older text files (UTF-8 is always tried first, so it is not among them). */
    private static final String[] ENCODINGS = {"windows-1251", "windows-1250", "windows-1252", "windows-1253",
        "windows-1254", "windows-1257", "KOI8-R", "KOI8-U", "IBM866", "ISO-8859-1", "ISO-8859-2", "ISO-8859-5",
        "ISO-8859-15", "Shift_JIS", "EUC-JP", "GBK", "GB18030", "Big5", "EUC-KR"};

    private static String[] encodingItems() {
        List<String> items = new ArrayList<>();
        items.add(Messages.format("repoSettings.encoding.auto", TextDecoding.systemCharset().name()));
        for (String name : ENCODINGS) {
            if (TextDecoding.charset(name).isPresent()) {
                items.add(name);
            }
        }
        return items.toArray(new String[0]);
    }

    RepositorySettingsDialog(Window owner, GitService git, Path repository, Optional<Path> globalKey) {
        super(owner, Messages.get("repoSettings.title"), ModalityType.APPLICATION_MODAL);
        this.git = git;
        this.repository = repository;
        Path folder = repository.getFileName();
        header = new DialogHeader(Messages.format("repoSettings.header", folder == null ? repository : folder),
                repository.toString());

        for (JTextField field : new JTextField[] {nameField, emailField}) {
            field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, Messages.get("settings.git.loading"));
        }
        identityNote.setText(Messages.get("repoSettings.user.note"));
        urlField.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, Messages.get("repoSettings.url.placeholder"));
        urlField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                updateUrlNote();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                updateUrlNote();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                updateUrlNote();
            }
        });

        ButtonGroup group = new ButtonGroup();
        group.add(inheritButton);
        group.add(ownButton);
        inheritButton.setSelected(true);
        inheritButton.addActionListener(e -> updateEnabled());
        ownButton.addActionListener(e -> {
            updateEnabled();
            keyField.textField().requestFocusInWindow();
        });
        inheritNote.setText(globalKey.map(key -> Messages.format("repoSettings.ssh.inherit.key", key))
                .orElse(Messages.get("repoSettings.ssh.inherit.default")));
        for (JLabel note : new JLabel[] {identityNote, urlNote, inheritNote, manualNote}) {
            note.setForeground(UIManager.getColor("Label.disabledForeground"));
        }

        JPanel root = new JPanel(new BorderLayout());
        root.add(header, BorderLayout.NORTH);
        root.add(createForm(), BorderLayout.CENTER);
        root.add(createButtons(), BorderLayout.SOUTH);
        setContentPane(root);

        okButton.addActionListener(e -> accept());
        removeButton.addActionListener(e -> removeRemote());
        showButton.addActionListener(e -> togglePassword());
        copyButton.addActionListener(e -> copyPassword());
        forgetButton.addActionListener(e -> forgetLogin());
        trustButton.addActionListener(e -> forgetTrust());
        getRootPane().setDefaultButton(okButton);
        getRootPane().registerKeyboardAction(e -> dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setLoading(true);
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
        read();
    }

    /** Shows the dialog for {@code repository}; returns whether something was saved. */
    static boolean show(Component parent, GitService git, Path repository, Optional<Path> globalKey) {
        Window owner = parent instanceof Window ? (Window) parent : SwingUtilities.getWindowAncestor(parent);
        RepositorySettingsDialog dialog = new RepositorySettingsDialog(owner, git, repository, globalKey);
        dialog.setVisible(true);
        return dialog.saved;
    }

    private JPanel createForm() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(12, 12, 0, 12));
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.WEST;

        addSection(form, c, 0, Messages.get("repoSettings.user.header"), true);
        addRow(form, c, 1, "settings.git.name", nameField);
        addRow(form, c, 2, "settings.git.email", emailField);
        addNote(form, c, 3, identityNote, 4);

        addSection(form, c, 5, Messages.format("repoSettings.remote.header", REMOTE), false);
        JLabel urlLabel = new JLabel(Messages.get("repoSettings.url"));
        urlLabel.setLabelFor(urlField);
        c.gridx = 0;
        c.gridy = 6;
        c.gridwidth = 1;
        c.fill = GridBagConstraints.NONE;
        c.weightx = 0;
        c.insets = new Insets(0, 0, 0, 8);
        form.add(urlLabel, c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new Insets(0, 0, 0, 0);
        JPanel urlRow = new JPanel(new BorderLayout(UIScale.scale(6), 0));
        urlRow.add(urlField, BorderLayout.CENTER);
        urlRow.add(removeButton, BorderLayout.EAST);
        form.add(urlRow, c);
        addNote(form, c, 7, urlNote, 4);
        createLoginRow(form, c, 8);

        addSection(form, c, 9, Messages.get("settings.pull.header"), false);
        addRow(form, c, 10, "settings.pull.mode", pullBox);
        addNote(form, c, 11, new JLabel(Messages.get("settings.pull.note")), 4);
        addNote(form, c, 12, new JLabel(Messages.get("settings.pull.autostash")), 2);

        encodingBox.setEditable(true); // any encoding Java knows can be typed
        addSection(form, c, 13, Messages.get("repoSettings.encoding.header"), false);
        addRow(form, c, 14, "repoSettings.encoding.label", encodingBox);
        addNote(form, c, 15, new JLabel(Messages.get("repoSettings.encoding.note")), 4);

        addSection(form, c, 16, Messages.get("repoSettings.ssh.header"), false);
        c.gridx = 0;
        c.gridy = 17;
        c.gridwidth = 2;
        c.fill = GridBagConstraints.NONE;
        c.weightx = 0;
        c.insets = new Insets(0, 0, 0, 0);
        form.add(inheritButton, c);
        c.gridy = 18;
        c.insets = new Insets(0, indent(), 0, 0);
        form.add(inheritNote, c);

        c.gridy = 19;
        c.gridwidth = 1;
        c.insets = new Insets(8, 0, 0, 8);
        form.add(ownButton, c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new Insets(8, 0, 0, 0);
        form.add(keyField, c);

        addNote(form, c, 20, new JLabel(Messages.get("repoSettings.ssh.note")), 10);
        addNote(form, c, 21, manualNote, 4);

        trustHeading = addSection(form, c, 22, Messages.get("repoSettings.trust.header"), false);
        trustNote.setForeground(UIManager.getColor("Label.disabledForeground"));
        trustRow.add(trustNote, BorderLayout.CENTER);
        trustRow.add(trustButton, BorderLayout.EAST);
        c.gridx = 0;
        c.gridy = 23;
        c.gridwidth = 2;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new Insets(0, 0, 0, 0);
        form.add(trustRow, c);
        showTrust(false);
        return form;
    }

    /** "Saved sign-in: user [••••] Show Copy Forget…" under the URL of origin. */
    private void createLoginRow(JPanel form, GridBagConstraints c, int row) {
        passwordField.setEditable(false);
        passwordField.setToolTipText(Messages.get("repoSettings.login.tooltip"));
        loginUser.setToolTipText(Messages.get("repoSettings.login.tooltip"));
        sameWidth(showButton, "repoSettings.login.show", "repoSettings.login.hide");
        sameWidth(copyButton, "repoSettings.login.copy", "repoSettings.login.copied");
        JPanel buttons = new JPanel(new GridLayout(1, 0, UIScale.scale(6), 0));
        buttons.add(showButton);
        buttons.add(copyButton);
        buttons.add(forgetButton);
        loginRow.add(loginUser, BorderLayout.WEST);
        loginRow.add(passwordField, BorderLayout.CENTER);
        loginRow.add(buttons, BorderLayout.EAST);
        loginLabel.setLabelFor(passwordField);
        c.gridx = 0;
        c.gridy = row;
        c.gridwidth = 1;
        c.fill = GridBagConstraints.NONE;
        c.weightx = 0;
        c.insets = new Insets(8, 0, 0, 8);
        form.add(loginLabel, c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new Insets(8, 0, 0, 0);
        form.add(loginRow, c);
        setLoginVisible(false);
        showLogin(null, " ");
    }

    /** Keeps {@code button} as wide as its widest text, so it does not jump when the text changes. */
    private static void sameWidth(JButton button, String... keys) {
        String text = button.getText();
        int width = 0;
        for (String key : keys) {
            button.setText(Messages.get(key));
            width = Math.max(width, button.getPreferredSize().width);
        }
        button.setText(text);
        button.setPreferredSize(new Dimension(width, button.getPreferredSize().height));
    }

    private static void addRow(JPanel form, GridBagConstraints c, int row, String labelKey, JComponent field) {
        JLabel label = new JLabel(Messages.get(labelKey));
        label.setLabelFor(field);
        c.gridx = 0;
        c.gridy = row;
        c.gridwidth = 1;
        c.fill = GridBagConstraints.NONE;
        c.weightx = 0;
        c.insets = new Insets(row == 1 ? 0 : 6, 0, 0, 8);
        form.add(label, c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new Insets(row == 1 ? 0 : 6, 0, 0, 0);
        form.add(field, c);
    }

    /**
     * A section title followed by a line to the right edge, as in the Settings; {@code first}: at the top,
     * without the space and the line that separate it from the section above.
     */
    private static JPanel addSection(JPanel form, GridBagConstraints c, int row, String title, boolean first) {
        JLabel section = new JLabel(title);
        section.setFont(section.getFont().deriveFont(Font.BOLD));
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
        return heading;
    }

    private static void addNote(JPanel form, GridBagConstraints c, int row, JLabel note, int top) {
        note.setForeground(UIManager.getColor("Label.disabledForeground"));
        c.gridx = 0;
        c.gridy = row;
        c.gridwidth = 2;
        c.fill = GridBagConstraints.NONE;
        c.weightx = 0;
        c.insets = new Insets(top, 0, 0, 0);
        form.add(note, c);
    }

    /** Left edge of a radio button's text. */
    private int indent() {
        return inheritButton.getPreferredSize().width - inheritButton.getFontMetrics(inheritButton.getFont())
                .stringWidth(inheritButton.getText());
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

    private void read() {
        reader = new SwingWorker<Current, Void>() {
            @Override
            protected Current doInBackground() {
                return new Current(git.globalIdentity(repository), git.repositoryIdentity(repository),
                        git.remoteUrl(repository, REMOTE).orElse(null),
                        git.repositorySshCommand(repository).orElse(null),
                        git.globalPullRebase(repository), git.repositoryPullRebase(repository),
                        git.repositoryEncoding(repository), git.isTrustedRepository(repository));
            }

            @Override
            protected void done() {
                try {
                    Current current = get();
                    showIdentity(current.identity(), current.global());
                    show(current.url(), current.sshCommand());
                    readLogin(current.url());
                    showPull(current.globalPull(), current.ownPull());
                    showEncoding(current.encoding());
                    showTrust(current.trusted());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    header.showError(Messages.format("repoSettings.readError", Dialogs.describe(e.getCause())));
                }
            }
        };
        reader.execute();
    }

    /**
     * Fills the user fields with the repository's own values; an empty field shows (as its placeholder) the
     * global value that applies instead.
     */
    void showIdentity(RepositoryIdentity identity, GitIdentity global) {
        readName = identity.ownName() ? identity.identity().name() : "";
        readEmail = identity.ownEmail() ? identity.identity().email() : "";
        fill(nameField, readName, inheritedPlaceholder(global.name()));
        fill(emailField, readEmail, inheritedPlaceholder(global.email()));
        pack();
    }

    private static String inheritedPlaceholder(String globalValue) {
        return globalValue.isBlank() ? Messages.get("repoSettings.user.inheritedNone")
                : Messages.format("repoSettings.user.inherited", globalValue);
    }

    /** Whether OK has to write the user (blank and unset count as the same). */
    /** Selects the repository's own pull mode; the first item names the mode of the Settings. */
    void showPull(Optional<Boolean> global, Optional<Boolean> own) {
        String inherited = Messages.get(global.orElse(false) ? "settings.pull.rebase" : "settings.pull.merge");
        pullBox.removeItemAt(0);
        pullBox.insertItemAt(Messages.format("repoSettings.pull.inheritFrom", inherited), 0);
        pullBox.setSelectedIndex(own.map(rebase -> rebase ? 2 : 1).orElse(0));
        readPull = own;
    }

    /** The pull mode chosen for the repository; empty: as in Settings. */
    Optional<Boolean> chosenPull() {
        int index = pullBox.getSelectedIndex();
        return index <= 0 ? Optional.empty() : Optional.of(index == 2);
    }

    boolean pullChanged() {
        return readPull != null && !readPull.equals(chosenPull());
    }

    /** Selects the repository's own encoding; empty: the first item (not set). */
    void showEncoding(Optional<String> own) {
        readEncoding = own;
        if (own.isPresent()) {
            encodingBox.setSelectedItem(own.get()); // also a name that is not in the list
        } else {
            encodingBox.setSelectedIndex(0);
        }
    }

    /** The encoding typed or chosen; empty: not set (the first item or nothing typed). */
    Optional<String> chosenEncoding() {
        Object typed = encodingBox.isEditable() ? encodingBox.getEditor().getItem() : encodingBox.getSelectedItem();
        String name = typed == null ? "" : typed.toString().strip();
        return name.isEmpty() || name.equals(encodingBox.getItemAt(0)) ? Optional.empty() : Optional.of(name);
    }

    boolean encodingChanged() {
        return readEncoding != null && !readEncoding.equals(chosenEncoding());
    }

    boolean identityChanged() {
        return !nameField.getText().strip().equals(readName.strip())
                || !emailField.getText().strip().equals(readEmail.strip());
    }

    private static void fill(JTextField field, String value, String placeholder) {
        field.setText(value);
        field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, placeholder);
        field.setCaretPosition(0);
    }

    /** Fills the form: the URL of origin and {@code core.sshCommand} ({@code null}: not set). */
    void show(String url, String command) {
        readUrl = url;
        urlField.setText(url == null ? "" : url);
        urlField.setCaretPosition(0);
        readCommand = command;
        (command == null ? inheritButton : ownButton).setSelected(true);
        keyField.setKey(SshCommand.keyOf(command));
        manualNote.setText(command != null && !SshCommand.isPlainKeyCommand(command)
                ? Messages.format("repoSettings.ssh.manual", command) : " ");
        loaded = true;
        setLoading(false);
        updateUrlNote();
        pack();
    }

    /** Says how Git signs in for the URL typed, so the user sees whether the SSH key is used at all. */
    private void updateUrlNote() {
        String url = urlField.getText().strip();
        String text;
        if (url.isEmpty()) {
            text = loaded && readUrl == null ? Messages.format("repoSettings.url.none", REMOTE) : " ";
        } else {
            text = Messages.get(transportNoteKey(RemoteUrls.transport(url)));
        }
        urlNote.setText(text);
    }

    static String transportNoteKey(RemoteUrls.Transport transport) {
        switch (transport) {
            case SSH:
                return "repoSettings.url.ssh";
            case HTTPS:
                return "repoSettings.url.https";
            case LOCAL:
                return "repoSettings.url.local";
            default:
                return "repoSettings.url.other";
        }
    }

    private void setLoading(boolean loading) {
        nameField.setEnabled(!loading);
        emailField.setEnabled(!loading);
        urlField.setEnabled(!loading);
        removeButton.setEnabled(!loading && readUrl != null);
        inheritButton.setEnabled(!loading);
        ownButton.setEnabled(!loading);
        okButton.setEnabled(!loading);
        updateEnabled();
    }

    private void updateEnabled() {
        keyField.setEnabled(loaded && ownButton.isSelected());
    }

    /**
     * "Remove…": after a confirmation that says what goes and what stays, removes origin at once (not on
     * OK); the dialog then shows the repository without it.
     */
    private void removeRemote() {
        Object[] message = {Dialogs.wrapped(Messages.format("repoSettings.remote.remove.confirm", REMOTE)), " ",
            new WillRunLine(List.of(git.removeRemoteCommand(REMOTE)))};
        if (!Dialogs.confirmWarning(this, Messages.get("repoSettings.remote.remove.title"), message)) {
            return;
        }
        removeButton.setEnabled(false);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                git.removeRemote(repository, REMOTE);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    saved = true; // the main window reads the branches again
                    readUrl = null;
                    urlField.setText("");
                    updateUrlNote();
                    loginUrl = null;
                    showLogin(null, " ");
                    setLoginVisible(false);
                    pack();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    removeButton.setEnabled(true);
                    header.showError(Messages.format("repoSettings.remote.remove.error",
                            Dialogs.describe(e.getCause())));
                }
            }
        }.execute();
    }

    /**
     * Reads in the background what the credential helper saved for {@code url} (only for HTTPS: other
     * URLs sign in without a password). Not for a repository whose own settings name programs and that the
     * user does not trust: reading would run them.
     */
    private void readLogin(String url) {
        loginUrl = url;
        boolean https = url != null && RemoteUrls.transport(url) == RemoteUrls.Transport.HTTPS;
        setLoginVisible(https);
        if (!https) {
            pack();
            return;
        }
        showLogin(null, Messages.get("settings.git.loading"));
        pack();
        new SwingWorker<Optional<Credentials>, Void>() {
            private boolean untrusted;

            @Override
            protected Optional<Credentials> doInBackground() {
                untrusted = !git.untrustedCommandSettings(repository).isEmpty();
                return untrusted ? Optional.empty() : git.storedCredentials(repository, url);
            }

            @Override
            protected void done() {
                if (!url.equals(loginUrl)) {
                    return; // origin removed meanwhile
                }
                try {
                    Optional<Credentials> found = get();
                    showLogin(found.orElse(null),
                            Messages.get(untrusted ? "repoSettings.login.untrusted" : "repoSettings.login.none"));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    showLogin(null, Messages.format("repoSettings.login.error", Dialogs.describe(e.getCause())));
                }
            }
        }.execute();
    }

    private void setLoginVisible(boolean visible) {
        loginLabel.setVisible(visible);
        loginRow.setVisible(visible);
    }

    /**
     * Shows {@code found} with the password hidden, or (with {@code null}) {@code status} in the empty
     * field, e.g. that nothing is saved.
     */
    void showLogin(Credentials found, String status) {
        login = found;
        String user = found == null ? "" : found.username();
        loginUser.setText(user);
        loginUser.setVisible(!user.isEmpty());
        passwordField.setText(found == null ? "" : found.password());
        passwordField.setCaretPosition(0);
        passwordField.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, found == null ? status : null);
        passwordField.setEchoChar(echoChar);
        showButton.setText(Messages.get("repoSettings.login.show"));
        showButton.setEnabled(found != null);
        copyButton.setEnabled(found != null);
        forgetButton.setEnabled(found != null);
    }

    /** "Show" / "Hide": the password in plain text until hidden again or the dialog closes. */
    private void togglePassword() {
        boolean shown = isPasswordShown();
        passwordField.setEchoChar(shown ? echoChar : (char) 0);
        showButton.setText(Messages.get(shown ? "repoSettings.login.show" : "repoSettings.login.hide"));
    }

    boolean isPasswordShown() {
        return passwordField.getEchoChar() == 0;
    }

    /** "Copy": the password to the clipboard without showing it; the button says so for a moment. */
    private void copyPassword() {
        if (login == null) {
            return;
        }
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(login.password()), null);
        copyButton.setText(Messages.get("repoSettings.login.copied"));
        Timer reset = new Timer(1500, e -> copyButton.setText(Messages.get("repoSettings.login.copy")));
        reset.setRepeats(false);
        reset.start();
    }

    /** "Forget…": after a confirmation, removes the saved sign-in at once (not on OK). */
    private void forgetLogin() {
        Credentials stored = login;
        String url = loginUrl;
        if (stored == null || url == null) {
            return;
        }
        String message = stored.username().isEmpty()
                ? Messages.format("repoSettings.login.forget.confirmNoUser", url)
                : Messages.format("repoSettings.login.forget.confirm", stored.username(), url);
        if (!Dialogs.confirmWarning(this, Messages.get("repoSettings.login.forget.title"), Dialogs.wrapped(message))) {
            return;
        }
        forgetButton.setEnabled(false);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                git.forgetCredentials(repository, url, stored);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    if (url.equals(loginUrl)) {
                        showLogin(null, Messages.get("repoSettings.login.none"));
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    forgetButton.setEnabled(true);
                    header.showError(Messages.format("repoSettings.login.forget.error",
                            Dialogs.describe(e.getCause())));
                }
            }
        }.execute();
    }

    /** Shows the Trust section only for a trusted repository (an untrusted one has nothing to take back). */
    void showTrust(boolean trusted) {
        trustHeading.setVisible(trusted);
        trustRow.setVisible(trusted);
        trustButton.setEnabled(trusted);
        pack();
    }

    /**
     * "Stop Trusting": at once (not on OK), like removing origin; the main window then reads the repository
     * again, so its strip names the programs again.
     */
    private void forgetTrust() {
        trustButton.setEnabled(false);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                git.forgetTrust(repository);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    saved = true;
                    trustNote.setText(Messages.get("repoSettings.trust.forgotten"));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    trustButton.setEnabled(true);
                    header.showError(Messages.format("repoSettings.trust.error", Dialogs.describe(e.getCause())));
                }
            }
        }.execute();
    }

    JButton trustButton() {
        return trustButton;
    }

    JLabel trustNote() {
        return trustNote;
    }

    JButton removeButton() {
        return removeButton;
    }

    JPasswordField passwordField() {
        return passwordField;
    }

    JLabel loginUser() {
        return loginUser;
    }

    JButton showButton() {
        return showButton;
    }

    JButton copyButton() {
        return copyButton;
    }

    JButton forgetButton() {
        return forgetButton;
    }

    /** The URL OK writes, or empty if it stays as it is. */
    Optional<String> changedUrl() {
        String url = urlField.getText().strip();
        if (url.isEmpty() || url.equals(readUrl)) {
            return Optional.empty();
        }
        return Optional.of(url);
    }

    /** What OK writes for the SSH key: empty removes the setting. */
    Optional<Path> chosenKey() {
        return ownButton.isSelected() ? keyField.key() : Optional.empty();
    }

    /** Whether OK has to write the SSH key (a hand-written command stays unless the user changed it). */
    boolean keyChanged() {
        if (readCommand == null) {
            return ownButton.isSelected();
        }
        if (inheritButton.isSelected()) {
            return true;
        }
        return !keyField.key().equals(SshCommand.keyOf(readCommand));
    }

    /** Why OK cannot save, or {@code null}. */
    String validationError() {
        String url = urlField.getText().strip();
        if (url.isEmpty() && readUrl != null) {
            return Messages.get("repoSettings.url.missing");
        }
        if (url.startsWith("-")) {
            return Messages.get("repoSettings.url.invalid");
        }
        Optional<String> encoding = chosenEncoding();
        if (encoding.isPresent() && TextDecoding.charset(encoding.get()).isEmpty()) {
            return Messages.format("repoSettings.encoding.invalid", encoding.get());
        }
        if (ownButton.isSelected() && keyField.key().isEmpty()) {
            return Messages.get(keyField.isInvalid() ? "repoSettings.ssh.invalid" : "repoSettings.ssh.missing");
        }
        return null;
    }

    private void accept() {
        String error = validationError();
        if (error != null) {
            header.showError(error);
            return;
        }
        Optional<String> url = changedUrl();
        boolean writeKey = keyChanged();
        boolean writeIdentity = identityChanged();
        String name = nameField.getText();
        String email = emailField.getText();
        boolean writePull = pullChanged();
        Optional<Boolean> pull = chosenPull();
        boolean writeEncoding = encodingChanged();
        Optional<String> encoding = chosenEncoding();
        if (url.isEmpty() && !writeKey && !writeIdentity && !writePull && !writeEncoding) {
            dispose();
            return;
        }
        Optional<Path> key = chosenKey();
        okButton.setEnabled(false);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                if (writeIdentity) {
                    git.setRepositoryIdentity(repository, name, email);
                }
                if (writePull) {
                    git.setRepositoryPullRebase(repository, pull);
                }
                if (writeEncoding) {
                    git.setRepositoryEncoding(repository, encoding);
                }
                url.ifPresent(u -> git.setRemoteUrl(repository, REMOTE, u));
                if (writeKey) {
                    git.setRepositorySshKey(repository, key);
                }
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    saved = true;
                    dispose();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    okButton.setEnabled(true);
                    header.showError(Messages.format("repoSettings.saveError", Dialogs.describe(e.getCause())));
                }
            }
        }.execute();
    }

    // For tests.
    JTextField nameField() {
        return nameField;
    }

    JTextField emailField() {
        return emailField;
    }

    JComboBox<String> pullBox() {
        return pullBox;
    }

    JComboBox<String> encodingBox() {
        return encodingBox;
    }

    SwingWorker<?, ?> reader() {
        return reader;
    }

    JTextField urlField() {
        return urlField;
    }

    JLabel urlNote() {
        return urlNote;
    }

    JRadioButton inheritButton() {
        return inheritButton;
    }

    JRadioButton ownButton() {
        return ownButton;
    }

    SshKeyField keyField() {
        return keyField;
    }

    JLabel manualNote() {
        return manualNote;
    }
}
