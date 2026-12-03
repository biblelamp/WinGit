package cz.wingit.core.remote;

import java.io.IOException;
import java.util.Optional;
import java.util.Set;

import org.eclipse.jgit.lib.ConfigConstants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.lib.StoredConfig;

import cz.wingit.core.GitException;
import cz.wingit.core.GitRemoteSetupException;
import cz.wingit.core.GitRemoteSetupException.Problem;

/**
 * Where a branch (usually the current one) is pushed to or pulled from, read from the repository
 * configuration.
 *
 * @param branch    short name of the branch
 * @param remote    remote name, e.g. {@code origin}
 * @param remoteRef full name of the upstream branch on the remote (e.g. {@code refs/heads/main}),
 *                  or {@code null} if the branch has no upstream yet
 * @param url       URL Git talks to for this operation
 */
public record RemoteTarget(String branch, String remote, String remoteRef, String url) {

    private static final String DEFAULT_REMOTE = "origin";

    public RemoteTarget {
        checkName(remote);
    }

    /**
     * Refuses a remote name that {@code git} would read as an option: the name comes from the repository's
     * configuration, and {@code [remote "--upload-pack=..."]} would otherwise run a command.
     *
     * @return {@code remote}
     * @throws GitException if the name starts with {@code -}
     */
    public static String checkName(String remote) {
        if (remote != null && remote.startsWith("-")) {
            throw new GitException("Remote name '" + remote + "' is not allowed: it starts with '-'.");
        }
        return remote;
    }

    public boolean hasUpstream() {
        return remoteRef != null;
    }

    /**
     * Target for pushing the current branch: its upstream, or (without one) {@code origin} or the
     * only remote, to a branch of the same name.
     *
     * @throws GitException if HEAD is detached or no suitable remote exists
     */
    public static RemoteTarget forPush(Repository repository) {
        return resolve(repository, currentBranch(repository), true);
    }

    /**
     * Like {@link #forPush(Repository)}, for local branch {@code branch} (checked out or not).
     *
     * @throws GitException if no suitable remote exists
     */
    public static RemoteTarget forPush(Repository repository, String branch) {
        return resolve(repository, branch, true);
    }

    /**
     * Target for pulling into the current branch: its upstream.
     *
     * @throws GitException if HEAD is detached or the branch has no upstream
     */
    public static RemoteTarget forPull(Repository repository) {
        RemoteTarget target = resolve(repository, currentBranch(repository), false);
        if (!target.hasUpstream()) {
            throw new GitRemoteSetupException(Problem.NO_UPSTREAM, target.branch(), target.remote(),
                    "Branch '" + target.branch() + "' does not track a remote branch yet. "
                    + "Push it first to set its upstream.");
        }
        return target;
    }

    /**
     * URL Git pushes to for {@code remote} ({@code pushurl}, else {@code url}).
     *
     * @throws GitException if the remote has no URL
     */
    public static String pushUrl(Repository repository, String remote) {
        checkName(remote);
        StoredConfig config = repository.getConfig();
        String url = config.getString(ConfigConstants.CONFIG_REMOTE_SECTION, remote, "pushurl");
        if (url == null) {
            url = config.getString(ConfigConstants.CONFIG_REMOTE_SECTION, remote, ConfigConstants.CONFIG_KEY_URL);
        }
        if (url == null) {
            throw new GitRemoteSetupException(Problem.NO_URL, null, remote,
                    "Remote '" + remote + "' has no URL configured.");
        }
        return url;
    }

    /**
     * The remote tags are pushed to: the remote of the current branch's upstream, else {@code origin}
     * or the only remote. Empty if there is none (or several and none is obvious). Works with a
     * detached HEAD too.
     */
    public static Optional<String> defaultRemote(Repository repository) {
        StoredConfig config = repository.getConfig();
        Set<String> remotes = config.getSubsections(ConfigConstants.CONFIG_REMOTE_SECTION);
        try {
            String branch = repository.getBranch();
            if (branch != null && !ObjectId.isId(branch)) {
                String remote = config.getString(ConfigConstants.CONFIG_BRANCH_SECTION, branch,
                        ConfigConstants.CONFIG_KEY_REMOTE);
                if (remote != null && remotes.contains(remote)) {
                    return Optional.of(remote);
                }
            }
        } catch (IOException e) {
            // decide by the remotes alone
        }
        if (remotes.contains(DEFAULT_REMOTE)) {
            return Optional.of(DEFAULT_REMOTE);
        }
        return remotes.size() == 1 ? Optional.of(remotes.iterator().next()) : Optional.empty();
    }

    private static RemoteTarget resolve(Repository repository, String branch, boolean push) {
        StoredConfig config = repository.getConfig();
        String remote = config.getString(ConfigConstants.CONFIG_BRANCH_SECTION, branch,
                ConfigConstants.CONFIG_KEY_REMOTE);
        String merge = config.getString(ConfigConstants.CONFIG_BRANCH_SECTION, branch,
                ConfigConstants.CONFIG_KEY_MERGE);
        boolean upstream = remote != null && merge != null && !".".equals(remote);
        if (!upstream) {
            if (!push) {
                return new RemoteTarget(branch, remote, null, null);
            }
            remote = defaultRemote(config.getSubsections(ConfigConstants.CONFIG_REMOTE_SECTION));
            merge = null;
        }
        String url = push ? config.getString(ConfigConstants.CONFIG_REMOTE_SECTION, remote, "pushurl") : null;
        if (url == null) {
            url = config.getString(ConfigConstants.CONFIG_REMOTE_SECTION, remote, ConfigConstants.CONFIG_KEY_URL);
        }
        if (url == null) {
            throw new GitRemoteSetupException(Problem.NO_URL, branch, remote,
                    "Remote '" + remote + "' has no URL configured.");
        }
        return new RemoteTarget(branch, remote, merge, url);
    }

    private static String currentBranch(Repository repository) {
        String branch;
        try {
            branch = repository.getBranch();
        } catch (IOException e) {
            throw new GitException("Cannot read the current branch: " + e.getMessage(), e);
        }
        if (branch == null || ObjectId.isId(branch)) {
            throw new GitRemoteSetupException(Problem.DETACHED_HEAD, null, null,
                    "No branch is checked out (HEAD is detached).");
        }
        return branch;
    }

    private static String defaultRemote(Set<String> remotes) {
        if (remotes.contains(DEFAULT_REMOTE)) {
            return DEFAULT_REMOTE;
        }
        if (remotes.size() == 1) {
            return remotes.iterator().next();
        }
        if (remotes.isEmpty()) {
            throw new GitRemoteSetupException(Problem.NO_REMOTE, null, null,
                    "The repository has no remote to push to.");
        }
        throw new GitRemoteSetupException(Problem.SEVERAL_REMOTES, null, null,
                "The branch has no upstream and there are several remotes; "
                + "set the upstream with 'git push -u <remote> <branch>' first.");
    }
}
