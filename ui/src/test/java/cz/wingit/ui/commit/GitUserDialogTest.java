package cz.wingit.ui.commit;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import cz.wingit.ui.Messages;

class GitUserDialogTest {

    @Test
    void bothValuesAreNeeded() {
        assertThat(GitUserDialog.problem("Jana", "jana@example.invalid")).isNull();
        assertThat(GitUserDialog.problem("", "jana@example.invalid")).isNotNull();
        assertThat(GitUserDialog.problem("Jana", "  ")).isNotNull();
    }

    @Test
    void angleBracketsAreRefused() {
        assertThat(GitUserDialog.problem("Jana <j>", "jana@example.invalid")).isEqualTo(Messages.get("gitUser.invalid"));
        assertThat(GitUserDialog.problem("Jana", "<jana@example.invalid>")).isEqualTo(Messages.get("gitUser.invalid"));
    }
}
