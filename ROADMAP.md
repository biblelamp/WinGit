# WinGit Roadmap

*Русская версия: [ROADMAP.ru.md](ROADMAP.ru.md)*

This roadmap compares WinGit with the feature set of established commercial
Git GUI clients and orders the work by priority. Priorities favor safety and
clarity for Git newcomers first, power-user features second.

## Current state

- Repositories: open, create, clone, remove from the list; open in Explorer (file manager)
  or in a terminal (Git Bash, Windows Terminal or PowerShell).
- Panes: files, branches, history with commit graph, diff. The window title shows the
  repository name and folder and the WinGit version.
- Working tree: stage / unstage / discard whole files, commit; renamed files are shown as
  renames (the old name in the tooltip). A long path in the Folder column (Files, the Commit
  window, the History window) loses its middle, not its end: files of the same name in
  different folders can be told apart, the whole path is in the tooltip (0.6.7). The Files
  list shows in its title how many files it lists (after the filter), an "i" icon explains
  what it contains, an empty list says "No changed files"; a file can be shown in Explorer
  or, if it holds text, opened in an editor (0.6.2; never run): WinGit's own (a window per
  file with syntax highlighting, line numbers, undo, search, a status line; the encoding,
  byte order mark and line endings are kept, also mixed ones) or a program chosen in
  Settings; new files can be ignored from the context menu (by name, extension or folder,
  added to `.gitignore`).
- Discard (0.6.4): only for changed files; new ones (untracked or only added to the index)
  among the selected are left out, and with only new files selected it is off: a new file
  has no version to go back to, so discarding it would delete it; Unstage or Delete are for
  that. On the toolbar Discard is set apart from Unstage; its confirmation defaults to No.
- Commit dialog: an unfinished message is kept as a draft per repository and offered
  again (cleared after the commit); the Git user (name and e-mail) of the commit is shown;
  a custom commit date can be set (remembered per repository).
- Diff: jump to the next / previous change (F7 / Shift+F7), a new file opens at its
  first change; a double-click on a file opens its diff in a separate maximized window;
  search in the diff (Ctrl+F, F3 / Shift+F3); changed words within a line are highlighted,
  a strip beside the diff marks all changes of the file; its context menu (copy, select all,
  find) follows the language of WinGit. Both sides scroll sideways together and keep their rows
  aligned; the text cursor is visible; the font and its size can be chosen in Settings.
  A file that is not UTF-8 is read in the encoding chosen in Repository Settings, or else in
  the system's one (0.6.3).
- History pane of the main window: a quick overview with the latest 50 commits, on purpose;
  below them a hint links to the history window with the whole history. A double-click on a
  commit opens the history window with that commit selected. A local branch and its remote
  branch on the same commit share one label; long branch names are shortened. Context menu
  of a commit: open it in the full history, new branch or tag from it, copy it to the
  current branch (cherry-pick), revert it, reset the branch to it, copy its id, short id or message. Here and in the history window a colored circle
  with the initials can stand next to the author's name, or the author's picture from GitHub or
  Gravatar (kept on disk); both are chosen in Settings and off by default (0.6.8).
- History window (the History toolbar button or a double-click on a commit): the whole history
  of the current branch, read in portions in the background, so even 100k+ commits show up
  at once; details, changed files and diff of the selected commit; a filter by message,
  author, hash, branch or tag, and one by path (0.6.2: the commits that changed a file or
  folder, typed or chosen with "…"; 0.7.1: a file is followed before it was renamed or moved,
  and File History in the menu of a file opens the window filtered by it); a double-click on a branch switches to it; the window
  remembers its size, position and pane sizes.
- Remote: fetch (manual and background), pull (merge or rebase, chosen in Settings or per
  repository; Remote → Pull with Rebase / with Merge does the other way once; a rebase puts
  uncommitted changes aside and brings them back itself, `--autostash`), push,
  credential prompt; remotes are listed
  with their address in the branches tree; commits not pulled yet are counted in the
  repository list and shown in the history. Commits to push are counted in the repository
  list and on the Push button ("Push ↑3", 0.6.7) against the branch's upstream, as `git status`
  counts them, so they also show right after merging a branch that is already on the server;
  the history marks the same commits.
- Untrusted repositories (0.6.3): programs a repository's own settings name (`filter`
  commands, `core.sshCommand`, fetch hooks, ...) are not run while WinGit reads it and it is
  not fetched in the background, until the user trusts it in a strip above the files; the
  choice is remembered until the repository is removed from the list or the trust is taken back
  in Repository Settings → Trust (0.6.4).
- Branches: create (the dialog shows the commit the branch starts from), rename and delete,
  also on the server; switch. A local branch shows the remote it tracks and the commits to
  push or pull; one whose branch was deleted on the server is marked, and Pull, Push and its
  context menu offer to push it again. Spaces in a pasted branch or tag name become "_".
- Switching with uncommitted changes in the way: WinGit stashes them, switches and brings them
  back; if that ends in a conflict, it can go back to the starting state. Every Git command
  it ran is shown with its output.
- Merge window: incoming commits and the number of changed files, a small picture of the
  history after the merge, conflicts predicted in advance (with their files), fast-forward
  or always a merge commit, a warning about uncommitted changes; abort merge.
- Conflicts: while a merge, rebase, cherry-pick or revert waits for the user, a strip above
  the Files list says what is in progress (with branch names) and how many files still have
  conflicts, with Finish Merge… / Continue and Abort. A file with conflicts is shown side by
  side, the target branch on the left and the incoming one on the right; above each conflict
  buttons keep one side or both (the file keeps its encoding and line endings; the last
  conflict resolved marks the file as resolved). For the whole file: take one side's version,
  mark as resolved, open in the text editor (WinGit's own or the chosen one, 0.6.2); a file
  deleted on one side can be kept or deleted.
- Tags: create, rename (also on the server), delete, push.
- Stash: save (optionally with new files) or only selected files (0.7.0), view its files and
  diff in a window of its own (0.7.0), apply, apply and delete, delete.
- File watcher with automatic refresh.
- Settings dialog (sections listed on the left, one page each): language, theme (system, light,
  dark, contrast dark; "system" follows the light or dark mode of the OS at start), the diff
  font, automatic fetch interval (or off),
  the Git program (git from PATH or a chosen git.exe, its version checked at once),
  on Windows the Git inside WSL for repositories stored in WSL (0.6.1),
  SSH private key, the global Git user (editable). Before the first commit without a Git user, WinGit asks
  for one and saves it globally.
- Repository Settings: the Git user for commits of the repository (editable), the origin
  URL (change, add or remove; removing asks first, 0.6.2) with a hint how WinGit signs in
  (SSH key, or user name and token), the sign-in saved for an HTTPS origin (show, copy or forget
  the password or token, 0.6.7), an own SSH key of the repository, the encoding of text
  files that are not UTF-8 (0.6.3: `gui.encoding`, used by the diff and the built-in editor;
  the diff is read again after OK).
- Clear explanations of SSH errors and failed sign-ins, with what to do.
- Clear push and pull errors with a one-click fix: the server has new commits (pull, then
  push again, or force push with `--force-with-lease` after a confirmation that lists the
  commits only on the server); local changes in the way of a pull (put aside, pull, bring back; a pull with
  rebase does this itself with `--autostash` and only asks about new files in the way); pull
  conflicts (abort the merge); a branch not on the server yet (push it); also a protected
  branch, a missing remote or URL, a detached HEAD, nothing to push or pull.
- No server at all (0.6.4): Commit & Push is off in the Commit dialog and its tooltip says why;
  Push, Pull and Fetch explain that the commits are kept on this computer and offer to enter
  the server address in the Repository Settings.
- Clear merge and switch errors: local changes in the way of a merge (put aside, merge, bring
  back); a missing Git user for a merge or pull commit (asked for, then the operation runs
  again); a pull of a server branch with unrelated history (join anyway after a confirmation);
  a branch open in another worktree, an unfinished merge or rebase, a branch that no longer
  exists; a lock file left by a crashed Git (deleted on request when no Git program runs);
  files another program keeps open (listed, updated once that program is closed).
- Revert (0.6.0): a new commit that undoes the selected one (for a merge commit what came in
  by the merge); optionally only staged, to look at first; conflicts stop it like a merge.
- Cherry-pick (0.7.0): copies a commit of another branch to the current one as a new commit
  with the same author and message. Branch → Cherry-Pick lists the commits of a chosen branch
  that the current one does not have (commits copied before are marked) with their files; the
  context menu of a commit in a history does the same for that commit; optionally only staged,
  to look at first; conflicts stop it like a merge. Merge commits are not copied. When the
  branch already has the changes, no commit is made.
- Reset (0.6.0): the checked-out branch to the selected commit, keeping the changes unstaged
  (mixed, the default) or staged (soft), or deleting them (hard: the uncommitted edits it would
  lose are listed and must be confirmed); says which commits leave the branch and warns when it
  is already on the server.
- Recover lost work (0.6.0, Repository → Recover Lost Work): what moved the branches (commits,
  amends, resets, rebases, switches, force pushes), read from the reflog; by default only the
  events that lost commits, each lost commit once. The commit before an event with its files and
  diff; create a branch at it, or move the current branch back to it (`reset --keep`, uncommitted
  changes kept).
- WSL repositories (0.6.1, Settings → Git, off by default; contributed by Jan Voňavka): for a
  repository opened as `\\wsl.localhost\<distro>\...` or `\\wsl$\...` the writes and network
  commands run with the Linux git of that distribution (`wsl.exe --exec git`): no "dubious
  ownership" errors, the distribution's own `~/.gitconfig`, SSH keys and credentials; Repository
  Settings show its user and pull mode; Open in Terminal opens a WSL shell.
- Git command log (0.6.1, Repository → Git Command Log): every `git` command WinGit ran in the
  session with its result, duration and output (passwords and tokens masked), filtered by
  repository or text; the last command is shown in the status bar, a click opens the log.
- Help menu: About window (WinGit, Java and Git versions, copy button), website, issue reporting,
  check for updates (also at start, if chosen in Settings).
- Start window (0.6.3): the app icon, name and version appear at once after a click on the
  app's icon, while the main window is being built.
- User interface in English, Russian and Czech.
- Distribution: GitHub Releases (Windows MSI and portable ZIP; Linux DEB, RPM and tar.gz),
  Microsoft Store, Chocolatey; packaging for other channels is prepared in `packaging/`.

Known gaps:

- Conflicts: a place can only be resolved with one side or both; editing the merged lines by
  hand needs an external editor, and the common base version (diff3) is not shown.
- Rebase is started only by a pull (onto the branch's upstream); rebasing onto another branch
  and interactive rebase are not started from WinGit (one that stopped with conflicts can still
  be continued or aborted). Cherry-pick copies one commit at a time.
- WSL repositories: changes made outside WinGit show up when its window gets focus, not at
  once (the file watcher cannot watch `\\wsl.localhost`); reads (JGit) still go over the file share.

## Phase 0 — Before the first beta build

Everything without which a newcomer gets stuck or loses work. Complete since 0.5.3.

1. ~~**Full history** — load commits incrementally, no 50-commit limit, virtualized
   rendering.~~ Done in the history window: commits are read in portions in the background
   and shown as they come. The main window keeps a short overview of the latest 50 commits
   with a link to the history window (no full loading there: it would duplicate the window).
2. ~~**Conflict handling** — list conflicted files; "use mine" / "use theirs" /
   "mark as resolved"; open in an external editor; a clear banner
   "merge in progress: resolve conflicts or abort".~~ Done (0.5.0): the banner above the
   Files list (merge, rebase, cherry-pick, revert: finish or continue, abort), a side-by-side
   conflict view with a choice per conflict (one side or both) and for the whole file. Before:
   the merge window predicts conflicts; a branch switch that ends in a conflict can go back;
   a merge or pull that stops with conflicts lists the files and offers to abort.
3. ~~**Stash** — save, apply, pop, drop.~~ Done.
4. ~~**Amend last commit** — message and files; warn if already pushed.~~ Done: a commit
   already pushed can be amended too, with a warning that the branch then needs a force push.
5. ~~**Human-readable errors** — map raw git stderr to plain explanations
   (e.g. "the remote branch has new commits, pull first").~~ Done: SSH errors and failed
   sign-ins; push and pull errors (push behind the server: pull, then push in one click;
   local changes in the way of a pull: put aside, pull, bring back; pull conflicts, branch
   not on the server yet, protected branch, nothing to push or pull); merge and switch
   errors (0.5.3: local changes in the way of a merge, a missing Git user, unrelated
   histories, a branch open in another worktree, an unfinished merge or rebase, a branch
   that no longer exists, a lock file left by a crashed Git, files kept open by another
   program).
6. ~~**Settings**~~ — ~~theme~~, ~~auto-fetch interval~~, ~~SSH key~~ done; the Git user
   is editable per repository (Repository Settings) and shown in the commit dialog;
   ~~editing the global user~~, ~~checking the user before the first commit~~,
   ~~git executable~~, ~~diff font~~, ~~contrast dark theme~~ done;
   ~~theme that follows the system~~ done (0.6.1).

## Phase 1 — Next releases: core client functionality

1. **Partial staging** — hunks and individual lines via `git apply --cached`.
2. **Commit actions in history** — ~~show files and diff of a commit~~ done (history
   window); ~~context menu: open in the history window, new branch from the commit, copy
   id / short id / message~~ done; ~~revert and reset (soft / mixed / hard) with explicit
   warnings~~ done (0.6.0, together with "recover lost work", Phase 2);
   ~~cherry-pick~~ done (0.7.0); later: checkout.
3. ~~**History search and filter** — by message, author, hash~~ done (also by branch or tag;
   by path in 0.6.2).
4. ~~**File history**~~ done (0.7.1: File History in the menu of a file, renames followed);
   left: blame.
5. **Compare** — two commits, two branches, branch vs. working tree.
6. **Remotes** — ~~change or add the origin URL~~ done (Repository Settings); ~~remove
   it~~ done (0.6.2); still to do: other remotes; push with branch and upstream choice;
   ~~`--force-with-lease` with confirmation~~ done (from the refused push).
7. **Convenience** — ~~add to `.gitignore` from the context menu~~, ~~open in file
   manager / terminal~~, ~~copy hash and message~~, ~~open a text file in a text editor (a
   built-in one, or a program chosen in Settings)~~ (0.6.2) done; still to do: external
   diff/merge tool.
8. ~~**Git command log**~~ — done (0.6.1): every `git` command WinGit runs (time, command
   without internal options, result, output; addresses with a password or token masked) in
   a Repository → Git Command Log window, the last one in the status bar (a click opens the log).
   Reads done by JGit run no command; the window says so. Dialogs where a choice is made show a
   dimmed "will run: …" line: ~~reset~~ done (0.6.1), ~~merge, force push, discard, remove
   remote~~ done (0.6.2); a pull asks nothing, so its command is only in the log; no tooltips on
   single buttons, so the commands are shown everywhere or nowhere.

## Phase 2 — Medium term

1. **Rebase** — regular and interactive (reorder, squash, reword). ~~Continue / abort a
   rebase that stopped with conflicts~~, ~~pull with rebase~~ (Settings, Repository Settings,
   Remote → Pull with Rebase) done.
2. **Built-in three-way merge editor** — the base version, the result editable in place
   (today: one side or both per conflict, or an external editor).
3. ~~**Reflog** presented as "recover lost work"~~ — done (0.6.0): force push, amend of a
   pushed commit and reset can make commits seem lost, so the way back came with them.
4. Submodules, Git LFS, worktrees.
5. Commit signing (GPG / SSH), visible hook output.
6. Repository groups, multiple open repositories (tabs), keyboard shortcuts.
7. ~~Localization (Russian, Czech)~~ done; auto-update (the Microsoft Store and
   Chocolatey already deliver updates; ~~an update check (Help → Check for Updates)~~ done;
   still to do: download and install the update from WinGit itself).
8. macOS (DMG) builds in CI (Linux DEB/RPM builds are done); publish the packages prepared
   in `packaging/` to their channels.

## Phase 3 — Long term

1. **Hosting integrations** — GitHub, GitLab, Bitbucket: pull requests,
   review comments, checks, issue links.
2. **Workflow support** — git-flow style feature / release / hotfix branches.
3. **Large repositories** — ~~100k+ commits~~ done for the history window; still to do:
   hundreds of thousands of files, partial clone.
4. Standalone log window — ~~whole repository~~ done (the history of the current branch);
   still to do: single file; directory compare.
5. Extensibility — custom commands, possibly a plugin API.
