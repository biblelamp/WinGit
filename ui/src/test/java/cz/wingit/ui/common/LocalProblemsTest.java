package cz.wingit.ui.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import cz.wingit.core.GitCommandException;
import cz.wingit.core.LocalFailures;
import cz.wingit.core.LocalFailures.LocalFailure;
import cz.wingit.ui.Messages;

class LocalProblemsTest {

    @Test
    void everyKnownProblemHasItsOwnExplanation() {
        for (LocalFailures.Kind kind : LocalFailures.Kind.values()) {
            String text = LocalProblems.text(new LocalFailure(kind, "detail"));
            assertThat(text).as(kind.name()).isNotBlank().doesNotStartWith("!");
        }
        for (String what : new String[] {"merging", "rebasing", "cherry-picking", "reverting", "bisecting", "am"}) {
            String text = LocalProblems.text(new LocalFailure(LocalFailures.Kind.OPERATION_IN_PROGRESS, what));
            assertThat(text).as(what).isEqualTo(Messages.get("local.problem.inProgress."
                    + LocalProblems.inProgressKey(what)));
        }
        assertThat(LocalProblems.inProgressKey("rebasing")).isEqualTo("rebase");
        assertThat(LocalProblems.inProgressKey("cherry-picking")).isEqualTo("cherryPick");
    }

    @Test
    void gitErrorsAreExplainedAboveGitOutput() {
        GitCommandException error = new GitCommandException("git switch --no-guess main", 128,
                "fatal: 'main' is already used by worktree at 'C:/work/copy'\n");

        String text = Dialogs.describe(error);

        assertThat(text).startsWith(Messages.format("local.problem.worktree",
                "C:/work/copy".replace('/', java.io.File.separatorChar)));
        assertThat(text).endsWith("fatal: 'main' is already used by worktree at 'C:/work/copy'");
    }

    @Test
    void filesKeptOpenAreExplained() {
        GitCommandException error = new GitCommandException("git merge", 1,
                "error: unable to create file report.xlsx: Permission denied\n");

        assertThat(Dialogs.describe(error)).contains("report.xlsx")
                .startsWith(Messages.get("local.problem.busy").substring(0, 20));
    }

    @Test
    void otherErrorsStayAsGitWroteThem() {
        assertThat(Dialogs.describe(new GitCommandException("git x", 1, "fatal: odd\n"))).isEqualTo("fatal: odd");
    }
}
