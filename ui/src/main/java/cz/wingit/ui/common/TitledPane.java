package cz.wingit.ui.common;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.ToolTipManager;
import javax.swing.border.EmptyBorder;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;

import cz.wingit.ui.Messages;

/**
 * A pane with a compact header line (title on the left, optional tools on the right)
 * above its content. Base container for all main-window panes.
 */
public class TitledPane extends JPanel {

    private static final long serialVersionUID = 1L;

    /** Width of the help text, before HiDPI scaling. */
    private static final int HELP_WIDTH = 340;
    /** How long the help tooltip stays while the mouse rests on the "i" (it is longer than usual tooltips). */
    private static final int HELP_DISMISS_MS = 60_000;

    private final JPanel header = new JPanel(new BorderLayout()) {
        private static final long serialVersionUID = 1L;

        /**
         * At least as tall as a header holding a text field (the Files filter), so panes side by side have
         * their titles and separator lines at the same height whether they have header tools or not.
         */
        @Override
        public Dimension getPreferredSize() {
            Dimension size = super.getPreferredSize();
            Insets insets = getInsets();
            int withField = new JTextField().getPreferredSize().height + insets.top + insets.bottom;
            return new Dimension(size.width, Math.max(size.height, withField));
        }
    };
    /** Left side of the header: the title (or what replaced it) and the optional "i" after it. */
    private final JPanel titleBox = new JPanel();
    private JComponent headerMain;
    /** "i" after the title explaining the pane ({@link #setHelp}); {@code null} if none. */
    private JButton help;

    public TitledPane(String title, JComponent content) {
        super(new BorderLayout());

        headerMain = new JLabel(title);
        titleBox.setLayout(new BoxLayout(titleBox, BoxLayout.X_AXIS));
        titleBox.setOpaque(false);
        titleBox.add(headerMain);
        header.add(titleBox, BorderLayout.WEST);
        header.setBorder(SeparatorBorder.bottom(3, 6));

        add(header, BorderLayout.NORTH);
        add(content, BorderLayout.CENTER);
    }

    /** Changes the title text, unless the title was replaced by {@link #setHeaderMain}. */
    protected void setTitle(String title) {
        if (headerMain instanceof JLabel label) {
            label.setText(title);
        }
    }

    /** Replaces the title on the left side of the header with another component (e.g. a search field). */
    protected void setHeaderMain(JComponent main) {
        titleBox.remove(headerMain);
        headerMain = main;
        titleBox.add(main, 0);
    }

    /** Places a component (e.g. a filter field or small toolbar) on the right side of the header. */
    protected void setHeaderTools(JComponent tools) {
        header.add(tools, BorderLayout.EAST);
    }

    /**
     * Puts an "i" after the title that explains what the pane shows: {@code text} (plain text, lines
     * separated by {@code \n}) appears when the mouse rests on it and, until closed, when it is clicked.
     */
    protected void setHelp(String text) {
        String html = helpHtml(text);
        if (help == null) {
            help = new JButton(Icons.help());
            help.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
            help.setFocusable(false);
            help.setContentAreaFilled(false); // just the icon, no hover or pressed background
            help.setMargin(new Insets(0, 2, 0, 2));
            help.getAccessibleContext().setAccessibleName(Messages.get("pane.help"));
            help.addMouseListener(new MouseAdapter() {
                private int dismissDelay;

                @Override
                public void mouseEntered(MouseEvent e) {
                    dismissDelay = ToolTipManager.sharedInstance().getDismissDelay();
                    ToolTipManager.sharedInstance().setDismissDelay(HELP_DISMISS_MS);
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    ToolTipManager.sharedInstance().setDismissDelay(dismissDelay);
                }
            });
            help.addActionListener(e -> showHelpPopup());
            titleBox.add(Box.createHorizontalStrut(UIScale.scale(4)));
            titleBox.add(help);
        }
        help.setToolTipText(html);
        help.putClientProperty(HELP_HTML, html);
    }

    /** Client property of the "i" with the HTML of its popup. */
    private static final String HELP_HTML = "wingit.helpHtml";

    private void showHelpPopup() {
        JLabel label = new JLabel((String) help.getClientProperty(HELP_HTML));
        label.setBorder(new EmptyBorder(UIScale.scale(8), UIScale.scale(10), UIScale.scale(8), UIScale.scale(10)));
        JPopupMenu popup = new JPopupMenu();
        popup.add(label);
        ToolTipManager.sharedInstance().mouseExited(
                new MouseEvent(help, MouseEvent.MOUSE_EXITED, System.currentTimeMillis(), 0, 0, 0, 0, false));
        popup.show(help, 0, help.getHeight());
    }

    /** The title text; empty if the title was replaced by {@link #setHeaderMain}. */
    public String titleText() {
        return headerMain instanceof JLabel label ? label.getText() : "";
    }

    /** The tooltip HTML of the "i" of {@link #setHelp}, {@code null} if the pane has none. */
    public String helpText() {
        return help == null ? null : help.getToolTipText();
    }

    /** {@code text} as HTML of a fixed width, one paragraph per line. */
    static String helpHtml(String text) {
        StringBuilder html = new StringBuilder("<html><div style='width:")
                .append(UIScale.scale(HELP_WIDTH)).append("px'>");
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) {
                html.append("<br>");
            }
            html.append(escape(lines[i]));
        }
        return html.append("</div></html>").toString();
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
