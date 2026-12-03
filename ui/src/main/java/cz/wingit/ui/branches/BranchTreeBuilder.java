package cz.wingit.ui.branches;

import javax.swing.tree.DefaultMutableTreeNode;

import cz.wingit.core.refs.LocalBranch;
import cz.wingit.core.refs.RemoteBranches;
import cz.wingit.core.refs.RepositoryRefs;
import cz.wingit.core.refs.Stash;
import cz.wingit.ui.Messages;

/**
 * Builds the tree: Local (with a detached HEAD entry if any), one group per remote (with its URL),
 * Tags, Stashes. Groups show their item count.
 */
final class BranchTreeBuilder {

    static final String LOCAL = "local";
    /** Key prefix of local branch nodes, followed by the branch name. */
    static final String LOCAL_BRANCH_KEY = "branch:";
    static final String TAGS = "tags";
    /** Key prefix of tag nodes, followed by the tag name. */
    static final String TAG_KEY = "tag:";
    static final String STASHES = "stashes";
    /** Key prefix of stash nodes, followed by the stash index. */
    static final String STASH_KEY = "stash:";

    private BranchTreeBuilder() {
    }

    static DefaultMutableTreeNode build(RepositoryRefs refs) {
        DefaultMutableTreeNode root = new DefaultMutableTreeNode();

        int localCount = refs.localBranches().size() + (refs.detachedAt() != null ? 1 : 0);
        DefaultMutableTreeNode local = group(LOCAL, Messages.get("branches.local"), localCount);
        if (refs.detachedAt() != null) {
            local.add(leaf("detached", Messages.format("branches.detached", refs.detachedAt()), null, true, null));
        }
        for (LocalBranch branch : refs.localBranches()) {
            local.add(new DefaultMutableTreeNode(new BranchItem(LOCAL_BRANCH_KEY + branch.name(), branch.name(),
                    trackingDetail(branch), branch.current(),
                    branch.current() ? null : BranchItem.Target.local(branch.name()), trackingTooltip(branch),
                    branch.upstreamGone()), false));
        }
        root.add(local);

        // Remotes sit directly at the top level: usually there is just "origin", and an extra
        // "Remotes" level would only cost a click.
        for (RemoteBranches remote : refs.remotes()) {
            DefaultMutableTreeNode node = group("remote:" + remote.remote(), remote.remote(), remote.branches().size(),
                    remote.url());
            for (String branch : remote.branches()) {
                node.add(leaf("remote-branch:" + remote.remote() + "/" + branch, branch, null, false,
                        new BranchItem.Target(remote.remote(), branch)));
            }
            root.add(node);
        }

        DefaultMutableTreeNode tags = group(TAGS, Messages.get("branches.tags"), refs.tags().size());
        for (String tag : refs.tags()) {
            tags.add(leaf(TAG_KEY + tag, tag, tagDetail(refs.tagSubjects().get(tag)), false, null));
        }
        root.add(tags);

        DefaultMutableTreeNode stashes = group(STASHES, Messages.get("branches.stashes"), refs.stashes().size());
        for (Stash stash : refs.stashes()) {
            stashes.add(leaf(STASH_KEY + stash.index(), stash.ref(), stash.message(), false, null));
        }
        root.add(stashes);
        return root;
    }

    /** Commit subject shown after a tag name, like {@code - fix login}; {@code null} if unknown or blank. */
    static String tagDetail(String subject) {
        return subject == null || subject.isBlank() ? null : "- " + subject.strip();
    }

    /**
     * E.g. {@code \u2192 origin \u21912 \u21931}: just the remote when the branch has the same name there
     * (repeating it is noise), the full upstream otherwise; {@code null} without upstream.
     */
    static String trackingDetail(LocalBranch branch) {
        if (branch.upstream() == null) {
            return null;
        }
        String upstream = branch.upstream();
        String remote = upstream.endsWith("/" + branch.name())
                ? upstream.substring(0, upstream.length() - branch.name().length() - 1) : "";
        // "origin/fix/main" for "main" is another branch on the server, not "main" on remote "origin/fix"
        boolean sameName = !remote.isEmpty() && remote.indexOf('/') < 0;
        StringBuilder detail = new StringBuilder("\u2192 ").append(sameName ? remote : upstream);
        if (branch.ahead() > 0) {
            detail.append(" \u2191").append(branch.ahead());
        }
        if (branch.behind() > 0) {
            detail.append(" \u2193").append(branch.behind());
        }
        return detail.toString();
    }

    /**
     * E.g. {@code Tracks origin/main, 2 to push, 1 to pull}, or that the tracked branch was deleted on the
     * server; {@code null} without upstream.
     */
    static String trackingTooltip(LocalBranch branch) {
        if (branch.upstream() == null) {
            return null;
        }
        if (branch.upstreamGone()) {
            return Messages.format("branches.tracking.goneTooltip", branch.upstream());
        }
        StringBuilder tooltip = new StringBuilder(Messages.format("branches.tracking.tooltip", branch.upstream()));
        if (branch.ahead() > 0) {
            tooltip.append(Messages.format("branches.tracking.ahead", String.valueOf(branch.ahead())));
        }
        if (branch.behind() > 0) {
            tooltip.append(Messages.format("branches.tracking.behind", String.valueOf(branch.behind())));
        }
        return tooltip.toString();
    }

    private static DefaultMutableTreeNode group(String key, String name, int count) {
        return group(key, name, count, null);
    }

    /** @param detail dimmed text after the label (e.g. a remote's URL), or {@code null} */
    private static DefaultMutableTreeNode group(String key, String name, int count, String detail) {
        String label = Messages.format("branches.group", name, String.valueOf(count));
        return new DefaultMutableTreeNode(new BranchItem(key, label, detail, false, null));
    }

    private static DefaultMutableTreeNode leaf(String key, String label, String detail, boolean current,
                                               BranchItem.Target target) {
        return new DefaultMutableTreeNode(new BranchItem(key, label, detail, current, target), false);
    }
}
