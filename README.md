# WinGit
Use Git easily and simply

[![License: Apache-2.0](https://img.shields.io/github/license/biblelamp/WinGit)](LICENSE)
[![CI](https://github.com/biblelamp/WinGit/actions/workflows/ci.yml/badge.svg)](https://github.com/biblelamp/WinGit/actions/workflows/ci.yml)
[![Latest release](https://img.shields.io/github/v/release/biblelamp/WinGit)](https://github.com/biblelamp/WinGit/releases/latest)
[![As seen on Open Source Alternatives](https://www.opensourcealternatives.to/badge-osa.svg)](https://www.opensourcealternatives.to)

<a href="https://apps.microsoft.com/detail/9n63b9trbd92"><picture><source media="(prefers-color-scheme: dark)" srcset="site/assets/store-badge-en-light.svg"><img src="site/assets/store-badge-en-dark.svg" height="46" alt="Get it from Microsoft Store"></picture></a>

**Website:** [wgit.cz](https://wgit.cz/) · **Other downloads:** [latest release](https://github.com/biblelamp/WinGit/releases/latest)

<picture><source media="(prefers-color-scheme: dark)" srcset="site/assets/screenshot-dark.png"><img src="site/assets/screenshot.png" alt="WinGit main window: repositories, changed files, diff and commit graph" width="900"></picture>

WinGit is a free, open-source desktop Git client written in Java (Swing).
It runs on Windows and Linux; macOS builds are planned. The user interface is available
in English, Russian and Czech, with a light and a dark theme, or one that follows the system.

**Free forever · no accounts · no telemetry.** WinGit has no paid edition, needs no sign-up
and collects no data about you or your repositories.

The "Win" in WinGit stands for *window*: a windowed Git client, not a Windows-only one.

> **Status:** early but working; I use it every day for my own work. Windows and Linux builds
> are ready, macOS is planned. The Windows installer and ZIP are not code-signed yet, so Windows
> may warn before the first start (the Microsoft Store version does not). Next: partial (hunk)
> staging, checkout from the history, a built-in three-way merge editor; the full
> plan is in the [roadmap](ROADMAP.md) ([на русском](ROADMAP.ru.md)).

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
  push tags; save and apply stashes, also only the selected files, and look at the files and
  changes of a stash before applying it. Branch → Cherry-Pick copies one commit of another
  branch to the current one: it lists the commits the current branch does not have, with the
  files of each, and marks the ones copied before. Before a merge, WinGit shows which commits come in,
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
  The Push button shows how many commits it would send ("Push ↑3"), and the history marks
  them, also right after merging a branch that is already on the server.
  WinGit asks for a user name and password (or token) when the server needs them and never
  stores them itself (Git's credential helper can remember them); Repository Settings show the
  sign-in remembered for an HTTPS server and can forget it (e.g. an expired token). When a push or pull fails,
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
  Next to the author's name it can show a colored circle with the initials or the author's
  picture from GitHub or Gravatar; both are off until you turn them on in Settings.
  From the context menu of a commit: cherry-pick it to the current branch (commit right away or
  only prepare the changes), revert it (a new commit that undoes it, safe also for
  pushed commits) or reset the branch to it (keep the changes unstaged or staged, or delete
  them; a hard reset first lists the uncommitted edits it would lose).
- **Recover lost work:** Repository → Recover Lost Work lists what moved your branches (resets,
  amends, rebases, force pushes, switches) and finds the commits that are on no branch any
  more; create a branch at one, or move the current branch back to it.
- **Git command log:** Repository → Git Command Log lists every Git command WinGit ran in the
  session, with its result, duration and output (passwords and tokens hidden); the status bar
  shows the last one. An error of a Git command offers to show it there, and Copy for Report
  copies the list for a bug report. The Merge and Reset dialogs and the confirmations of a
  force push and of discarding changes show the commands they will run, with a button to copy
  them.
- **Untrusted repositories:** a repository from a downloaded archive can bring settings and hooks
  that make Git run programs. Until you trust it, WinGit does not run them while it reads the
  repository and does not fetch it in the background; a strip above the file list names them.
  Actions you start yourself (commit, pull, checkout) run them, like Git in a console.
- **Git user:** name and e-mail for commits, globally in Settings or per repository; before the
  first commit without them, WinGit asks for them.
- Changes made outside WinGit are picked up automatically; Help → Check for Updates tells
  whether a newer version is out.

## Install

- **Windows:** [Microsoft Store](https://apps.microsoft.com/detail/9n63b9trbd92) — the simplest way:
  no installer warnings, updates come automatically.
- **Windows, from the command line:** [winget](https://github.com/microsoft/winget-pkgs/tree/master/manifests/b/biblelamp/WinGit) — `winget install biblelamp.WinGit`,
  or [Chocolatey](https://community.chocolatey.org/packages/wingit) — `choco install wingit`
  (as administrator); both also install Git if needed.

Every [release](https://github.com/biblelamp/WinGit/releases/latest) also has:

- **Windows:** an MSI installer and a portable ZIP;
- **Linux:** DEB and RPM packages and a portable tar.gz.

WinGit brings its own Java runtime; it needs Git installed on the computer.

## Build from source

You need JDK 17 or newer, Maven and Git.

```
mvn -q verify                            # build and run the tests
mvn -q -pl app -am compile exec:java     # start WinGit
```

## Contributing

Want to help test WinGit or contribute? Open an [issue](https://github.com/biblelamp/WinGit/issues):
feedback, bug reports and ideas are welcome, and so are pull requests. Thanks to Jan Voňavka
for the theme that follows the system and for Git of the Linux distribution in WSL.

**Security:** please report a security problem privately by e-mail to
javageek@email.cz, not in a public issue.

## License

WinGit is licensed under the [Apache License 2.0](LICENSE).
Third-party components and their licenses are listed in [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).

## Author

Developed by **Sergey Iryupin** · javageek@email.cz · [wgit.cz](https://wgit.cz/)