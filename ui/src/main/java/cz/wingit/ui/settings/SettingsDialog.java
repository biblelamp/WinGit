package cz.wingit.ui.settings;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.UIManager;

import cz.wingit.core.GitService;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.DialogHeader;
import cz.wingit.ui.common.Dialogs;

/**
 * Modal Settings dialog: a list of sections on the left ({@link SettingsPage}s), the chosen one on the right.
 * Language and theme take effect after a restart; everything else at once. Writes to the global Git
 * configuration run in the background on OK; the dialog closes when they succeed.
 */
final class SettingsDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    /** The section shown last, opened again next time (in this run of WinGit). */
    private static int lastPage;

    private final JButton okButton = new JButton(Messages.get("settings.ok"));
    private final DialogHeader header = new DialogHeader(Messages.get("settings.header"),
            Messages.get("settings.description"));
    private final transient Preferences saved;
    private final AppearancePage appearancePage;
    private final EditorPage editorPage;
    private final GitPage gitPage;
    private final NetworkPage networkPage;
    /** In the order of the list. */
    private final transient List<SettingsPage> pages = new ArrayList<>();
    private final JList<SettingsPage> pageList;
    private final CardLayout cards = new CardLayout();
    private final JPanel pageArea = new JPanel(cards);
    private transient Preferences result;

    /**
     * @param saved  what is stored in the settings (preselected)
     * @param git    reads and writes the global Git configuration (off the EDT)
     */
    SettingsDialog(Window owner, Preferences saved, GitService git) {
        super(owner, Messages.get("settings.title"), ModalityType.APPLICATION_MODAL);
        this.saved = saved;
        appearancePage = new AppearancePage(saved.appearance());
        editorPage = new EditorPage(saved.editorFont(), saved.textEditor(), this::updateOkButton);
        gitPage = new GitPage(saved, git, this::updateOkButton);
        networkPage = new NetworkPage(saved);
        pages.add(appearancePage);
        pages.add(editorPage);
        pages.add(gitPage);
        pages.add(networkPage);

        for (int i = 0; i < pages.size(); i++) {
            JComponent content = pages.get(i).content();
            content.setBorder(BorderFactory.createEmptyBorder(12, 16, 0, 12));
            pageArea.add(content, Integer.toString(i));
        }
        pageList = new JList<>(pages.toArray(new SettingsPage[0]));
        pageList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        pageList.setCellRenderer(new DefaultListCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean isSelected, boolean cellHasFocus) {
                JLabel label = (JLabel) super.getListCellRendererComponent(list, ((SettingsPage) value).title(),
                        index, isSelected, cellHasFocus);
                label.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 16));
                return label;
            }
        });
        pageList.addListSelectionListener(e -> {
            int index = pageList.getSelectedIndex();
            if (index >= 0) {
                cards.show(pageArea, Integer.toString(index));
                lastPage = index;
            }
        });
        pageList.setSelectedIndex(Math.min(lastPage, pages.size() - 1));

        JScrollPane listScroll = new JScrollPane(pageList);
        listScroll.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, UIManager.getColor("Component.borderColor")));
        JPanel body = new JPanel(new BorderLayout());
        body.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, UIManager.getColor("Component.borderColor")));
        body.add(listScroll, BorderLayout.WEST);
        body.add(pageArea, BorderLayout.CENTER);

        JPanel root = new JPanel(new BorderLayout());
        root.add(header, BorderLayout.NORTH);
        root.add(body, BorderLayout.CENTER);
        root.add(createButtons(), BorderLayout.SOUTH);
        setContentPane(root);

        okButton.addActionListener(e -> accept());
        getRootPane().setDefaultButton(okButton);
        getRootPane().registerKeyboardAction(e -> dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        pack(); // as large as the largest page
        setMinimumSize(getSize());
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

    private JPanel createButtons() {
        JButton cancel = new JButton(Messages.get("settings.cancel"));
        cancel.addActionListener(e -> dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UIManager.getColor("Component.borderColor")),
                BorderFactory.createEmptyBorder(12, 12, 12, 12)));
        buttons.add(okButton);
        buttons.add(cancel);
        return buttons;
    }

    /** OK only while every page accepts its values (e.g. the chosen Git program runs). */
    private void updateOkButton() {
        okButton.setEnabled(pages.stream().allMatch(SettingsPage::acceptable));
    }

    private void accept() {
        pages.forEach(SettingsPage::commitEdits);
        if (!pages.stream().allMatch(SettingsPage::acceptable)) {
            return; // OK is disabled then; Enter in a field still lands here
        }
        Preferences chosen = saved;
        for (SettingsPage page : pages) {
            chosen = page.applyTo(chosen);
        }
        List<Runnable> writes = new ArrayList<>();
        pages.forEach(page -> page.backgroundWrite().ifPresent(writes::add));
        if (writes.isEmpty()) {
            result = chosen;
            dispose();
            return;
        }
        Preferences accepted = chosen;
        okButton.setEnabled(false);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                writes.forEach(Runnable::run);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    result = accepted;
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
    AppearancePage appearancePage() {
        return appearancePage;
    }

    EditorPage editorPage() {
        return editorPage;
    }

    GitPage gitPage() {
        return gitPage;
    }

    NetworkPage networkPage() {
        return networkPage;
    }

    JList<SettingsPage> pageList() {
        return pageList;
    }

    JButton okButton() {
        return okButton;
    }

    Preferences result() {
        return result;
    }
}
