package cz.wingit.ui.gitcommands;

import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;

import cz.wingit.core.cli.CommandRecord;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Components;
import cz.wingit.ui.common.PlaceholderTable;
import cz.wingit.ui.common.TitledPane;

/**
 * The commands of the Git command log, newest first: time, command, result, duration. "Only this repository"
 * (on by default while a repository is open) hides the commands run elsewhere; the filter field shows only
 * commands whose line, folder or output contains what is typed; Clear forgets the commands. One command can
 * be selected; it stays selected while new commands come.
 */
final class CommandsPane extends TitledPane {

    private static final long serialVersionUID = 1L;

    private final CommandsModel model;
    private final PlaceholderTable table;
    private final JCheckBox onlyRepository = new JCheckBox(Messages.get("gitCommands.onlyRepository"), true);
    private final JTextField filter = new JTextField(16);
    private final JButton copyReport = new JButton(Messages.get("gitCommands.copyReport"));
    private final JButton clear = new JButton(Messages.get("gitCommands.clear"));
    private transient List<CommandRecord> all = List.of();
    private transient Path repository;

    CommandsPane() {
        this(new CommandsModel());
    }

    private CommandsPane(CommandsModel model) {
        this(model, new PlaceholderTable(model));
    }

    private CommandsPane(CommandsModel model, PlaceholderTable table) {
        super(Messages.get("gitCommands.list.title"), Components.borderlessScroll(table));
        this.model = model;
        this.table = table;
        table.setShowGrid(false);
        table.getTableHeader().setReorderingAllowed(false);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(CommandsModel.TIME).setPreferredWidth(UIScale.scale(80));
        table.getColumnModel().getColumn(CommandsModel.COMMAND).setPreferredWidth(UIScale.scale(640));
        table.getColumnModel().getColumn(CommandsModel.RESULT).setPreferredWidth(UIScale.scale(110));
        table.getColumnModel().getColumn(CommandsModel.TOOK).setPreferredWidth(UIScale.scale(80));
        table.getColumnModel().getColumn(CommandsModel.COMMAND).setCellRenderer(new CommandRenderer(model));
        table.getColumnModel().getColumn(CommandsModel.RESULT).setCellRenderer(new ResultRenderer(model));
        table.getColumnModel().getColumn(CommandsModel.TOOK).setCellRenderer(new TookRenderer());

        filter.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, Messages.get("gitCommands.filter.placeholder"));
        filter.putClientProperty(FlatClientProperties.TEXT_FIELD_SHOW_CLEAR_BUTTON, true);
        filter.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "clearFilter");
        filter.getActionMap().put("clearFilter", new AbstractAction() {
            private static final long serialVersionUID = 1L;

            /** Disabled for an empty filter: the key goes on to the window (it closes). */
            @Override
            public boolean isEnabled() {
                return !filter.getText().isEmpty();
            }

            @Override
            public void actionPerformed(ActionEvent e) {
                filter.setText("");
            }
        });
        filter.getDocument().addDocumentListener(new DocumentListener() {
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
        onlyRepository.setToolTipText(Messages.get("gitCommands.onlyRepository.tooltip"));
        onlyRepository.addActionListener(e -> update());
        onlyRepository.setEnabled(false);
        copyReport.setToolTipText(Messages.get("gitCommands.copyReport.tooltip"));
        clear.setToolTipText(Messages.get("gitCommands.clear.tooltip"));
        JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, UIScale.scale(8), 0));
        tools.setOpaque(false);
        tools.add(onlyRepository);
        tools.add(filter);
        tools.add(copyReport);
        tools.add(clear);
        setHeaderTools(tools);
        update();
    }

    /** Shows {@code records} (oldest first, as the log keeps them); the selected one stays selected. EDT only. */
    void showRecords(List<CommandRecord> records) {
        all = List.copyOf(records);
        update();
    }

    /** The open repository that "Only this repository" refers to; empty: none (all commands shown). EDT only. */
    void setRepository(Optional<Path> opened) {
        repository = opened.orElse(null);
        onlyRepository.setEnabled(repository != null);
        update();
    }

    /** Notified (on the EDT) with the selected command whenever the selection changes, empty for none. */
    void addSelectionListener(Consumer<Optional<CommandRecord>> listener) {
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                listener.accept(selected());
            }
        });
    }

    /** Called when Copy for Report is clicked. */
    void addCopyReportListener(Runnable listener) {
        copyReport.addActionListener(e -> listener.run());
    }

    /**
     * Selects the command with log number {@code id}; if the filter or "Only this repository" hides it, they
     * are turned off first. Does nothing if the log no longer has it.
     */
    void select(long id) {
        if (all.stream().noneMatch(r -> r.id() == id)) {
            return;
        }
        if (model.records.stream().noneMatch(r -> r.id() == id)) {
            filter.setText("");
            onlyRepository.setSelected(false);
            update();
        }
        for (int i = 0; i < model.records.size(); i++) {
            if (model.records.get(i).id() == id) {
                int row = table.convertRowIndexToView(i);
                table.setRowSelectionInterval(row, row);
                table.scrollRectToVisible(table.getCellRect(row, 0, true));
                return;
            }
        }
    }

    /** Called when Clear is clicked. */
    void addClearListener(Runnable listener) {
        clear.addActionListener(e -> listener.run());
    }

    Optional<CommandRecord> selected() {
        int row = table.getSelectedRow();
        return row >= 0 && row < model.getRowCount()
                ? Optional.of(model.records.get(table.convertRowIndexToModel(row))) : Optional.empty();
    }

    /** Selects the newest command shown, if any. */
    void selectNewest() {
        if (model.getRowCount() > 0) {
            int row = table.convertRowIndexToView(0);
            table.setRowSelectionInterval(row, row);
            table.scrollRectToVisible(table.getCellRect(row, 0, true));
        }
    }

    /** Shown commands, newest first (for tests). */
    List<CommandRecord> shown() {
        return model.records;
    }

    JCheckBox onlyRepositoryBox() {
        return onlyRepository;
    }

    JTextField filterField() {
        return filter;
    }

    String placeholder() {
        return table.placeholder();
    }

    private void update() {
        long previous = selected().map(CommandRecord::id).orElse(-1L);
        boolean onlyHere = onlyRepository.isSelected() && repository != null;
        String text = filter.getText().strip().toLowerCase(Locale.ROOT);
        List<CommandRecord> shown = new ArrayList<>();
        for (int i = all.size() - 1; i >= 0; i--) {
            CommandRecord record = all.get(i);
            if (onlyHere && (record.workDir() == null || !record.workDir().startsWith(repository))) {
                continue;
            }
            if (!text.isEmpty() && !matches(record, text)) {
                continue;
            }
            shown.add(record);
        }
        model.setRecords(shown);
        copyReport.setEnabled(!shown.isEmpty());
        table.setPlaceholder(Messages.get(!text.isEmpty() ? "gitCommands.empty.filter"
                : onlyHere ? "gitCommands.empty.repository" : "gitCommands.empty"));
        for (int i = 0; i < shown.size(); i++) {
            if (shown.get(i).id() == previous) {
                int row = table.convertRowIndexToView(i);
                table.setRowSelectionInterval(row, row);
                return;
            }
        }
    }

    private static boolean matches(CommandRecord record, String text) {
        return (record.command() + '\n' + (record.workDir() == null ? "" : record.workDir()) + '\n' + record.output())
                .toLowerCase(Locale.ROOT).contains(text);
    }

    private static final class CommandsModel extends AbstractTableModel {

        private static final long serialVersionUID = 1L;
        static final int TIME = 0;
        static final int COMMAND = 1;
        static final int RESULT = 2;
        static final int TOOK = 3;
        private static final String[] COLUMNS = {
                Messages.get("gitCommands.column.time"),
                Messages.get("gitCommands.column.command"),
                Messages.get("gitCommands.column.result"),
                Messages.get("gitCommands.column.took"),
        };

        private transient List<CommandRecord> records = List.of();

        void setRecords(List<CommandRecord> newRecords) {
            records = List.copyOf(newRecords);
            fireTableDataChanged();
        }

        @Override
        public int getRowCount() {
            return records.size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int column) {
            return COLUMNS[column];
        }

        @Override
        public Object getValueAt(int row, int column) {
            CommandRecord record = records.get(row);
            switch (column) {
                case TIME:
                    return GitCommandsText.time(record, ZoneId.systemDefault());
                case COMMAND:
                    return GitCommandsText.command(record);
                case RESULT:
                    return GitCommandsText.result(record);
                case TOOK:
                default:
                    return GitCommandsText.took(record.took());
            }
        }
    }

    /** The whole command line as tooltip (long ones are cut off in the column). */
    private static final class CommandRenderer extends DefaultTableCellRenderer {

        private static final long serialVersionUID = 1L;
        private final CommandsModel model;

        CommandRenderer(CommandsModel model) {
            this.model = model;
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            setToolTipText(model.records.get(table.convertRowIndexToModel(row)).command());
            return this;
        }
    }

    /** Failed commands: the result in the error color of the theme (not on a selected row). */
    private static final class ResultRenderer extends DefaultTableCellRenderer {

        private static final long serialVersionUID = 1L;
        private final CommandsModel model;

        ResultRenderer(CommandsModel model) {
            this.model = model;
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            // the foreground set below stays on this renderer: reset it for every cell
            setForeground(null);
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            CommandRecord record = model.records.get(table.convertRowIndexToModel(row));
            boolean problem = record.state() == CommandRecord.State.FAILED
                    || record.state() == CommandRecord.State.NOT_STARTED;
            if (problem && !isSelected && UIManager.getColor("Component.error.focusedBorderColor") != null) {
                setForeground(UIManager.getColor("Component.error.focusedBorderColor"));
            }
            return this;
        }
    }

    private static final class TookRenderer extends DefaultTableCellRenderer {

        private static final long serialVersionUID = 1L;

        TookRenderer() {
            setHorizontalAlignment(RIGHT);
        }
    }
}
