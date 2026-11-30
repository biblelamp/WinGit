package cz.wingit.core.remote;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import cz.wingit.core.remote.RemoteFailures.Kind;
import cz.wingit.core.remote.RemoteFailures.RemoteFailure;

class RemoteFailuresTest {

    @Test
    void pushBehindTheServer() {
        String stderr = "To https://example.invalid/repo.git\n"
                + " ! [rejected]        main -> main (fetch first)\n"
                + "error: failed to push some refs to 'https://example.invalid/repo.git'\n"
                + "hint: Updates were rejected because the remote contains work that you do not\n";
        assertThat(RemoteFailures.find(stderr)).hasValue(new RemoteFailure(Kind.PUSH_BEHIND, List.of(), null));

        String diverged = " ! [rejected]        main -> main (non-fast-forward)\n";
        assertThat(RemoteFailures.find(diverged)).map(RemoteFailure::kind).hasValue(Kind.PUSH_BEHIND);
    }

    @Test
    void pushRefusedByTheServer() {
        String stderr = "remote: error: GH006: Protected branch update failed for refs/heads/main.\n"
                + "To https://example.invalid/repo.git\n"
                + " ! [remote rejected] main -> main (protected branch hook declined)\n"
                + "error: failed to push some refs to 'https://example.invalid/repo.git'\n";

        assertThat(RemoteFailures.find(stderr)).hasValue(
                new RemoteFailure(Kind.PUSH_REFUSED_BY_SERVER, List.of(), "protected branch hook declined"));
    }

    @Test
    void localChangesInTheWayListTheirFiles() {
        String stderr = "error: Your local changes to the following files would be overwritten by merge:\n"
                + "\tsrc/app.txt\n"
                + "\tdocs/read me.md\n"
                + "Please commit your changes or stash them before you merge.\n"
                + "Aborting\n";

        assertThat(RemoteFailures.find(stderr)).hasValue(new RemoteFailure(Kind.LOCAL_CHANGES_IN_WAY,
                List.of("src/app.txt", "docs/read me.md"), null));
        assertThat(RemoteFailures.find("error: cannot pull with rebase: You have unstaged changes.\n"))
                .map(RemoteFailure::kind).hasValue(Kind.LOCAL_CHANGES_IN_WAY);
    }

    @Test
    void untrackedFilesInTheWay() {
        String stderr = "error: The following untracked working tree files would be overwritten by merge:\n"
                + "\tnew.txt\n"
                + "Please move or remove them before you merge.\n"
                + "Aborting\n";

        assertThat(RemoteFailures.find(stderr)).hasValue(
                new RemoteFailure(Kind.UNTRACKED_IN_WAY, List.of("new.txt"), null));
    }

    @Test
    void unfinishedMerge() {
        String stderr = "error: Pulling is not possible because you have unmerged files.\n"
                + "hint: Fix them up in the work tree, and then use 'git add/rm <file>'\n"
                + "fatal: Exiting because of an unresolved conflict.\n";
        assertThat(RemoteFailures.find(stderr)).map(RemoteFailure::kind).hasValue(Kind.UNFINISHED_MERGE);
        assertThat(RemoteFailures.find("fatal: You have not concluded your merge (MERGE_HEAD exists).\n"))
                .map(RemoteFailure::kind).hasValue(Kind.UNFINISHED_MERGE);
    }

    @Test
    void otherErrorsAreNotRecognized() {
        assertThat(RemoteFailures.find("fatal: unable to access 'https://x/': Could not resolve host: x\n"))
                .isEmpty();
        assertThat(RemoteFailures.find("")).isEmpty();
        assertThat(RemoteFailures.find(null)).isEmpty();
    }
}
