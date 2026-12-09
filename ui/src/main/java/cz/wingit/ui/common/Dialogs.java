package cz.wingit.ui.common;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Image;
import java.awt.Window;
import java.io.File;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.function.LongConsumer;
import java.util.stream.Collectors;

import javax.swing.Icon;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.extras.FlatSVGUtils;
import com.formdev.flatlaf.util.UIScale;

import cz.wingit.core.GitChangedMeanwhileException;
import cz.wingit.core.GitCommandException;
import cz.wingit.core.GitMergeConflictException;
import cz.wingit.core.GitRemoteSetupException;
import cz.wingit.core.LocalFailures;
import cz.wingit.core.LocalFailures.LocalFailure;
import cz.wingit.core.remote.SshFailures;
import cz.wingit.ui.Messages;

/**
 * Standard message dialogs.
 */
public final class Dialogs {

    private static final int LONG_MESSAGE = 300;

    private Dialogs() {
    }

    /**
     * The window to put a message box over, so it opens in the middle of that window (and not of the
     * pane or button that asked for it, which may sit at an edge); {@code null} if there is none.
     */
    public static Window owner(Component parent) {
        if (parent == null || parent instanceof Window) {
            return (Window) parent;
        }
        return SwingUtilities.getWindowAncestor(parent);
    }

    /**
     * {@link JOptionPane#showOptionDialog} with the app icon in the title bar, like the other windows
     * (FlatLaf hides it in message boxes).
     */
    public static int showOptionDialog(Component parent, Object message, String title, int optionType,
                                       int messageType, Icon icon, Object[] options, Object initialValue) {
        JOptionPane pane = new JOptionPane(message, messageType, optionType, icon, options, initialValue);
        pane.setInitialValue(initialValue);
        JDialog dialog = pane.createDialog(owner(parent), title);
        showAppIcon(dialog);
        pane.selectInitialValue();
        dialog.setVisible(true);
        dialog.dispose();
        Object selected = pane.getValue();
        if (selected == null) {
            return JOptionPane.CLOSED_OPTION;
        }
        if (options == null) {
            return selected instanceof Integer ? (Integer) selected : JOptionPane.CLOSED_OPTION;
        }
        for (int i = 0; i < options.length; i++) {
            if (options[i].equals(selected)) {
                return i;
            }
        }
        return JOptionPane.CLOSED_OPTION;
    }

    /** {@link JOptionPane#showConfirmDialog} with the app icon, see {@link #showOptionDialog}. */
    public static int showConfirmDialog(Component parent, Object message, String title, int optionType,
                                        int messageType) {
        return showOptionDialog(parent, message, title, optionType, messageType, null, null, null);
    }

    /** {@link JOptionPane#showMessageDialog} with the app icon, see {@link #showOptionDialog}. */
    public static void showMessageDialog(Component parent, Object message, String title, int messageType) {
        showOptionDialog(parent, message, title, JOptionPane.DEFAULT_OPTION, messageType, null, null, null);
    }

    /** Shows the app icon in the title bar of {@code dialog}, like the other windows. */
    public static void showAppIcon(JDialog dialog) {
        dialog.setIconImages(appIcon());
        dialog.getRootPane().putClientProperty(FlatClientProperties.TITLE_BAR_SHOW_ICON, true);
    }

    private static List<Image> appIcon;

    private static List<Image> appIcon() {
        if (appIcon == null) {
            appIcon = FlatSVGUtils.createWindowIconImages("/cz/wingit/ui/icons/app/wingit.svg");
        }
        return appIcon;
    }

    public static void showError(Component parent, String title, String message) {
        showMessageDialog(parent, messageComponent(message), title, JOptionPane.ERROR_MESSAGE);
    }

    /** Opens the Git command log at a command (by its log number); {@code null} until the main window sets it. */
    private static LongConsumer commandLogOpener;

    /**
     * Lets error dialogs of failed Git commands offer to show the command in the Git command log:
     * {@code opener} gets the command's log number. Call on the EDT.
     */
    public static void setCommandLogOpener(LongConsumer opener) {
        commandLogOpener = opener;
    }

    /**
     * Shows an error; for failed Git commands the Git output is shown instead of a stack-trace text, with a
     * button that shows the command in the Git command log.
     */
    public static void showError(Component parent, String title, Throwable error) {
        Throwable t = unwrap(error);
        if (t instanceof GitCommandException g) {
            Optional<LocalFailure> failure = LocalFailures.find(g.stderr());
            if (failure.isPresent() && failure.get().kind() == LocalFailures.Kind.LOCKED) {
                // a crashed Git left its lock behind: offer to delete it
                LocalProblems.offerLockRemoval(parent, title, g.stderr(), failure.get().detail());
                return;
            }
            LongConsumer opener = commandLogOpener;
            if (g.logId() >= 0 && opener != null) {
                String show = Messages.get("error.showInCommandLog");
                String ok = UIManager.getString("OptionPane.okButtonText");
                int choice = showOptionDialog(parent, messageComponent(describe(t)), title, JOptionPane.DEFAULT_OPTION,
                        JOptionPane.ERROR_MESSAGE, null, new Object[] {show, ok}, ok);
                if (choice == 0) {
                    opener.accept(g.logId());
                }
                return;
            }
        }
        showError(parent, title, describe(t));
    }

    private static Throwable unwrap(Throwable error) {
        Throwable t = error;
        while (t instanceof ExecutionException && t.getCause() != null) {
            t = t.getCause();
        }
        return t;
    }

    public static void showWarning(Component parent, String title, String message) {
        showMessageDialog(parent, messageComponent(message), title, JOptionPane.WARNING_MESSAGE);
    }

    public static void showInfo(Component parent, String title, String message) {
        showMessageDialog(parent, messageComponent(message), title, JOptionPane.INFORMATION_MESSAGE);
    }

    public static boolean confirm(Component parent, String title, String message) {
        return showConfirmDialog(parent, message, title, JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION;
    }

    /** Yes/No question with a warning icon, for destructive actions; {@code message} may hold components. */
    public static boolean confirmWarning(Component parent, String title, Object message) {
        return showConfirmDialog(parent, message, title, JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    /**
     * {@link #confirmWarning} with No as the default button, for actions that lose work: Enter or a hasty
     * click on the focused button does nothing.
     */
    public static boolean confirmWarningDefaultNo(Component parent, String title, Object message) {
        String yes = UIManager.getString("OptionPane.yesButtonText");
        String no = UIManager.getString("OptionPane.noButtonText");
        return showOptionDialog(parent, message, title, JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE,
                null, new Object[] {yes, no}, no) == 0;
    }

    /**
     * A line of a confirmation that warns the action cannot be undone, in bold and the theme's error color,
     * so it is not read over as part of the question.
     */
    public static JLabel cannotUndo(String text) {
        JLabel label = new JLabel(text);
        label.setFont(label.getFont().deriveFont(Font.BOLD));
        Color error = UIManager.getColor("Component.error.focusedBorderColor");
        label.setForeground(error != null ? error : Color.RED);
        return label;
    }

    /** Widest a {@link #wrapped} text gets before it wraps. */
    private static final int WRAP_WIDTH = 520;

    /**
     * {@code text} for a message box that wraps instead of making the box as wide as its longest line, e.g.
     * a question naming a very long branch (which is broken anywhere if it does not fit on a line).
     */
    public static JTextArea wrapped(String text) {
        JTextArea area = new JTextArea(text) {
            private static final long serialVersionUID = 1L;

            @Override
            public Dimension getPreferredSize() {
                int longest = getText().lines().mapToInt(getFontMetrics(getFont())::stringWidth).max().orElse(0);
                int width = Math.min(longest + 2, UIScale.scale(WRAP_WIDTH));
                if (getWidth() != width) {
                    setSize(width, Short.MAX_VALUE); // the height below is then that of the wrapped text
                }
                return new Dimension(width, super.getPreferredSize().height);
            }
        };
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(false);
        area.setBorder(null);
        area.setFont(UIManager.getFont("Label.font"));
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        return area;
    }

    /** Most paths listed by {@link #pathList}. */
    public static final int MAX_LISTED = 10;

    /**
     * Repository-relative paths for a message, one per line with Windows separators; after
     * {@value #MAX_LISTED} paths "and N more".
     */
    public static String pathList(List<String> paths) {
        String listed = paths.stream().limit(MAX_LISTED).map(p -> "  " + p.replace('/', File.separatorChar))
                .collect(Collectors.joining("\n"));
        return paths.size() <= MAX_LISTED ? listed
                : listed + "\n" + Messages.format("files.list.more", paths.size() - MAX_LISTED);
    }

    /**
     * Readable text of an error: Git's own output for failed Git commands, preceded by an explanation when it
     * reports a known SSH problem.
     */
    public static String describe(Throwable error) {
        Throwable t = unwrap(error);
        if (t instanceof GitRemoteSetupException setup) {
            return describeSetup(setup);
        }
        if (t instanceof GitChangedMeanwhileException changed) {
            return changed.what() == GitChangedMeanwhileException.What.FILE
                    ? Messages.format("error.changedMeanwhile.file", changed.path().replace('/', File.separatorChar))
                    : Messages.get("error.changedMeanwhile.stashes");
        }
        if (t instanceof GitMergeConflictException conflict) {
            return Messages.format(conflict.rebase() ? "remote.problem.conflicts.rebase" : "remote.problem.conflicts",
                    conflict.conflicts().size(), pathList(conflict.conflicts()));
        }
        if (t instanceof GitCommandException g && !g.stderr().isBlank()) {
            String local = LocalProblems.explain(g.stderr());
            if (local != null) {
                return withGitOutput(local, g.stderr());
            }
            return SshFailures.find(g.stderr())
                    .map(failure -> SshFailureText.describe(failure, g.stderr()))
                    .orElse(g.stderr().strip());
        }
        return t.getMessage() != null ? t.getMessage() : t.toString();
    }

    /** An explanation followed by Git's own output, for those who want the details. */
    public static String withGitOutput(String explanation, String gitOutput) {
        return explanation + "\n\n" + Messages.get("ssh.problem.gitOutput") + "\n" + gitOutput.strip();
    }

    /** Why a push, pull or fetch could not start, and what to do about it. */
    static String describeSetup(GitRemoteSetupException setup) {
        switch (setup.problem()) {
            case NO_UPSTREAM:
                return Messages.format("remote.setup.noUpstream", nonNull(setup.branch()));
            case DETACHED_HEAD:
                return Messages.get("remote.setup.detached");
            case NO_URL:
                return Messages.format("remote.setup.noUrl", nonNull(setup.remote()));
            case SEVERAL_REMOTES:
                return Messages.get("remote.setup.severalRemotes");
            default:
                return Messages.get("remote.setup.noRemote");
        }
    }

    private static String nonNull(String text) {
        return text != null ? text : "?";
    }

    static Object messageComponent(String message) {
        if (message.length() < LONG_MESSAGE && message.lines().count() < 6) {
            return message;
        }
        JTextArea area = new JTextArea(message);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setCaretPosition(0);
        JScrollPane scroll = new JScrollPane(area);
        scroll.setPreferredSize(new Dimension(UIScale.scale(520), UIScale.scale(200)));
        return scroll;
    }
}
