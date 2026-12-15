package cz.wingit.ui.remote;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.JPasswordField;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import cz.wingit.ui.Messages;
import cz.wingit.ui.Theme;

class LoginDialogTest {

    @Test
    void readsUserNameFromUrl() {
        assertThat(LoginDialog.usernameFromUrl("https://joe@github.com/a/b.git")).isEqualTo("joe");
        assertThat(LoginDialog.usernameFromUrl("https://joe:secret@github.com/a/b.git")).isEqualTo("joe");
        assertThat(LoginDialog.usernameFromUrl("https://github.com/a/b.git")).isEmpty();
        assertThat(LoginDialog.usernameFromUrl("not a url")).isEmpty();
    }

    @Test
    void displayUrlHidesUserInfo() {
        assertThat(LoginDialog.displayUrl("https://joe:secret@github.com/a/b.git"))
                .isEqualTo("https://github.com/a/b.git");
        assertThat(LoginDialog.displayUrl("https://dev.example:8443/r.git")).isEqualTo("https://dev.example:8443/r.git");
    }

    @Test
    void headerShowsUrl() {
        assertThat(Messages.format("login.header", "https://github.com/a/b.git"))
                .isEqualTo("Sign in to https://github.com/a/b.git");
    }

    @Test
    void passwordFieldGetsTheEyeThatShowsThePassword() throws Exception {
        Theme.install(Theme.Mode.LIGHT);
        AtomicBoolean eye = new AtomicBoolean();
        SwingUtilities.invokeAndWait(() -> {
            JPasswordField field = new JPasswordField(24);
            LoginDialog.showRevealButton(field);
            for (java.awt.Component child : field.getComponents()) {
                eye.compareAndSet(false, child instanceof JToggleButton);
            }
        });
        assertThat(eye).isTrue();
    }
}
