package cz.wingit.core;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import cz.wingit.core.cli.CommandLog;
import cz.wingit.core.diff.FileDiff;
import cz.wingit.core.log.CommitDetails;
import cz.wingit.core.log.CommitFile;
import cz.wingit.core.log.CommitInfo;
import cz.wingit.core.log.HistoryReader;
import cz.wingit.core.merge.ConflictFile;
import cz.wingit.core.merge.ConflictText;
import cz.wingit.core.merge.MergeConflicts;
import cz.wingit.core.merge.MergePreview;
import cz.wingit.core.merge.MergeResult;
import cz.wingit.core.merge.MergeState;
import cz.wingit.core.merge.CherryPickCandidates;
import cz.wingit.core.merge.CherryPickCheck;
import cz.wingit.core.merge.CherryPickResult;
import cz.wingit.core.merge.RevertCheck;
import cz.wingit.core.merge.RevertResult;
import cz.wingit.core.merge.StashedMerge;
import cz.wingit.core.reflog.BranchMove;
import cz.wingit.core.reflog.LostWorkEvent;
import cz.wingit.core.reflog.ResetMode;
import cz.wingit.core.refs.RepositoryRefs;
import cz.wingit.core.refs.Stash;
import cz.wingit.core.refs.StashedPull;
import cz.wingit.core.refs.StashedSwitch;
import cz.wingit.core.refs.SwitchClash;
import cz.wingit.core.remote.Credentials;
import cz.wingit.core.status.ChangeType;
import cz.wingit.core.status.FileChange;
import cz.wingit.core.status.RepositoryStatus;
import cz.wingit.core.watch.RepositoryWatch;

/**
 * Git operations used by the UI. Implementations block; never call them on the EDT.
 */
public interface GitService {

    /** {@code true} if {@code dir} is the root of a Git working tree. */
    boolean isWorkTree(Path dir);

    /** The working tree root containing {@code dir} ({@code dir} itself or a parent), if any. */
    Optional<Path> findWorkTreeRoot(Path dir);

    /**
     * Short name of the checked-out branch, or an abbreviated commit id when HEAD is detached.
     * Empty if the repository cannot be read.
     */
    Optional<String> currentBranch(Path workTree);

    /**
     * Working tree status (staged, unstaged, untracked and conflicting files; ignored files excluded).
     *
     * @throws GitException if the repository cannot be read
     */
    RepositoryStatus status(Path workTree);

    /**
     * Both versions of a changed file and their aligned line diff: index vs working tree for
     * unstaged changes, HEAD vs index for staged-only changes, HEAD vs working tree for conflicts.
     *
     * @throws GitException if the repository cannot be read
     */
    FileDiff fileDiff(Path workTree, FileChange change);

    /**
     * Local and remote branches (with upstream and ahead/behind counts), tags and stashes.
     *
     * @throws GitException if the repository cannot be read
     */
    RepositoryRefs refs(Path workTree);

    /**
     * The newest {@code limit} commits reachable from HEAD, newest first (empty if there are none).
     *
     * @throws GitException if the repository cannot be read
     */
    List<CommitInfo> recentCommits(Path workTree, int limit);

    /**
     * A fingerprint of HEAD, the branches, remote-tracking branches, tags and the current upstream: while it
     * stays the same, a history read earlier (with its labels and marks) is still up to date. Cheap: reads
     * no commits.
     *
     * @throws GitException if the repository cannot be read
     */
    String historyVersion(Path workTree);

    /**
     * Opens the whole history of {@code revision} ({@code HEAD}, a full ref name such as
     * {@code refs/heads/main}, or a commit id) for reading in portions; the caller must close it.
     * Finding the unpushed commits happens here, so call it off the EDT.
     *
     * @throws GitException if the repository cannot be read or {@code revision} is not a commit
     */
    HistoryReader openHistory(Path workTree, String revision);

    /**
     * The commits of {@code revision} that changed {@code path}, a file or folder of the repository, newest
     * first: id (lower case) to the path the change was made under, an earlier one for a file before it was
     * renamed or moved (see {@link cz.wingit.core.log.PathHistory}). Reads the whole history: call off the EDT.
     *
     * @throws IllegalArgumentException if {@code path} is not a path in the repository
     * @throws GitException             if the repository cannot be read
     * @throws GitCancelledException    if the calling thread is interrupted
     */
    Map<String, String> commitsChanging(Path workTree, String revision, String path);

    /**
     * Metadata, full message and changed files (compared with the first parent) of commit {@code id}.
     *
     * @throws GitException if the repository or the commit cannot be read
     */
    CommitDetails commitDetails(Path workTree, String id);

    /**
     * A file changed by commit {@code id}: its version in the first parent vs the one in the commit.
     *
     * @throws GitException if the repository or the commit cannot be read
     */
    FileDiff commitFileDiff(Path workTree, String id, CommitFile file);

    /**
     * Full messages of the newest commits on HEAD (merges skipped, duplicates removed), newest first,
     * at most {@code limit}; e.g. to reuse one in the commit dialog.
     *
     * @throws GitException if the repository cannot be read
     */
    List<String> recentMessages(Path workTree, int limit);

    /**
     * How many commits a push of the checked-out branch would send: those not on its upstream (as last
     * fetched), or, without an upstream, those on no remote-tracking branch; counted up to {@code max}.
     * 0 for a repository without commits or remote-tracking branches.
     *
     * @throws GitException if the repository cannot be read
     */
    int unpushedCount(Path workTree, int max);

    /**
     * How many commits the upstream of the checked-out branch (as last fetched) has that the branch
     * does not, counted up to {@code max}: what a pull would bring. 0 without upstream or with a
     * detached HEAD.
     *
     * @throws GitException if the repository cannot be read
     */
    int unpulledCount(Path workTree, int max);

    /**
     * Version of the {@code git} executable used for writes and network operations,
     * e.g. {@code 2.47.1.windows.1}. Runs a process: call off the EDT.
     *
     * @throws GitException if Git cannot be started
     */
    String gitVersion();

    /**
     * Version of the Git at {@code executable} (empty: the one on {@code PATH}) without switching to it, to
     * check a path before it is used. Runs a process: call off the EDT.
     *
     * @throws GitException if it cannot be started or does not answer like Git
     */
    String gitVersion(Optional<Path> executable);

    /**
     * Runs the Git at {@code executable} for writes and network operations from now on; empty: {@code git}
     * from {@code PATH}. Commands already running finish with the previous one.
     */
    void setGitExecutable(Optional<Path> executable);

    /**
     * Uses the Linux {@code git} of a WSL distribution for work trees inside that distribution
     * ({@code \\wsl.localhost\<distro>\...}, {@code \\wsl$\<distro>\...}) from now on ({@code true}), or the
     * Windows Git for all work trees ({@code false}). Reads (JGit) do not change.
     */
    void setWslGit(boolean enabled);

    /**
     * Version of the {@code git} in the default WSL distribution, e.g. {@code 2.43.0}. Runs a process: call
     * off the EDT.
     *
     * @throws WslUnavailableException if {@code wsl.exe} cannot be started or no distribution is installed
     * @throws GitException             if the default distribution has no Git
     */
    String wslGitVersion();

    /**
     * {@code user.name} and {@code user.email} from the global Git configuration ({@code ~/.gitconfig} or
     * {@code ~/.config/git/config}); values that are not set are empty.
     *
     * @throws GitException if Git cannot be run
     */
    GitIdentity globalIdentity();

    /**
     * {@link #globalIdentity()} of the Git that works in {@code workTree}: for a work tree inside WSL (with
     * WSL Git on) the global configuration of that distribution. Only reads.
     *
     * @throws GitException if Git cannot be run
     */
    default GitIdentity globalIdentity(Path workTree) {
        return globalIdentity();
    }

    /**
     * {@code user.name} and {@code user.email} as commits in {@code workTree} get them (repository settings
     * first, then global and system ones), and whether the repository sets them itself.
     *
     * @throws GitException if Git cannot be run
     */
    RepositoryIdentity repositoryIdentity(Path workTree);

    /**
     * Sets {@code user.name} and {@code user.email} in the repository's own configuration
     * ({@code git config --local}); a blank value removes the repository's own value, so the global one
     * applies again.
     *
     * @throws GitException if Git cannot write the configuration
     */
    void setRepositoryIdentity(Path workTree, String name, String email);

    /**
     * Sets {@code user.name} and {@code user.email} in the global Git configuration
     * ({@code git config --global}), used by all repositories that do not set their own; a blank value
     * removes it.
     *
     * @throws GitException if Git cannot write the configuration
     */
    void setGlobalIdentity(String name, String email);

    /**
     * Adds {@code patterns} to the {@code .gitignore} in the root of {@code workTree} (created if missing);
     * patterns already there are skipped. See {@link cz.wingit.core.ignore.IgnoreChoices} for patterns that
     * ignore given new files.
     *
     * @return the patterns added
     * @throws GitException if the file cannot be read or written
     */
    List<String> ignore(Path workTree, List<String> patterns);

    /**
     * Private key used for SSH remotes (fetch, pull, push, clone, ...) of repositories that do not set
     * their own SSH command; empty: whatever {@code ssh} picks itself ({@code ~/.ssh/id_*}, agent).
     * SSH configured by the user ({@code core.sshCommand} in any Git configuration, {@code GIT_SSH_COMMAND})
     * takes precedence. Takes effect for the next operation.
     */
    void setSshKey(Optional<Path> key);

    /**
     * {@code core.sshCommand} of the repository's own configuration ({@code git config --local}), if set.
     *
     * @throws GitException if Git cannot be run
     */
    Optional<String> repositorySshCommand(Path workTree);

    /**
     * Makes Git use {@code key} for SSH remotes of this repository (sets {@code core.sshCommand} in its own
     * configuration, so plain {@code git} in a console uses the key too); empty removes the setting.
     *
     * @throws GitException if Git cannot write the configuration
     */
    void setRepositorySshKey(Path workTree, Optional<Path> key);

    /**
     * URL of {@code remote} ({@code remote.<name>.url}); empty if the remote does not exist or has no URL.
     *
     * @throws GitException if the repository cannot be read
     */
    Optional<String> remoteUrl(Path workTree, String remote);

    /**
     * Sets the URL of {@code remote} ({@code git remote set-url}), adding the remote if it does not exist
     * yet ({@code git remote add}).
     *
     * @throws IllegalArgumentException if {@code url} is blank or starts with {@code -}
     * @throws GitException             if Git refuses
     */
    void setRemoteUrl(Path workTree, String remote, String url);

    /**
     * Removes {@code remote} ({@code git remote remove}): its URL, its remote-tracking branches and the
     * upstream settings of the local branches that track it. Commits and local branches stay.
     *
     * @throws IllegalArgumentException if {@code remote} is empty or starts with {@code -}
     * @throws GitException             if Git refuses (e.g. there is no such remote)
     */
    void removeRemote(Path workTree, String remote);

    /** The command {@link #removeRemote} runs, as the user would type it. Runs nothing. */
    String removeRemoteCommand(String remote);

    /**
     * Watches the working tree for changes that can affect status or the current branch
     * (debounced; Git-ignored paths and .git internals such as objects are skipped).
     * {@code onChange} runs on a background thread.
     *
     * @throws GitException if the watch cannot be set up
     */
    RepositoryWatch watch(Path workTree, Runnable onChange);

    /**
     * Merges {@code ref} (a local branch such as {@code feature} or a remote one such as
     * {@code origin/feature}) into the current branch, without opening an editor. Fast-forwards when
     * possible unless {@code noFastForward}. On conflicts the repository stays in the merge, to be
     * resolved and committed, or aborted with {@link #abortMerge}. The outcome is determined from the
     * repository, not from Git's (possibly translated) messages.
     *
     * @throws GitCommandException if Git refuses to start (e.g. local changes would be overwritten);
     *                             {@link LocalFailures} and {@link cz.wingit.core.remote.RemoteFailures}
     *                             explain the usual reasons
     */
    MergeResult merge(Path workTree, String ref, boolean noFastForward);

    /**
     * The command {@link #merge} runs, as the user would type it ({@code git merge --no-edit --ff main}),
     * to show before the merge. Runs nothing.
     */
    String mergeCommand(String ref, boolean noFastForward);

    /**
     * {@link #merge} with the local changes put aside first ({@code git stash}) and brought back after the
     * merge, for when they are in the way of the merge. If the merge stops with conflicts, the changes wait
     * in the stash ({@link StashedMerge#STASH_MESSAGE}) until it is finished.
     *
     * @param includeUntracked also put new (untracked) files aside, e.g. when they are in the way
     * @throws GitCommandException if the merge is refused for another reason (the changes are then back)
     */
    StashedMerge mergeWithStash(Path workTree, String ref, boolean noFastForward, boolean includeUntracked);

    /**
     * Replaces {@code paths} in the working tree with their version in the index ({@code git checkout --}),
     * e.g. files Git could not update because another program had them open.
     *
     * @return the files still kept open by another program ({@link LocalFailures#busyFiles})
     */
    List<String> restoreFiles(Path workTree, List<String> paths);

    /**
     * What {@link #merge} of {@code ref} would do, read without changing anything: whether it would
     * fast-forward or create a merge commit, the newest {@code limit} incoming commits, and how many
     * files are changed locally.
     *
     * @throws GitException if the repository cannot be read or {@code ref} is not a commit
     */
    MergePreview mergePreview(Path workTree, String ref, int limit);

    /**
     * Which files would conflict if {@code ref} were merged into the current branch. Git tries the merge
     * in memory ({@code git merge-tree --write-tree}); the working tree, index and branches stay as they
     * are (the trial only adds unreferenced objects, which Git cleans up later). With a Git older than
     * 2.38, or while {@link #untrustedCommandSettings} finds something (the trial would run the repository's
     * own merge drivers), the files changed differently on both branches are returned as likely conflicts
     * instead.
     * Runs a process: may take a moment on big repositories.
     *
     * @throws GitException if the repository cannot be read or {@code ref} is not a commit
     */
    MergeConflicts mergeConflicts(Path workTree, String ref);

    /** {@code true} while a merge stopped with conflicts (or before its commit) is in progress. */
    boolean mergeInProgress(Path workTree);

    /** The message Git prepared for the commit of the merge in progress, if any. */
    Optional<String> mergeMessage(Path workTree);

    /**
     * Abandons the merge in progress ({@code git merge --abort}) and restores the state before it.
     *
     * @throws GitCommandException if there is no merge to abort or Git cannot restore the state
     */
    void abortMerge(Path workTree);

    /** The merge, rebase, cherry-pick or revert in progress (waiting for conflicts to be resolved), if any. */
    Optional<MergeState> mergeState(Path workTree);

    /**
     * The settings of {@code workTree} itself (its {@code .git/config} or hooks) that would make Git run a
     * program, e.g. {@code filter.crypt} or {@code core.sshCommand}, while the user does not trust the
     * repository; empty if there are none or the user trusts it. Until then the repository's own
     * {@code filter.*} commands are not run when its status or diffs are read (files they would convert may
     * look changed), it is not fetched in the background, and merges are not tried in advance
     * ({@link #mergeConflicts}, {@link #predictSwitchClashes}).
     *
     * @throws GitException if the repository cannot be read
     */
    List<String> untrustedCommandSettings(Path workTree);

    /**
     * Trusts {@code workTree} from now on, also in later runs: its own settings may make Git run programs
     * (see {@link #untrustedCommandSettings}).
     *
     * @throws GitException if the choice cannot be saved; it holds for this run
     */
    void trustRepository(Path workTree);

    /** Whether the user trusts {@code workTree} ({@link #trustRepository}); reads no repository. */
    boolean isTrustedRepository(Path workTree);

    /**
     * Stops trusting {@code workTree}, e.g. when it is removed from the list: another repository may appear
     * in its folder later.
     *
     * @throws GitException if the choice cannot be saved
     */
    void forgetTrust(Path workTree);

    /**
     * A file with a conflict as the conflict view shows it: which sides have it and its conflicts.
     *
     * @throws GitException if the repository or the file cannot be read
     */
    ConflictFile conflictFile(Path workTree, String path);

    /**
     * Resolves conflict number {@code index} (0-based) of the file on disk with {@code choice}; the file's
     * other bytes (encoding, line endings) stay as they are. When no conflict is left, the file is marked as
     * resolved ({@code git add}).
     *
     * @param expectedCount how many conflicts the file had when it was shown; if it has another number now,
     *                      nothing is changed
     * @throws GitException if the file changed meanwhile or cannot be written
     */
    void resolveConflict(Path workTree, String path, int index, int expectedCount, ConflictText.Choice choice);

    /**
     * Resolves the whole file with one side: the target ("ours") or the source ("theirs") version, and marks
     * it as resolved; if that side deleted the file, it is deleted.
     */
    void takeConflictSide(Path workTree, String path, boolean target);

    /** Marks files as resolved as they are on disk ({@code git add}; a file not on disk as deleted). */
    void markResolved(Path workTree, List<String> paths);

    /**
     * Continues a rebase, cherry-pick or revert after its conflicts were resolved (no editor is opened).
     *
     * @throws GitMergeConflictException if it stopped again with new conflicts
     * @throws IllegalArgumentException  for a merge (it is finished with a commit)
     */
    void continueOperation(Path workTree, MergeState.Kind kind);

    /** Abandons the operation in progress and restores the state before it ({@code --abort}). */
    void abortOperation(Path workTree, MergeState.Kind kind);

    /**
     * The {@code git} commands WinGit ran in this session (the Git command log). Reads done by JGit run no
     * command and are not listed.
     */
    CommandLog commandLog();

    /**
     * What moved the branches and HEAD, newest first, at most {@code limit} events, each with the commit
     * the branch was at before and how many commits are on no branch any more ("recover lost work").
     */
    List<LostWorkEvent> lostWork(Path workTree, int limit);

    /** What moving the checked-out branch to {@code commit} (a commit id) would do; see {@link #moveBranchTo}. */
    BranchMove branchMove(Path workTree, String commit);

    /**
     * Moves the checked-out branch to {@code commit} (a commit id) and updates the files to it, keeping
     * uncommitted changes ({@code git reset --keep}). Git refuses when a changed file differs between the two
     * commits; nothing is changed then. The old place stays in the reflog, so the move can be undone.
     *
     * @return files another program kept open, so Git could not update them (see
     *         {@link LocalFailures#busyFiles})
     * @throws GitCommandException if Git refuses (local changes in the way, see {@link LocalFailures})
     */
    List<String> moveBranchTo(Path workTree, String commit);

    /**
     * Resets the checked-out branch to {@code commit} (a commit id): {@code git reset --soft|--mixed|--hard}.
     * Check {@link #branchMove} first. The old place stays in the reflog ("recover lost work"); with
     * {@link ResetMode#HARD} uncommitted changes are lost for good.
     *
     * @return files another program kept open, so Git could not update them
     * @throws GitCommandException if Git refuses
     */
    List<String> reset(Path workTree, String commit, ResetMode mode);

    /** Whether {@code commit} (a commit id) can be reverted now; see {@link #revert}. */
    RevertCheck revertCheck(Path workTree, String commit);

    /**
     * Makes a new commit that undoes {@code commit} (a commit id): {@code git revert --no-edit}, for a merge
     * commit with {@code -m 1} (the main line stays). With {@code commitNow == false} ({@code --no-commit}) the
     * undoing changes are only staged and the revert waits to be continued or aborted.
     *
     * @return the conflicts (the revert then waits for them) and files another program kept open
     * @throws GitCommandException if Git refuses (e.g. local changes in the way, see {@code RemoteFailures})
     */
    RevertResult revert(Path workTree, String commit, boolean merge, boolean commitNow);

    /** Whether {@code commit} (a commit id) can be copied to the checked-out branch now; see {@link #cherryPick}. */
    CherryPickCheck cherryPickCheck(Path workTree, String commit);

    /**
     * Copies the changes of {@code commit} (a commit id, not a merge) to the checked-out branch as a new commit
     * with the same author and message: {@code git cherry-pick}. With {@code commitNow == false}
     * ({@code --no-commit}) the changes are only staged and the cherry-pick waits to be continued or aborted.
     * When it fails for another reason than conflicts, everything is put back as it was.
     *
     * @throws GitCommandException if Git refuses (e.g. local changes in the way, see {@code RemoteFailures})
     * @throws GitException        if {@link #cherryPickCheck} does not say it is possible
     */
    CherryPickResult cherryPick(Path workTree, String commit, boolean commitNow);

    /**
     * The commits of {@code ref} (a branch) that are not in the checked-out branch, newest first, at most
     * {@code limit}, without merge commits; those whose changes the branch already has are marked
     * ({@code git cherry}).
     *
     * @throws GitException if {@code ref} is not a branch or commit
     */
    CherryPickCandidates cherryPickCandidates(Path workTree, String ref, int limit);

    /** The Git command {@link #cherryPick} runs for {@code commit}, as shown before it runs. */
    String cherryPickCommand(String commit, boolean commitNow);

    /**
     * Creates the local branch {@code name} at the current commit and, if {@code checkout}, switches
     * to it (local changes are kept). Check the name with {@code BranchNames} first.
     *
     * @throws GitCommandException if Git refuses (e.g. the branch exists or there is no commit yet)
     */
    default void createBranch(Path workTree, String name, boolean checkout) {
        createBranch(workTree, name, null, checkout);
    }

    /**
     * Creates the local branch {@code name} at {@code startCommit} (a commit id; {@code null}: the current
     * commit) and, if {@code checkout}, switches to it (local changes are kept when they do not clash).
     * Check the name with {@code BranchNames} first.
     *
     * @throws GitCommandException if Git refuses (e.g. the branch exists, or local changes are in the way)
     */
    void createBranch(Path workTree, String name, String startCommit, boolean checkout);

    /**
     * Renames the local branch {@code name} to {@code newName} ({@code git branch -m}); also works
     * for the checked-out branch and for a change of letter case only. Its upstream setting is kept;
     * the branch on the server is not renamed.
     *
     * @throws GitCommandException if Git refuses (e.g. a branch {@code newName} exists)
     */
    void renameBranch(Path workTree, String name, String newName);

    /**
     * Deletes the local branch {@code name} ({@code git branch -d}, or {@code -D} with {@code force}).
     * The checked-out branch cannot be deleted.
     *
     * @throws GitBranchNotMergedException if not forced and the branch has commits that are not merged
     * @throws GitCommandException         if Git refuses otherwise (e.g. it is checked out)
     */
    void deleteBranch(Path workTree, String name, boolean force);

    /**
     * Creates the annotated tag {@code name} with {@code message} on {@code commit}. Check the name
     * with {@code TagNames} first.
     *
     * @param commit  full or abbreviated commit id, or {@code null} for the current commit (HEAD)
     * @param message tag message; blank uses the tag name
     * @throws GitCommandException if Git refuses (e.g. the tag exists, no commit yet, no identity)
     */
    void createTag(Path workTree, String name, String commit, String message);

    /**
     * Deletes the local tag {@code name}; the tag on the server is not touched.
     *
     * @throws GitCommandException if Git refuses (e.g. no such tag)
     */
    void deleteTag(Path workTree, String name);

    /**
     * Renames the local tag {@code name} to {@code newName}. Git cannot rename a tag, so a copy is made
     * and the old tag deleted: an annotated tag keeps its commit, message, tagger and date (a GPG
     * signature cannot be copied and is dropped), a lightweight tag stays lightweight. A change of
     * letter case only works too. The tag on the server is not touched.
     *
     * @throws GitCommandException if Git refuses (e.g. a tag {@code newName} exists)
     */
    void renameTag(Path workTree, String name, String newName);

    /**
     * Brings the rename of a tag to the server of {@code remote}: pushes the local tag {@code newName}
     * (rename locally first) and, in the same atomic push, deletes {@code name} there if the server
     * has it. Nothing changes if a tag {@code newName} already exists on the server.
     *
     * @param credentials as for {@link #push}
     * @throws GitAuthenticationException if the remote needs (other) credentials
     * @throws GitCommandException        if the server refuses (exists, protected, no atomic push)
     */
    void renameRemoteTag(Path workTree, String remote, String name, String newName, Credentials credentials,
                         Consumer<String> progress);

    /**
     * The remote that tags are pushed to: the current branch's remote, else {@code origin} or the only
     * remote. Empty if the repository has none (or several and none is obvious).
     */
    Optional<String> defaultRemote(Path workTree);

    /** Whether the repository has at least one remote (a server to push to and pull from). */
    boolean hasRemote(Path workTree);

    /**
     * Pushes the tag {@code name} to {@code remote}.
     *
     * @param credentials as for {@link #push}
     * @return {@code false} if the server already had this tag, so nothing was sent
     * @throws GitAuthenticationException if the remote needs (other) credentials
     * @throws GitCommandException        if the server refuses (e.g. a different tag of that name exists)
     */
    boolean pushTag(Path workTree, String remote, String name, Credentials credentials, Consumer<String> progress);

    /**
     * Deletes the tag {@code name} on the server of {@code remote}; the local tag is not touched.
     *
     * @param credentials as for {@link #push}
     * @throws GitAuthenticationException if the remote needs (other) credentials
     * @throws GitCommandException        if the server refuses
     */
    void deleteRemoteTag(Path workTree, String remote, String name, Credentials credentials,
                         Consumer<String> progress);

    /**
     * Puts the local changes (staged and unstaged) aside as a new stash ({@code git stash push}); the
     * files go back to the state of HEAD. Ignored files are never stashed.
     *
     * @param message          what the stash holds; blank for Git's default ("WIP on branch: ...")
     * @param includeUntracked also stash new (untracked) files, which are then removed from disk
     * @return {@code false} if there was nothing to stash
     * @throws GitCommandException if Git refuses (e.g. no commit yet, unresolved conflicts)
     */
    boolean stash(Path workTree, String message, boolean includeUntracked);

    /**
     * Like {@link #stash}, but only the given files, new ones included; the other files stay as they are.
     * Git puts the whole index into the stash, so changes of other staged files would be in it too: call it
     * only when all staged files are among {@code changes}. Not for renames by letter case only.
     *
     * @return {@code false} if there was nothing to stash
     */
    boolean stashFiles(Path workTree, List<FileChange> changes, String message);

    /**
     * The files {@code stash} holds, compared with the commit it was made on; stashed new files are
     * {@link cz.wingit.core.status.ChangeType#ADDED}. Read by the stash's id, so the list may have changed since.
     *
     * @throws GitException if the repository or the stash cannot be read
     */
    List<CommitFile> stashContents(Path workTree, Stash stash);

    /**
     * A file of {@link #stashContents}: its version in the commit the stash was made on vs the stashed one.
     *
     * @throws GitException if the repository or the stash cannot be read
     */
    FileDiff stashFileDiff(Path workTree, Stash stash, CommitFile file);

    /**
     * Brings the changes of {@code stash} back into the working tree ({@code git stash apply}); with
     * {@code drop} the stash is deleted afterwards ({@code git stash pop}), but only if it applied
     * without conflicts. Conflicts stay in the files, to be resolved and staged.
     *
     * @param stash from {@link #refs}
     * @return repository-relative paths with conflicts; empty if the stash applied cleanly
     * @throws GitException        if the stash is no longer in the list at its index (list changed)
     * @throws GitCommandException if Git refuses (e.g. local changes or a new file would be overwritten)
     */
    List<String> applyStash(Path workTree, Stash stash, boolean drop);

    /**
     * Deletes {@code stash} ({@code git stash drop}); its changes are lost.
     *
     * @param stash from {@link #refs}
     * @throws GitException if the stash is no longer in the list at its index (list changed)
     */
    void dropStash(Path workTree, Stash stash);

    /**
     * Checks out the local branch {@code branch} ({@code git switch}). Fails, leaving everything
     * as it was, if local changes would be overwritten.
     *
     * @return files Git could not update because another program keeps them open
     *         ({@link LocalFailures#busyFiles}); they now look changed
     * @throws GitCommandException if Git refuses the switch; {@link LocalFailures} explains the usual reasons
     */
    List<String> switchBranch(Path workTree, String branch);

    /**
     * Creates the local branch {@code branch} tracking {@code remote/branch} and checks it out.
     *
     * @return as for {@link #switchBranch}
     * @throws GitCommandException if the branch already exists or Git refuses the switch
     * @throws GitException        before anything changes, if {@code remote} is no configured remote or has
     *                             no remote-tracking branch {@code branch}
     */
    List<String> switchToNewTrackingBranch(Path workTree, String remote, String branch);

    /**
     * Switches branches although local changes are in the way, as confirmed by the user: puts the
     * changes aside as a stash, switches, and applies the stash on the new branch (deleting it if that
     * worked without conflicts). If the switch fails, the changes are applied back where they were.
     * Errors of the single steps are not thrown but described by the result and its log.
     *
     * @param remote           {@code null} to check out the local branch {@code branch}; otherwise a local
     *                         branch {@code branch} tracking {@code remote/branch} is created (as by
     *                         {@link #switchToNewTrackingBranch})
     * @param includeUntracked also put new (untracked) files aside, e.g. when they block the switch
     * @param restore          bring the changes back on the new branch; if {@code false}, they stay in the
     *                         stash after a successful switch ({@code STASHED})
     * @throws GitException if the repository cannot be read or Git cannot be started, or (before anything
     *                      changes) if {@code remote/branch} is no branch of a configured remote
     */
    StashedSwitch switchBranchWithStash(Path workTree, String branch, String remote, boolean includeUntracked,
                                        boolean restore);

    /**
     * Predicts which local changes would not fit another branch, i.e. would end in conflicts if brought
     * back there after switching ({@link #switchBranchWithStash}). Tries the merge in Git's object database
     * only ({@code git stash create}, {@code git merge-tree}); the work tree, the index and the stashes stay
     * as they are.
     *
     * @param remote as for {@link #switchBranchWithStash}
     * @return the clashing changes (empty if all fit), or empty if it cannot be predicted (e.g. no commit
     *         yet, Git older than 2.40, {@link #untrustedCommandSettings} finds something)
     */
    Optional<List<SwitchClash>> predictSwitchClashes(Path workTree, String branch, String remote);

    /**
     * Takes back a {@linkplain #switchBranchWithStash switch with automatic stash} that ended in conflicts
     * ({@link StashedSwitch#canGoBack()}): discards the half-applied changes, removes the new files that
     * came from the stash, switches back to the previous branch and applies the stash there, where it was
     * made. Meant to be offered right after the switch: edits made in the meantime would be discarded.
     *
     * @return {@code NOT_SWITCHED} if the changes are back on the previous branch (the stash is gone),
     *         {@code NOT_SWITCHED_STASH_KEPT} if a step failed (the changes stay in the stash; see the log)
     * @throws IllegalArgumentException if {@code conflicted} cannot be taken back
     * @throws GitException if the stash is no longer the newest one or a new file from it was changed on
     *                      disk; nothing was changed then
     */
    StashedSwitch goBackFromStashedSwitch(Path workTree, StashedSwitch conflicted);

    /** Runs {@code git init} in an existing directory. */
    void init(Path dir);

    /**
     * Clones {@code url} into {@code target}. Progress lines from Git are passed to {@code progress}
     * (called on the worker thread). If the clone fails or is cancelled, a {@code target} directory
     * created by this call is removed again.
     *
     * @throws GitCancelledException if the calling thread is interrupted
     */
    void clone(String url, Path target, Consumer<String> progress);

    /**
     * Stages the working tree state of the given files (new, modified and deleted alike);
     * files without unstaged changes are skipped.
     *
     * @throws GitCommandException if Git refuses
     */
    void stage(Path workTree, List<FileChange> changes);

    /**
     * Removes the staged changes of the given files from the index; their working tree is not touched.
     * Works in a repository without commits too. Files without staged changes are skipped.
     *
     * @throws GitCommandException if Git refuses
     */
    void unstage(Path workTree, List<FileChange> changes);

    /**
     * Throws away all changes of the given files (staged and unstaged), so they are as in HEAD again:
     * modified and deleted files are restored, a staged rename is moved back. Cannot be undone. New files
     * ({@link #isNew}) have no version to go back to and are refused: Git has no copy of them.
     *
     * @throws IllegalArgumentException if {@code changes} holds a new file
     * @throws GitCommandException if Git refuses
     */
    void discard(Path workTree, List<FileChange> changes);

    /**
     * The file is not in HEAD: untracked, or only added to the index. {@link #discard} does not apply to it
     * (it would have to delete the file); Unstage or Delete do.
     */
    static boolean isNew(FileChange change) {
        return change.staged() == ChangeType.ADDED
                || (change.staged() == null && change.unstaged() == ChangeType.UNTRACKED);
    }

    /**
     * The commands {@link #discard} runs for {@code changes}, as the user would type them, to show before
     * asking; a long list of files is shortened ("… and 12 more files"). Runs nothing.
     */
    List<String> discardCommands(List<FileChange> changes);

    /**
     * Commits the given changed files with {@code message}. Their working tree state is staged first
     * (new, modified and deleted files alike); other staged changes are not committed. While a merge
     * (or cherry-pick, revert, ...) is in progress the whole index is committed, as Git allows no
     * partial commit then.
     *
     * @param changes files from {@link #status}, at least one
     * @throws GitCommandException if Git refuses the commit (e.g. no user identity configured)
     */
    default void commit(Path workTree, List<FileChange> changes, String message) {
        commit(workTree, changes, message, null);
    }

    /**
     * As {@link #commit(Path, List, String)}, but with the given author and committer date
     * (e.g. to record work done earlier), in the time zone of this computer.
     *
     * @param date commit date, or {@code null} for now
     */
    default void commit(Path workTree, List<FileChange> changes, String message, Instant date) {
        commit(workTree, changes, message, date, false);
    }

    /**
     * As {@link #commit(Path, List, String, Instant)}; with {@code amend} the given files and message replace
     * the last commit instead of making a new one (check with {@link #amendCheck} first). An amend may have
     * no files: then only the message (and date) change, other staged changes are not committed. Without
     * {@code date} an amended commit keeps its author date.
     *
     * @param changes files from {@link #status}; at least one unless {@code amend}
     */
    void commit(Path workTree, List<FileChange> changes, String message, Instant date, boolean amend);

    /**
     * Whether the last commit of the checked-out branch may be amended: it exists and no merge (or similar)
     * is in progress. A commit already on a remote-tracking branch can be amended too, but it is reported
     * as {@link AmendCheck.State#PUSHED}: the branch then needs a force push.
     *
     * @throws GitException if the repository cannot be read
     */
    AmendCheck amendCheck(Path workTree);

    /**
     * The commit date remembered for this repository by {@link #setSavedCommitDate} (in its local
     * Git config), to offer it again in the next commit; empty if none or unreadable.
     */
    Optional<Instant> savedCommitDate(Path workTree);

    /**
     * Remembers {@code date} for this repository (local Git config), or forgets it if {@code null}.
     *
     * @throws GitCommandException if Git cannot write the config
     */
    void setSavedCommitDate(Path workTree, Instant date);

    /**
     * The commit message the user wrote but did not commit yet (kept by {@link #setCommitDraft} in the
     * repository's Git directory); empty if none or unreadable.
     */
    Optional<String> commitDraft(Path workTree);

    /**
     * Keeps {@code message} as the commit message draft of this repository, or removes the draft if
     * {@code null} or blank.
     *
     * @throws GitException if the draft cannot be written
     */
    void setCommitDraft(Path workTree, String message);

    /**
     * Pushes the current branch to its upstream. A branch without upstream is pushed to
     * {@code origin} (or the only remote) under the same name and starts tracking it. Annotated tags
     * on the pushed commits that the server does not have yet go along ({@code --follow-tags}).
     *
     * @param credentials user name and password entered by the user for this attempt, or
     *                    {@code null} to use saved credentials only (Git Credential Manager, SSH agent);
     *                    the credential manager opens no window of its own, missing credentials end in
     *                    {@link GitAuthenticationException}
     * @param progress    receives Git progress lines (called on the worker thread)
     * @return {@code false} if there was nothing to push (the server already had everything)
     * @throws GitRemoteSetupException    if there is no remote (or no obvious one) or HEAD is detached
     * @throws GitAuthenticationException if the remote needs (other) credentials
     * @throws GitCommandException        if Git fails; {@link cz.wingit.core.remote.RemoteFailures} explains
     *                                    the usual reasons (e.g. the server has commits that are not here)
     * @throws GitCancelledException      if the calling thread is interrupted
     */
    boolean push(Path workTree, Credentials credentials, Consumer<String> progress);

    /**
     * Like {@link #push}, but replaces the branch on the server even if it has commits that are not
     * here (after a rebase or amend of commits pushed before). Safe variant only
     * ({@code --force-with-lease}): the server branch must still be where the last fetch saw it, so
     * commits someone pushed since then are never lost; otherwise Git refuses
     * ({@link cz.wingit.core.remote.RemoteFailures.Kind#FORCE_PUSH_STALE}).
     *
     * @return {@code false} if there was nothing to push
     * @throws GitRemoteSetupException    if there is no remote (or no obvious one) or HEAD is detached
     * @throws GitAuthenticationException if the remote needs (other) credentials
     * @throws GitCommandException        if Git fails
     * @throws GitCancelledException      if the calling thread is interrupted
     */
    boolean forcePush(Path workTree, Credentials credentials, Consumer<String> progress);

    /**
     * The command {@link #forcePush} runs, as the user would type it, to show before asking. Reads the
     * repository: call off the EDT.
     *
     * @throws GitRemoteSetupException if there is no remote (or no obvious one) or HEAD is detached
     */
    String forcePushCommand(Path workTree);

    /**
     * Like {@link #push}, for local branch {@code branch}, checked out or not: to its upstream (which
     * creates it again on the server if it was deleted there), or without one to a branch of the same name
     * on {@code origin} or the only remote, which then becomes its upstream.
     *
     * @return {@code false} if there was nothing to push
     * @throws GitRemoteSetupException    if there is no remote (or no obvious one)
     * @throws GitAuthenticationException if the remote needs (other) credentials
     * @throws GitCommandException        if Git fails
     * @throws GitCancelledException      if the calling thread is interrupted
     */
    boolean pushBranch(Path workTree, String branch, Credentials credentials, Consumer<String> progress);

    /**
     * Downloads new commits, branches and tags from the remote of the current branch (else
     * {@code origin} or the only remote; from all remotes if none of them is obvious) and forgets
     * remote branches deleted on the server. Local branches and files do not change.
     *
     * @param credentials as for {@link #push}
     * @throws GitRemoteSetupException    if the repository has no remote
     * @throws GitAuthenticationException if the remote needs (other) credentials
     * @throws GitCancelledException      if the calling thread is interrupted
     */
    void fetch(Path workTree, Credentials credentials, Consumer<String> progress);

    /**
     * Like {@link #fetch} but never asks anybody: only saved credentials are used, and where Git or SSH
     * would need an answer (sign-in window, password, SSH passphrase or unknown host key) it fails
     * instead. Does nothing for a repository without remotes, and nothing for one whose own settings
     * (its {@code .git/config} or hooks, e.g. {@code core.sshCommand}) would make Git run a program unless
     * the user trusts it ({@link #trustRepository}): such a repository may come from someone else, so Git
     * runs there only when the user asks.
     *
     * @return {@code true} if something was downloaded or removed (remote branches or tags changed)
     * @throws GitException          if the fetch failed (offline, not signed in, ...)
     * @throws GitCancelledException if the calling thread is interrupted
     */
    boolean fetchInBackground(Path workTree);

    /**
     * Pulls the upstream of the current branch into it (merge, or rebase if configured by
     * {@code pull.rebase}); no editor is opened for merge commits.
     *
     * @param credentials as for {@link #push}
     * @return {@code false} if there was nothing new to pull
     * @throws GitRemoteSetupException    if the branch has no upstream or HEAD is detached
     * @throws GitMergeConflictException  if the pull stopped with conflicts (the merge or rebase is in progress)
     * @throws GitAuthenticationException if the remote needs (other) credentials
     * @throws GitCommandException        if Git fails; {@link cz.wingit.core.remote.RemoteFailures} explains
     *                                    the usual reasons (e.g. local changes in the way)
     * @throws GitCancelledException      if the calling thread is interrupted
     */
    default boolean pull(Path workTree, Credentials credentials, Consumer<String> progress) {
        return pull(workTree, credentials, progress, null);
    }

    /**
     * {@link #pull(Path, Credentials, Consumer)} that merges or rebases as asked, whatever is configured.
     *
     * @param rebase {@code true}: put the local commits on top of the pulled ones ({@code --rebase});
     *               {@code false}: merge ({@code --no-rebase}); {@code null}: as configured
     *               ({@link #pullRebases}), merging if nothing is. A rebase puts uncommitted changes aside
     *               and brings them back ({@code --autostash}); if they clash with the pulled commits, they
     *               stay in the stash and the files show conflicts.
     */
    default boolean pull(Path workTree, Credentials credentials, Consumer<String> progress, Boolean rebase) {
        return pull(workTree, credentials, progress, rebase, false);
    }

    /**
     * {@link #pull(Path, Credentials, Consumer, Boolean)} that, if {@code allowUnrelated}, also merges a server
     * branch without any commit in common with the local one ({@code --allow-unrelated-histories}), e.g. one
     * created on the server with a README while the local repository was started on its own.
     */
    boolean pull(Path workTree, Credentials credentials, Consumer<String> progress, Boolean rebase,
                 boolean allowUnrelated);

    /**
     * Whether a pull of the current branch rebases: {@code branch.<name>.rebase}, else {@code pull.rebase}
     * (repository, global or system configuration); {@code false} if neither is set.
     */
    boolean pullRebases(Path workTree);

    /** {@code pull.rebase} of the global Git configuration; empty if not set. */
    Optional<Boolean> globalPullRebase();

    /**
     * {@link #globalPullRebase()} of the Git that works in {@code workTree}: for a work tree inside WSL (with
     * WSL Git on) the global configuration of that distribution. Only reads.
     */
    default Optional<Boolean> globalPullRebase(Path workTree) {
        return globalPullRebase();
    }

    /** Sets {@code pull.rebase} in the global Git configuration. */
    void setGlobalPullRebase(boolean rebase);

    /** {@code pull.rebase} of the repository's own configuration; empty if it does not set it. */
    Optional<Boolean> repositoryPullRebase(Path workTree);

    /** Sets {@code pull.rebase} for the repository only; empty removes it, so the global setting applies. */
    void setRepositoryPullRebase(Path workTree, Optional<Boolean> rebase);

    /**
     * The encoding of the repository's text files that are not UTF-8 ({@code gui.encoding} of its own
     * configuration, as written); empty if it does not set it, so the system's encoding applies.
     */
    Optional<String> repositoryEncoding(Path workTree);

    /** Sets {@code gui.encoding} for the repository only; empty removes it. */
    void setRepositoryEncoding(Path workTree, Optional<String> encoding);

    /**
     * {@link #pull} for when local changes are in the way: puts them aside as a stash
     * ({@link StashedPull#STASH_MESSAGE}), pulls and brings them back. If the pull fails before changing
     * anything (e.g. sign-in needed), the changes are brought back and the error is thrown.
     *
     * @param includeUntracked also put new (untracked) files aside, for when they are in the way
     * @throws GitAuthenticationException if the remote needs (other) credentials
     * @throws GitCancelledException      if the calling thread is interrupted
     */
    default StashedPull pullWithStash(Path workTree, Credentials credentials, Consumer<String> progress,
                                      boolean includeUntracked) {
        return pullWithStash(workTree, credentials, progress, includeUntracked, null);
    }

    /** {@link #pullWithStash(Path, Credentials, Consumer, boolean)} with {@code rebase} as for {@link #pull}. */
    StashedPull pullWithStash(Path workTree, Credentials credentials, Consumer<String> progress,
                              boolean includeUntracked, Boolean rebase);

    /**
     * Deletes branch {@code branch} on the server of {@code remote} ({@code git push --delete}); the
     * local remote-tracking branch goes away with it. Local branches are not touched.
     *
     * @param credentials as for {@link #push}
     * @throws GitAuthenticationException if the remote needs (other) credentials
     * @throws GitCommandException        if the server refuses (e.g. protected or unknown branch)
     */
    void deleteRemoteBranch(Path workTree, String remote, String branch, Credentials credentials,
                            Consumer<String> progress);

    /**
     * Renames branch {@code name} on the server of {@code remote} to {@code newName}: one atomic push
     * creates {@code newName} at the commit of {@code remote/name} as last fetched and deletes
     * {@code name}. Nothing changes if the server branch moved since the last fetch (its commits
     * would be lost) or {@code newName} already exists there. Local branches that tracked
     * {@code remote/name} track {@code remote/newName} afterwards; their own names are kept.
     *
     * @param credentials as for {@link #push}
     * @throws GitAuthenticationException if the remote needs (other) credentials
     * @throws GitCommandException        if the server refuses (moved, exists, protected, no atomic push)
     */
    void renameRemoteBranch(Path workTree, String remote, String name, String newName, Credentials credentials,
                            Consumer<String> progress);

    /**
     * Hands credentials that just worked to the configured Git credential helper (normally Git
     * Credential Manager) via {@code git credential approve}. WinGit itself stores no password; without
     * a helper nothing is saved.
     * <p>
     * The user name is also set as {@code credential.<scheme://host>.username} in the repository's
     * local config, so the helper later knows which saved account to use without asking (GCM cannot
     * choose between several saved accounts of one host on its own).
     */
    void storeCredentials(Path workTree, String url, Credentials credentials);

    /**
     * The user name and password (or token) the configured credential helper (normally Git Credential
     * Manager) holds for {@code url}, via {@code git credential fill}; empty if it holds none. Never asks:
     * no window of the helper, no prompt. The output of {@code git credential} is not shown in the command
     * log.
     *
     * @throws GitException if the repository's own settings name programs (e.g. a {@code credential.helper})
     *                      and the user does not trust it ({@link #untrustedCommandSettings})
     */
    Optional<Credentials> storedCredentials(Path workTree, String url);

    /**
     * Removes {@code stored} (as {@link #storedCredentials} returned it) for {@code url} from the credential
     * helper via {@code git credential reject}; Git asks again at the next sign-in.
     *
     * @throws GitException as {@link #storedCredentials}
     */
    void forgetCredentials(Path workTree, String url, Credentials stored);
}
