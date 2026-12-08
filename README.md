# WinGit
Use Git easily and simply

<a href="https://apps.microsoft.com/detail/9n63b9trbd92"><picture><source media="(prefers-color-scheme: dark)" srcset="site/assets/store-badge-en-light.svg"><img src="site/assets/store-badge-en-dark.svg" height="46" alt="Get it from Microsoft Store"></picture></a>

**Website:** [wgit.cz](https://wgit.cz/) · **Other downloads:** [latest release](https://github.com/biblelamp/WinGit/releases/latest)

WinGit is a free, open-source desktop Git client written in Java (Swing).
It runs on Windows and Linux; macOS builds are planned. The user interface is available
in English, Russian and Czech, with a light and a dark theme, or one that follows the system.

The "Win" in WinGit stands for *window*: a windowed Git client, not a Windows-only one.

## Why WinGit?

For more than ten years I have worked with Git through a commercial desktop
client. It is a very convenient tool, but some things were always missing,
and I filled those gaps on the command line.

At some point I thought it would be good to have a similar client that is
open source: free to use, study, and change, with no license fees or usage
restrictions, so that anyone can add the features they need.

WinGit is that client. It already works for everyday tasks, and I use it
myself while it grows.

### What it can do

- **Repositories:** open, create, clone; a list of your repositories with the current branch
  and a mark for uncommitted changes; open a repository in Explorer or in a terminal.
- **Changes:** stage, unstage and discard whole files; a quick filter of the changed files;
  ignore new files (by name, extension or folder) without editing `.gitignore` by hand; open
  a text file from its context menu in WinGit's own text editor (syntax highlighting, search;
  the encoding and line endings of the file stay as they were) or in a program chosen in
  Settings, e.g. Notepad++ or VS Code.
- **Diff:** side-by-side view with syntax highlighting; changed words within a line are
  highlighted, a strip beside the diff marks every change of the file; jump between
  changes (F7 / Shift+F7) and search the text (Ctrl+F). A double-click on a file opens its
  diff in a separate, full-screen window.
- **Commit:** pick the files, write the message (an unfinished one is kept as a draft), set a
  date or a tag; amend the last commit (one already pushed too, with a warning that the branch
  then needs a force push).
- **Branches, tags and stash:** create, rename, delete, switch; merge and abort a merge;
  push tags; save and apply stashes. Before a merge, WinGit shows which commits come in,
  how the history will look and whether there will be conflicts.
  A local branch shows the remote it tracks and how many commits are to push or pull.
  When uncommitted changes block a switch to another branch, WinGit can stash them, switch and
  bring them back, and shows every Git command it ran; the same works for a merge.
  When Git refuses a merge or a switch, WinGit says why in plain words and offers the fix where
  there is one: enter the missing Git user, delete a lock file left by a crashed Git, update the
  files another program kept open; also a branch open in another worktree, an unfinished merge or
  rebase, a branch that no longer exists.
- **Conflicts:** while a merge (or a rebase, cherry-pick, revert) waits for you, a strip above the
  file list says what is in progress and how many files still have conflicts, with buttons to
  finish or abort it. A file with conflicts is shown side by side, one branch on each side;
  above each conflict you keep one side or both, or take one branch's version of the whole file.
- **Remote:** fetch (also automatically in the background, at an interval you choose), pull and
  push. A pull joins the commits with a merge or puts yours on top of the others (rebase), as
  you choose in Settings or per repository; Remote → Pull with Rebase does it once. With a
  rebase, Git puts your uncommitted changes aside and brings them back itself (`--autostash`).
  WinGit asks for a user name and password (or token) when the server needs them and never
  stores them itself (Git's credential helper can remember them). When a push or pull fails,
  WinGit says why in plain words and offers the fix: pull first and push again, replace the
  branch on the server (force push, after showing which commits would be removed), put local
  changes aside, pull and bring them back, or join a server branch with an unrelated history
  (e.g. a repository created on the server with a README).
- **History:** commit graph with branch and tag labels; the main window shows the latest 50
  commits, with a link to the whole history below them. The History button (or a double-click
  on a commit) opens the history window: the whole history of the current branch, shown at
  once even with 100k+ commits; the details, changed files and diff of each commit; a filter
  by message, author, commit id, branch or tag, and one by path (only the commits that changed
  a file or folder). A double-click on a branch there switches to it.
  From the context menu of a commit: revert it (a new commit that undoes it, safe also for
  pushed commits) or reset the branch to it (keep the changes unstaged or staged, or delete
  them; a hard reset first lists the uncommitted edits it would lose).
- **Recover lost work:** Repository → Recover Lost Work lists what moved your branches (resets,
  amends, rebases, force pushes, switches) and finds the commits that are on no branch any
  more; create a branch at one, or move the current branch back to it.
- **Git command log:** Repository → Git Command Log lists every Git command WinGit ran in the
  session, with its result, duration and output (passwords and tokens hidden); the status bar
  shows the last one. An error of a Git command offers to show it there, and Copy for Report
  copies the list for a bug report. The Merge and Reset dialogs and the confirmations of a
  force push and of discarding changes show the commands they will run.
- **Git user:** name and e-mail for commits, globally in Settings or per repository; before the
  first commit without them, WinGit asks for them.
- Changes made outside WinGit are picked up automatically; Help → Check for Updates tells
  whether a newer version is out.

### Status and plans

- **Status:** early but working; I use it every day. Version 0.6.3 no longer runs programs
  named in the own settings of a repository you have not trusted (e.g. the `filter` commands
  of a downloaded repository's `.git/config`) when it reads the repository; a strip above the
  files lets you trust it. It also fixes switching to a ref that belongs to no configured
  remote (e.g. `pr/7`), which left its files behind as changes.
  Version 0.6.2 adds a built-in text
  editor (or opens text files in a program you choose), a history filter by path, removing
  the remote "origin", the Git commands shown in the Merge dialog and in the force push and
  discard confirmations, and a safer hand-over of the password you enter to Git. Version 0.6.1
  shows every Git command WinGit runs, with its output, in a Git command log; it also adds a
  theme that follows the system and lets repositories stored in WSL use the Git of their Linux
  distribution (both contributed by Jan Voňavka). Version 0.6.0 undoes commits from the history (revert), resets
  a branch to any commit with clear warnings, and brings back commits lost after a reset, an
  amend, a rebase or a force push. Since 0.5.3 WinGit explains in plain words why a merge or a
  switch was refused and offers the fix; since 0.5.0 merge conflicts are resolved right in
  WinGit, side by side.
- **Next:** partial (hunk) staging, checkout and cherry-pick from the history, a built-in
  three-way merge editor. The full plan is in
  the [roadmap](ROADMAP.md) ([на русском](ROADMAP.ru.md)).

Want to help test WinGit or contribute? Open an issue. Feedback, bug reports,
and ideas are welcome.

## Install

- **Windows:** [Microsoft Store](https://apps.microsoft.com/detail/9n63b9trbd92) — the simplest way:
  no installer warnings, updates come automatically.
- **Windows, from the command line:** [Chocolatey](https://community.chocolatey.org/packages/wingit) —
  `choco install wingit` (as administrator); it also installs Git if needed.

Every [release](https://github.com/biblelamp/WinGit/releases/latest) also has:

- **Windows:** an MSI installer and a portable ZIP;
- **Linux:** DEB and RPM packages and a portable tar.gz.

WinGit brings its own Java runtime; it needs Git installed on the computer.

## License

WinGit is licensed under the [Apache License 2.0](LICENSE).
Third-party components and their licenses are listed in [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).

[![As seen on Open Source Alternatives](https://www.opensourcealternatives.to/badge-osa.svg)](https://www.opensourcealternatives.to)