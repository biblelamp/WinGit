package cz.wingit.ui.cherrypick;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import com.formdev.flatlaf.util.UIScale;

import cz.wingit.core.log.CommitFile;
import cz.wingit.core.log.CommitInfo;
import cz.wingit.core.merge.CherryPickCandidates;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.DialogHeader;
import cz.wingit.ui.common.Dialogs;
import cz.wingit.ui.common.LatestLoader;
import cz.wingit.ui.common.WillRunLine;
import cz.wingit.ui.history.CommitDates;
import cz.wingit.ui.log.CommitFilesPane;

/**
 * Branch → Cherry-Pick: choose a branch, then one of its commits that the current branch does not
 * have; its files show what it brings. Copied once already (same changes in the current branch): listed dimmed
 * and cannot be chosen. Merge commits are not listed.
 */
final class CherryPickDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    /** What the user chose. */
    record Result(CommitInfo commit, boolean commitNow) {
    }

    /** How many commits of the branch are listed. */
    static final int LIMIT = 200;
    private static final int WIDTH = 620;

    private final String current;
    private final JComboBox<String> source;
    private final JLabel commitsCaption = new JLabel(" ");
    private final DefaultListModel<CommitInfo> commitsModel = new DefaultListModel<>();
    private final CommitList commits = new CommitList(commitsModel);
    private final CommitFilesPane files = new CommitFilesPane();
    private final JCheckBox commitNow = new JCheckBox(Messages.get("cherryPick.commitNow"), true);
    private final WillRunLine willRun = new WillRunLine();
    private final JButton copyButton = new JButton(Messages.get("cherryPick.proceed"));
    private final transient LatestLoader<CherryPickCandidates> candidatesLoader;
    private final transient LatestLoader<List<CommitFile>> filesLoader;
    private final transient Function<String, CherryPickCandidates> candidatesReader;
    private final transient Function<String, List<CommitFile>> filesReader;
    private final transient BiFunction<String, Boolean, String> command;
    private transient Set<String> copied = Set.of();
    private transient Result result;

    /**
     * @param candidatesReader reads the commits of a branch that could be copied; called on a background thread
     * @param filesReader      reads the files a commit changes; called on a background thread
     * @param command          the Git command copying a commit runs (with "commit right away" or not)
     */
    CherryPickDialog(Window owner, String current, List<String> branches, Set<String> remote, String preselected,
                     Function<String, CherryPickCandidates> candidatesReader,
                     Function<String, List<CommitFile>> filesReader, BiFunction<String, Boolean, String> command) {
        super(owner, Messages.get("cherryPick.title"), ModalityType.APPLICATION_MODAL);
        this.current = current;
        this.candidatesReader = candidatesReader;
        this.filesReader = filesReader;
        this.command = command;
        candidatesLoader = new LatestLoader<>(this::showCandidates,
                e -> showProblem(Messages.format("cherryPick.dialog.error", Dialogs.describe(e))));
        filesLoader = new LatestLoader<>(files::showFiles,
                e -> files.showMessage(Messages.format("cherryPick.dialog.error", Dialogs.describe(e))));
        source = new JComboBox<>(branches.toArray(new String[0]));
        source.setRenderer(new SourceRenderer(remote));
        source.setMaximumRowCount(16);
        if (preselected != null && branches.contains(preselected)) {
            source.setSelectedItem(preselected);
        }
        commits.setCellRenderer(new CommitRenderer());
        commits.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        setContentPane(createContent());

        source.addActionListener(e -> loadCandidates());
        commits.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                showSelected();
            }
        });
        commitNow.addActionListener(e -> showSelected());
        copyButton.addActionListener(e -> accept());
        getRootPane().setDefaultButton(copyButton);
        getRootPane().registerKeyboardAction(e -> dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        loadCandidates();
        pack();
        setLocationRelativeTo(owner);
    }

    /**
     * Shows the dialog; returns the chosen commit and option unless cancelled.
     *
     * @param current     name of the current branch (or commit)
     * @param branches    branches to copy from (not the current one), local ones first
     * @param remote      those of {@code branches} that are remote branches
     * @param preselected branch to choose first (e.g. the one selected in the Branches pane), or {@code null}
     */
    static Optional<Result> show(Component parent, String current, List<String> branches, Set<String> remote,
                                 String preselected, Function<String, CherryPickCandidates> candidatesReader,
                                 Function<String, List<CommitFile>> filesReader,
                                 BiFunction<String, Boolean, String> command) {
        CherryPickDialog dialog = new CherryPickDialog(SwingUtilities.getWindowAncestor(parent), current, branches,
                remote, preselected, candidatesReader, filesReader, command);
        dialog.setVisible(true);
        return Optional.ofNullable(dialog.result);
    }

    private JPanel createContent() {
        JPanel center = new JPanel(new GridBagLayout());
        center.setBorder(BorderFactory.createEmptyBorder(12, 12, 0, 12));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.NORTHWEST;

        JPanel branchRow = new JPanel(new BorderLayout(8, 0));
        branchRow.add(new JLabel(Messages.get("cherryPick.dialog.source")), BorderLayout.WEST);
        branchRow.add(source, BorderLayout.CENTER);
        c.insets = new Insets(0, 0, 12, 0);
        center.add(branchRow, c);

        c.insets = new Insets(0, 0, 4, 0);
        center.add(commitsCaption, c);
        commits.setVisibleRowCount(8);
        JScrollPane scroll = new JScrollPane(commits);
        scroll.setPreferredSize(new Dimension(UIScale.scale(WIDTH), scroll.getPreferredSize().height));
        c.insets = new Insets(0, 0, 2, 0);
        c.fill = GridBagConstraints.BOTH;
        c.weighty = 1;
        center.add(scroll, c);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weighty = 0;
        c.insets = new Insets(0, 0, 10, 0);
        center.add(dimmed(new JLabel(Messages.get("cherryPick.dialog.noMerges"))), c);

        files.setPreferredSize(new Dimension(UIScale.scale(WIDTH), UIScale.scale(150)));
        c.fill = GridBagConstraints.BOTH;
        c.weighty = 0.6;
        center.add(files, c);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weighty = 0;

        c.insets = new Insets(0, 0, 2, 0);
        center.add(commitNow, c);
        JTextArea commitNowText = Dialogs.wrapped(Messages.get("cherryPick.commitNow.description"));
        commitNowText.setForeground(UIManager.getColor("Label.disabledForeground"));
        commitNowText.setBorder(BorderFactory.createEmptyBorder(0, UIScale.scale(26), 0, 0));
        c.insets = new Insets(0, 0, 0, 0);
        center.add(commitNowText, c);
        c.insets = new Insets(12, 0, 0, 0);
        center.add(willRun, c);

        JButton cancel = new JButton(Messages.get("cherryPick.cancel"));
        cancel.addActionListener(e -> dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        buttons.add(copyButton);
        buttons.add(cancel);

        JPanel root = new JPanel(new BorderLayout());
        root.add(new DialogHeader(Messages.format("cherryPick.dialog.header", current),
                Messages.get("cherryPick.dialog.description")), BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        root.add(buttons, BorderLayout.SOUTH);
        return root;
    }

    private static <T extends JComponent> T dimmed(T component) {
        component.setForeground(UIManager.getColor("Label.disabledForeground"));
        return component;
    }

    private String selectedBranch() {
        return (String) source.getSelectedItem();
    }

    private void loadCandidates() {
        String branch = selectedBranch();
        commitsModel.clear();
        copied = Set.of();
        commitsCaption.setText(Messages.format("cherryPick.dialog.commits", branch, current));
        commits.placeholder = Messages.get("cherryPick.dialog.loading");
        showSelected();
        if (branch != null) {
            candidatesLoader.load(() -> candidatesReader.apply(branch));
        }
    }

    private void showCandidates(CherryPickCandidates candidates) {
        copied = candidates.copied();
        commitsModel.clear();
        candidates.commits().forEach(commitsModel::addElement);
        commitsCaption.setText(captionText(candidates, selectedBranch(), current));
        commits.placeholder = Messages.format("cherryPick.dialog.none", selectedBranch(), current);
        commits.repaint();
        int first = firstCopyable(candidates);
        if (first >= 0) {
            commits.setSelectedIndex(first);
            commits.ensureIndexIsVisible(first);
        } else {
            showSelected();
        }
    }

    /** Index of the newest commit that is not copied yet, -1 if none. */
    static int firstCopyable(CherryPickCandidates candidates) {
        List<CommitInfo> list = candidates.commits();
        for (int i = 0; i < list.size(); i++) {
            if (!candidates.copied().contains(list.get(i).id())) {
                return i;
            }
        }
        return -1;
    }

    /** Over the list: which commits of which branch, how many. */
    static String captionText(CherryPickCandidates candidates, String branch, String current) {
        String text = Messages.format("cherryPick.dialog.commits", branch, current);
        if (candidates.commits().isEmpty()) {
            return text;
        }
        String count = candidates.more() ? Messages.format("cherryPick.dialog.newest", candidates.commits().size())
                : String.valueOf(candidates.commits().size());
        return text + " (" + count + ")";
    }

    private void showProblem(String message) {
        commitsModel.clear();
        commits.placeholder = message;
        commits.repaint();
        showSelected();
    }

    private void showSelected() {
        CommitInfo commit = commits.getSelectedValue();
        if (commit == null) {
            filesLoader.cancel();
            files.showMessage(Messages.get("cherryPick.dialog.files.placeholder"));
            copyButton.setEnabled(false);
            willRun.setVisible(false);
            return;
        }
        boolean already = copied.contains(commit.id());
        copyButton.setEnabled(!already);
        willRun.setCommand(command.apply(commit.shortId(), commitNow.isSelected()));
        willRun.setVisible(!already);
        files.showMessage(Messages.get("cherryPick.dialog.files.loading"));
        filesLoader.load(() -> filesReader.apply(commit.id()));
    }

    private void accept() {
        CommitInfo commit = commits.getSelectedValue();
        if (commit != null && copyButton.isEnabled()) {
            result = new Result(commit, commitNow.isSelected());
            dispose();
        }
    }

    // for tests
    JComboBox<String> source() {
        return source;
    }

    JList<CommitInfo> commits() {
        return commits;
    }

    JButton copyButton() {
        return copyButton;
    }

    /** The commit list; paints a dimmed hint (loading, nothing to copy, error) while it is empty. */
    private static final class CommitList extends JList<CommitInfo> {

        private static final long serialVersionUID = 1L;
        private String placeholder = "";

        CommitList(DefaultListModel<CommitInfo> model) {
            super(model);
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true; // long messages are cut with "...", no horizontal scrolling
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getModel().getSize() == 0 && placeholder != null && !placeholder.isEmpty()) {
                g.setColor(UIManager.getColor("Label.disabledForeground"));
                g.setFont(getFont());
                int pad = UIScale.scale(8);
                g.drawString(placeholder, pad, pad + g.getFontMetrics().getAscent());
            }
        }
    }

    /** "Message   author · date"; a commit copied before is dimmed and says so. */
    private final class CommitRenderer implements ListCellRenderer<CommitInfo> {

        private final CommitDates dates = CommitDates.system();
        private final JPanel panel = new JPanel(new BorderLayout(12, 0));
        private final JLabel message = new JLabel();
        private final JLabel details = new JLabel();

        CommitRenderer() {
            panel.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));
            message.putClientProperty("html.disable", Boolean.TRUE);
            details.putClientProperty("html.disable", Boolean.TRUE);
            panel.add(message, BorderLayout.CENTER);
            panel.add(details, BorderLayout.EAST);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends CommitInfo> list, CommitInfo commit,
                                                      int index, boolean isSelected, boolean cellHasFocus) {
            boolean already = copied.contains(commit.id());
            message.setText(already ? commit.message() + "   " + Messages.format("cherryPick.dialog.copied", current)
                    : commit.message());
            details.setText(commit.author() + " · " + dates.format(commit.authorTime()));
            panel.setBackground(isSelected ? list.getSelectionBackground() : list.getBackground());
            Color dim = UIManager.getColor("Label.disabledForeground");
            Color text = isSelected ? list.getSelectionForeground() : list.getForeground();
            message.setForeground(already ? dim : text);
            message.setFont(list.getFont().deriveFont(already ? Font.ITALIC : Font.PLAIN));
            details.setForeground(isSelected ? text : dim);
            panel.setToolTipText(already ? Messages.format("cherryPick.dialog.copied.tooltip", current) : null);
            return panel;
        }
    }

    /** Branch names in the combo box; remote ones get a dimmed note. */
    private static final class SourceRenderer extends DefaultListCellRenderer {

        private static final long serialVersionUID = 1L;
        private final transient Set<String> remote;

        SourceRenderer(Set<String> remote) {
            this.remote = remote;
        }

        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected,
                                                      boolean cellHasFocus) {
            String name = (String) value;
            super.getListCellRendererComponent(list, name, index, isSelected, cellHasFocus);
            if (name != null && remote.contains(name) && index >= 0) {
                setText(name + "   " + Messages.get("merge.source.remote"));
            }
            return this;
        }
    }
}
