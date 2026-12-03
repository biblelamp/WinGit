package cz.wingit.ui.about;

import java.awt.Component;
import java.awt.event.ActionEvent;
import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JOptionPane;
import javax.swing.SwingWorker;

import cz.wingit.core.GitService;
import cz.wingit.ui.Messages;
import cz.wingit.ui.common.Dialogs;

/**
 * Actions of the Help menu.
 */
public final class HelpActions {

    private HelpActions() {
    }

    /** Opens the project website in the browser. */
    public static Action website(Component parent) {
        return link(parent, "menu.help.website", Links.WEBSITE);
    }

    /** Opens a new GitHub issue in the browser. */
    public static Action reportIssue(Component parent) {
        return link(parent, "menu.help.reportIssue", Links.NEW_ISSUE);
    }

    /** Shows the About window; {@code appVersion} supplies the version ({@code null} = development build). */
    public static Action about(Component parent, GitService git, Supplier<String> appVersion) {
        return new AbstractAction(Messages.get("menu.help.about")) {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                AboutDialog.show(parent, git, appVersion.get());
            }
        };
    }

    /**
     * Asks GitHub for the latest release in the background and tells whether it is newer than
     * {@code appVersion} ({@code null} = development build), offering its page if it is.
     */
    public static Action checkForUpdates(Component parent, Supplier<String> appVersion) {
        return new AbstractAction(Messages.get("menu.help.checkUpdates")) {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                setEnabled(false); // one check at a time
                String current = appVersion.get();
                new SwingWorker<UpdateCheck.Release, Void>() {
                    @Override
                    protected UpdateCheck.Release doInBackground() throws Exception {
                        return UpdateCheck.latest();
                    }

                    @Override
                    protected void done() {
                        setEnabled(true);
                        try {
                            showResult(parent, get(), current);
                        } catch (InterruptedException ex) {
                            Thread.currentThread().interrupt();
                        } catch (ExecutionException ex) {
                            Dialogs.showError(parent, Messages.get("update.title"),
                                    Messages.format("update.error", String.valueOf(ex.getCause().getMessage())));
                        }
                    }
                }.execute();
            }
        };
    }

    /**
     * The check at start (if chosen in Settings): in the background, and only a new release is shown;
     * being up to date, a development build ({@code appVersion} null) or no connection stay quiet.
     */
    public static void checkForUpdatesQuietly(Component parent, String appVersion) {
        if (appVersion == null) {
            return; // a development build is never the latest release
        }
        new SwingWorker<UpdateCheck.Release, Void>() {
            @Override
            protected UpdateCheck.Release doInBackground() throws Exception {
                return UpdateCheck.latest();
            }

            @Override
            protected void done() {
                try {
                    UpdateCheck.Release latest = get();
                    if (UpdateCheck.isNewer(latest.version(), appVersion)) {
                        showResult(parent, latest, appVersion);
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    // offline, GitHub unreachable, ...: the user did not ask now, so no error
                }
            }
        }.execute();
    }

    private static void showResult(Component parent, UpdateCheck.Release latest, String current) {
        String title = Messages.get("update.title");
        if (!UpdateCheck.isNewer(latest.version(), current)) {
            Dialogs.showInfo(parent, title, Messages.format("update.upToDate", current));
            return;
        }
        String message = Messages.format("update.available", latest.version(),
                current != null ? current : Messages.get("update.devBuild"));
        if (UpdateCheck.installedFromStore()) {
            message += "\n\n" + Messages.get("update.store");
        }
        Object[] options = { Messages.get("update.openPage"), Messages.get("update.close") };
        int choice = Dialogs.showOptionDialog(Dialogs.owner(parent), message, title, JOptionPane.DEFAULT_OPTION,
                JOptionPane.INFORMATION_MESSAGE, null, options, options[0]);
        if (choice == 0) {
            Links.open(parent, latest.url());
        }
    }

    private static Action link(Component parent, String key, String url) {
        return new AbstractAction(Messages.get(key)) {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                Links.open(parent, url);
            }
        };
    }
}
