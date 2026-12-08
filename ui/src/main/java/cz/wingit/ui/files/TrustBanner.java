package cz.wingit.ui.files;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingWorker;
import javax.swing.UIManager;

import com.formdev.flatlaf.util.ColorFunctions;

import cz.wingit.core.GitService;
import cz.wingit.core.status.RepositoryStatus;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Dialogs;

/**
 * Strip above the Files list while the opened repository's own settings name programs Git would run (e.g.
 * {@code filter.*} commands of its {@code .git/config}) and the user does not trust it yet: WinGit does not
 * run them when it reads the repository and does not fetch it in the background. The user can read why and
 * trust the repository. Hidden otherwise. Updated with every status the Files pane reads.
 */
public final class TrustBanner extends JPanel {

    private static final long serialVersionUID = 1L;

    /** Settings named in the strip itself; the details list all of them. */
    private static final int NAMED = 3;

    private final transient GitService git;
    private final transient Consumer<Path> trusted;
    private final JLabel title = new JLabel(Messages.get("trust.banner.title"));
    /** Wraps to the width of the pane (a label would be cut off). */
    private final JTextArea hint = new JTextArea();
    private final JButton details = new JButton(Messages.get("trust.banner.details"));
    private final JButton trust = new JButton(Messages.get("trust.banner.trust"));
    private transient Path repository;
    private transient List<String> settings = List.of();
    private int generation;
    private boolean busy;

    /** @param trusted runs on the EDT with a repository the user has just trusted, e.g. to refresh and fetch it */
    public TrustBanner(GitService git, FilesPane pane, Consumer<Path> trusted) {
        super(new BorderLayout(8, 2));
        this.git = git;
        this.trusted = trusted;
        Color warning = UIManager.getColor("Component.warning.focusedBorderColor");
        Color background = UIManager.getColor("Panel.background");
        if (warning != null && background != null) {
            setBackground(ColorFunctions.mix(warning, background, 0.25f));
        }
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UIManager.getColor("Component.borderColor")),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)));
        title.setFont(title.getFont().deriveFont(Font.BOLD));
        hint.setEditable(false);
        hint.setFocusable(false);
        hint.setLineWrap(true);
        hint.setWrapStyleWord(true);
        hint.setOpaque(false);
        hint.setBorder(null);
        hint.setFont(UIManager.getFont("Label.font"));
        hint.setForeground(UIManager.getColor("Label.foreground"));
        JPanel texts = new JPanel(new BorderLayout(0, 2));
        texts.setOpaque(false);
        texts.add(title, BorderLayout.NORTH);
        texts.add(hint, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        buttons.setOpaque(false);
        buttons.add(trust);
        buttons.add(details);
        add(texts, BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
        details.addActionListener(e -> showDetails());
        trust.addActionListener(e -> trustRepository());
        setVisible(false);
        pane.addStatusListener(this::update);
    }

    /** Hides the banner, e.g. when another repository is opened. */
    public void clear() {
        generation++;
        repository = null;
        settings = List.of();
        setVisible(false);
    }

    /** Reads the untrusted settings for a new status of {@code path}; shows or hides the banner. */
    private void update(Path path, RepositoryStatus status) {
        int request = ++generation;
        new SwingWorker<List<String>, Void>() {
            @Override
            protected List<String> doInBackground() {
                return git.untrustedCommandSettings(path);
            }

            @Override
            protected void done() {
                if (request != generation) {
                    return;
                }
                try {
                    show(path, get());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    show(path, List.of()); // nothing known: no banner
                }
            }
        }.execute();
    }

    void show(Path path, List<String> found) {
        repository = path;
        settings = List.copyOf(found);
        if (settings.isEmpty()) {
            setVisible(false);
            return;
        }
        String named = String.join(", ", settings.subList(0, Math.min(NAMED, settings.size())))
                + (settings.size() > NAMED ? ", …" : "");
        hint.setText(Messages.format("trust.banner.hint", named));
        trust.setEnabled(!busy);
        setVisible(true);
        revalidate();
    }

    private void showDetails() {
        if (settings.isEmpty()) {
            return;
        }
        Dialogs.showInfo(this, Messages.get("trust.details.title"),
                Messages.format("trust.details.message", "  " + String.join("\n  ", settings)));
    }

    private void trustRepository() {
        Path repo = repository;
        if (repo == null || busy) {
            return;
        }
        busy = true;
        trust.setEnabled(false);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                git.trustRepository(repo);
                return null;
            }

            @Override
            protected void done() {
                busy = false;
                trust.setEnabled(true);
                try {
                    get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    // trusted for this run all the same; only the next start will ask again
                    Dialogs.showError(TrustBanner.this, Messages.get("trust.error.title"), e.getCause());
                }
                if (repo.equals(repository)) {
                    clear();
                }
                trusted.accept(repo);
            }
        }.execute();
    }

    // For tests.
    JTextArea hintLabel() {
        return hint;
    }

    JButton trustButton() {
        return trust;
    }

    JButton detailsButton() {
        return details;
    }
}
