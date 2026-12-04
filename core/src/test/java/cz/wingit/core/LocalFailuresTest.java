package cz.wingit.core;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import cz.wingit.core.LocalFailures.Kind;
import cz.wingit.core.LocalFailures.LocalFailure;

/** The messages below are copied from Git 2.53 (English, as WinGit runs it). */
class LocalFailuresTest {

    @Test
    void missingGitUser() {
        String stderr = "Committer identity unknown\n\n*** Please tell me who you are.\n\nRun\n\n"
                + "  git config --global user.email \"you@example.com\"\n"
                + "  git config --global user.name \"Your Name\"\n\n"
                + "to set your account's default identity.\n"
                + "fatal: no email was given and auto-detection is disabled\n";

        assertThat(LocalFailures.find(stderr)).contains(new LocalFailure(Kind.IDENTITY_MISSING, null));
    }

    @Test
    void unrelatedHistories() {
        assertThat(LocalFailures.find("fatal: refusing to merge unrelated histories\n"))
                .contains(new LocalFailure(Kind.UNRELATED_HISTORIES, null));
    }

    @Test
    void branchCheckedOutInAnotherWorktree() {
        assertThat(LocalFailures.find("fatal: 'main' is already used by worktree at 'C:/work/other copy'\n"))
                .contains(new LocalFailure(Kind.WORKTREE_IN_USE, "C:/work/other copy"));
        assertThat(LocalFailures.find("fatal: 'main' is already checked out at '/home/me/wt'\n"))
                .contains(new LocalFailure(Kind.WORKTREE_IN_USE, "/home/me/wt"));
    }

    @Test
    void switchWhileAnOperationIsInProgress() {
        assertThat(LocalFailures.find("fatal: cannot switch branch while rebasing\n"
                + "Consider \"git rebase --quit\" or \"git worktree add\".\n"))
                .contains(new LocalFailure(Kind.OPERATION_IN_PROGRESS, "rebasing"));
        assertThat(LocalFailures.find("fatal: cannot switch branch while merging\n"))
                .contains(new LocalFailure(Kind.OPERATION_IN_PROGRESS, "merging"));
        assertThat(LocalFailures.find("fatal: cannot switch branch in the middle of an am session\n"))
                .contains(new LocalFailure(Kind.OPERATION_IN_PROGRESS, "am"));
    }

    @Test
    void missingBranch() {
        assertThat(LocalFailures.find("fatal: invalid reference: origin/gone\n"))
                .contains(new LocalFailure(Kind.MISSING_REF, "origin/gone"));
    }

    @Test
    void lockFileLeftBehind() {
        String stderr = "fatal: Unable to create 'C:/work/repo/.git/index.lock': File exists.\n\n"
                + "Another git process seems to be running in this repository, e.g.\n"
                + "an editor opened by 'git commit'. Please make sure all processes\n"
                + "are terminated then try again. If it still fails, a git process\n"
                + "may have crashed in this repository earlier:\n"
                + "remove the file manually to continue.\n";

        assertThat(LocalFailures.find(stderr))
                .contains(new LocalFailure(Kind.LOCKED, "C:/work/repo/.git/index.lock"));
    }

    @Test
    void unknownOrEmptyOutput() {
        assertThat(LocalFailures.find("fatal: something else\n")).isEmpty();
        assertThat(LocalFailures.find("")).isEmpty();
        assertThat(LocalFailures.find(null)).isEmpty();
    }

    @Test
    void filesKeptOpenByAnotherProgram() {
        String stderr = "error: unable to unlink old 'docs/report.xlsx': Invalid argument\n"
                + "warning: unable to unlink 'g': Invalid argument\n"
                + "error: unable to create file build/app.jar: Permission denied\n"
                + "error: unable to unlink old 'docs/report.xlsx': Invalid argument\n"
                + "Switched to branch 'main'\n";

        assertThat(LocalFailures.busyFiles(stderr)).containsExactly("docs/report.xlsx", "g", "build/app.jar");
        assertThat(LocalFailures.busyFiles("Switched to branch 'main'\n")).isEmpty();
        assertThat(LocalFailures.busyFiles(null)).isEmpty();
    }
}
