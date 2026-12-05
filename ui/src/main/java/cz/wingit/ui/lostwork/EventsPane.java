package cz.wingit.ui.lostwork;

import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import javax.swing.AbstractAction;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;

import cz.wingit.core.reflog.LostWorkEvent;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Components;
import cz.wingit.ui.common.PlaceholderTable;
import cz.wingit.ui.common.TitledPane;

/**
 * The events of the lost work window, newest first: when, what happened, and the commit before it. Events
 * that lost commits (left them behind on no branch) are highlighted; "Only lost commits" (on by default) hides
 * the others and lists each lost commit once, at its newest event; the filter field shows only events whose text contains what is typed. One event can be selected.
 */
final class EventsPane extends TitledPane {

    private static final long serialVersionUID = 1L;

    private final EventsModel model;
    private final PlaceholderTable table;
    private final JCheckBox onlyLost = new JCheckBox(Messages.get("lostWork.onlyLost"), true);
    private final JTextField filter = new JTextField(16);
    private transient List<LostWorkEvent> all = List.of();
    private boolean loaded;

    EventsPane() {
        this(new EventsModel());
    }

    private EventsPane(EventsModel model) {
        this(model, new PlaceholderTable(model));
    }

    private EventsPane(EventsModel model, PlaceholderTable table) {
        super(Messages.get("lostWork.events.title"), Components.borderlessScroll(table));
        this.model = model;
        this.table = table;
        table.setShowGrid(false);
        table.getTableHeader().setReorderingAllowed(false);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(EventsModel.WHEN).setPreferredWidth(UIScale.scale(140));
        table.getColumnModel().getColumn(EventsModel.EVENT).setPreferredWidth(UIScale.scale(520));
        table.getColumnModel().getColumn(EventsModel.BEFORE).setPreferredWidth(UIScale.scale(300));
        table.getColumnModel().getColumn(EventsModel.EVENT).setCellRenderer(new EventRenderer(model));
        table.setPlaceholder(Messages.get("lostWork.loading"));

        filter.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, Messages.get("lostWork.filter.placeholder"));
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
        onlyLost.setToolTipText(Messages.get("lostWork.onlyLost.tooltip"));
        onlyLost.addActionListener(e -> update());
        JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, UIScale.scale(8), 0));
        tools.setOpaque(false);
        tools.add(onlyLost);
        tools.add(filter);
        setHeaderTools(tools);
    }

    /** Shows {@code events} (newest first); the selected event stays selected if it is still shown. Call on the EDT. */
    void showEvents(List<LostWorkEvent> events) {
        all = List.copyOf(events);
        loaded = true;
        update();
    }

    /** No events, with a dimmed hint (loading, error). Call on the EDT. */
    void showMessage(String message) {
        all = List.of();
        loaded = false;
        model.setEvents(List.of());
        table.setPlaceholder(message);
    }

    /** Notified (on the EDT) with the selected event whenever the selection changes, empty for none. */
    void addSelectionListener(Consumer<Optional<LostWorkEvent>> listener) {
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                listener.accept(selected());
            }
        });
    }

    Optional<LostWorkEvent> selected() {
        int row = table.getSelectedRow();
        return row >= 0 && row < model.getRowCount()
                ? Optional.of(model.events.get(table.convertRowIndexToModel(row))) : Optional.empty();
    }

    /** Shown events (for tests). */
    List<LostWorkEvent> shown() {
        return model.events;
    }

    JCheckBox onlyLostBox() {
        return onlyLost;
    }

    JTextField filterField() {
        return filter;
    }

    private void update() {
        Optional<LostWorkEvent> previous = selected();
        String text = filter.getText().strip().toLowerCase(Locale.ROOT);
        List<LostWorkEvent> shown = new ArrayList<>();
        Set<String> listed = new HashSet<>();
        for (LostWorkEvent event : all) {
            // only the events that lost commits, each lost commit once (at its newest event)
            if (onlyLost.isSelected() && (!event.causedLoss() || !listed.add(event.before()))) {
                continue;
            }
            if (!text.isEmpty() && !(LostWorkText.eventWithLost(event) + ' ' + event.before() + ' '
                    + event.beforeSubject()).toLowerCase(Locale.ROOT).contains(text)) {
                continue;
            }
            shown.add(event);
        }
        model.setEvents(shown);
        if (loaded) {
            table.setPlaceholder(Messages.get(!text.isEmpty() ? "lostWork.empty.filter"
                    : onlyLost.isSelected() ? "lostWork.empty.lost" : "lostWork.empty"));
        }
        int index = previous.map(shown::indexOf).orElse(-1);
        if (index < 0 && !shown.isEmpty()) {
            index = 0;
        }
        if (index >= 0) {
            int row = table.convertRowIndexToView(index);
            table.setRowSelectionInterval(row, row);
            table.scrollRectToVisible(table.getCellRect(row, 0, true));
        }
    }

    private static final class EventsModel extends AbstractTableModel {

        private static final long serialVersionUID = 1L;
        static final int WHEN = 0;
        static final int EVENT = 1;
        static final int BEFORE = 2;
        private static final String[] COLUMNS = {
                Messages.get("lostWork.column.when"),
                Messages.get("lostWork.column.event"),
                Messages.get("lostWork.column.before"),
        };

        private transient List<LostWorkEvent> events = List.of();

        void setEvents(List<LostWorkEvent> newEvents) {
            events = List.copyOf(newEvents);
            fireTableDataChanged();
        }

        @Override
        public int getRowCount() {
            return events.size();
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
            LostWorkEvent event = events.get(row);
            switch (column) {
                case WHEN:
                    return LostWorkText.when(event.time(), ZoneId.systemDefault(), Instant.now());
                case EVENT:
                    return LostWorkText.eventWithLost(event);
                case BEFORE:
                default:
                    return LostWorkText.before(event);
            }
        }
    }

    /** Events that lost commits: bold. */
    private static final class EventRenderer extends DefaultTableCellRenderer {

        private static final long serialVersionUID = 1L;
        private final EventsModel model;

        EventRenderer(EventsModel model) {
            this.model = model;
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            LostWorkEvent event = model.events.get(table.convertRowIndexToModel(row));
            setToolTipText(LostWorkText.eventWithLost(event));
            if (event.causedLoss()) {
                setFont(getFont().deriveFont(Font.BOLD));
            }
            return this;
        }
    }
}
