# Microsoft Store listing texts

Copy each block into Partner Center → the product → Submission → Store listings → the language.
Limits: short description ≤ 1000 characters, description ≤ 10 000, each product feature ≤ 200,
up to 7 search terms (≤ 30 characters each, at most 21 words in total), screenshot caption ≤ 200.

Same in every language:

- Copyright and trademark info: `© 2026 WinGit Project. Licensed under Apache-2.0.`
- Website: `https://wgit.cz/`
- Support contact info: `https://github.com/biblelamp/WinGit/issues`
- Privacy policy URL (Properties): `https://wgit.cz/privacy/`

---

## English (en-us)

### Short description

Free, open-source desktop Git client: history graph, side-by-side diffs, staging, branches and merges in one window.

### Description

WinGit is a free, open-source desktop Git client. It shows everything you need for everyday work in one window: your repositories, changed files, the commit history graph and side-by-side diffs.

Commit, push, pull, branch and merge without the command line. Keep all your repositories in one list and see at a glance which ones have changes. WinGit fetches your remotes in the background, so new commits from your team show up on their own.

WinGit works with the Git you have installed and with your existing repositories, settings and credentials (Git Credential Manager, OpenSSH). It collects no data, needs no account and shows no ads.

The interface is available in English, Russian and Czech, with a light, dark or contrast dark theme, or one that follows Windows.

Requirements: Git for Windows must be installed (https://git-scm.com/download/win).

WinGit is an early but working version, developed in the open at https://github.com/biblelamp/WinGit. Bug reports, ideas and pull requests are welcome.

### What's new in this version

Version 0.7.1:
- File History in the menu of a changed file opens the history window with only the commits that changed the file, also before it was renamed or moved; in each commit the file is selected under the name it had then. The same item is in the menu of a commit's file in the history window, and the Path filter there follows renames too

Version 0.7.0:
- Cherry-pick (copying a commit) brings one commit of another branch to the current one, without merging the whole branch; the author and message stay the same. Branch → Cherry-Pick opens a window with the commits of the chosen branch that the current one does not have, and the files of each; commits copied before are marked. In the history, the menu of a commit has Cherry-Pick to Current Branch. The changes can also be only prepared, to look at them before the commit
- Stash Selected in the menu of changed files puts only the selected files aside, new ones included; the others stay as they are. If other files are staged, WinGit says so first, because Git would put their changes into the stash too
- A stash can be viewed before it is applied: double-click it in Branches → Stashes (or Show Stashed Changes) to see its files, new ones included, and what changed in each; Apply, Apply and Delete, and Delete are right there
- Fix: right after a merge, "Push ↑N" and the count in the repository list could stay missing for a while (until the window got focus again or the server was checked): a slower refresh of all repositories, begun before the merge, put back the old count. Now the newer count stays

Version 0.6.8:
- Security: stricter protection for repositories you have not trusted, such as ones from a downloaded archive: more of the settings and hooks that make Git run programs are recognised and kept from running on their own. Submodules of such a repository are not fetched in the background; Fetch works as before. Updating is recommended
- The history can show a small colored circle with the author's initials next to the name; each author keeps the same color. Turn it on in Settings → Appearance ("Show a circle with the initials next to the name"; off by default). With "Load pictures from the internet" turned on as well, the author's picture from GitHub or Gravatar takes its place, if there is one; GitHub then gets the account number or name from a noreply address, and Gravatar the hash of any other e-mail address
- The Git command a dialog will run (Discard, Merge, Reset and others) stands out: the Git logo and "Will run:" over the command on a code plate. A button copies the command; a long one wraps, so the dialog no longer grows past the screen
- Fix: after the screen changed (another resolution or scaling, or a monitor disconnected, e.g. a laptop taken home from its dock), the WinGit window could stay drawn at its old size: only its top left part was painted and the rest stayed empty. The window is now laid out again for the new screen when you come back to it

Version 0.6.7:
- Repository Settings show the sign-in saved for an HTTPS server: the user name and the password or token, hidden until you click Show. Copy puts it on the clipboard without showing it; Forget removes it from the credential store (e.g. an expired token), and Git asks for it again at the next Fetch, Pull or Push. Never read for a repository you have not trusted. In the sign-in window, an eye in the password field shows the typed or pasted password or token
- Fix: for a repository whose folder was deleted from disk, Repository Settings, Open in Explorer and Open in Terminal are off (in the context menu of the repository list and in the Repository menu); Remove from List stays. The folder is checked again when the context menu opens
- Fix: a long path in the Folder column of a file list (Files, the Commit window, the History window) loses its middle, not its end, so files of the same name in different folders can be told apart; the tooltip shows the whole path
- Push shows what it would send: "Push ↑3" when the current branch has commits that are not on the server yet, and its tooltip names the branch. The repository list counts the same commits, also right after merging a branch that is already on the server (e.g. main into release), and the history marks them; before, neither showed them there

Version 0.6.6:
- Fix: after the computer woke from sleep, WinGit could seem to hang for up to 10 minutes: the Pull, Push or Fetch window stayed open with a progress bar that did not move although Git had finished, and the panes could stay at "Reading…". The background fetch no longer uses a Swing timer, which kept the app from waking up after sleep

Version 0.6.5:
- A file renamed or moved in the working copy is one "Renamed" row in Files right away, as soon as WinGit recognises it (the same content, or a name that differs only in letter case), not a deleted file plus a new one. Stage, Commit and Discard handle both names together; Discard gives the file its old name back
- Fix: renaming a file by letter case only (e.g. notes.txt to Notes.txt, or заметки.txt to Заметки.txt) can be committed: the commit has the new name only. Before, such a commit could get the file under both names, or fail, and Discard failed with "File exists"
- About 40% smaller download (the portable ZIP for Windows is 33 MB instead of 57 MB): the Java runtime that comes with WinGit now holds only the parts the app uses, without debugging data, and with language data only for English, Russian and Czech

Version 0.6.4:
- Fix: Discard can no longer delete new files. A file that is not in the last commit yet (untracked, or only added to the index) has no version to go back to, so Discard leaves it out: it applies only to the changed files among the selected ones and is off when only new files are selected; Unstage takes it out of the index, Delete removes it. In a new repository with all files staged, Discard used to delete them from disk
- Discard is set apart from Unstage on the toolbar, and No is the default button of its confirmation. In every confirmation of an action after which work cannot be brought back (Discard, deleting a stash or an unmerged branch, a hard reset, aborting a merge, deleting without the Recycle Bin), the warning about what is lost is in bold red
- Without a server (remote): Commit & Push is off in the Commit dialog and says why; Push, Pull and Fetch explain that the commits are kept on this computer and offer to enter the server address in the repository settings
- Repository Settings → Trust: a repository you trusted can stop being trusted (Stop Trusting); WinGit then again reads it without running the programs its own settings name and shows the strip above the files

Version 0.6.3:
- Security: when the own settings of a repository (its .git/config) name programs for Git to run, such as filter commands a downloaded repository could bring along, WinGit no longer runs them while it reads the repository and does not fetch it in the background. A strip above the files names these settings; "Trust This Repository" lets them run again, and WinGit remembers the choice
- Fix: a ref under remote branches that belongs to no configured remote (e.g. pr/7, left when a pull request is fetched by hand) is no longer listed; switching to it put its files into the working copy as changes on the current branch. WinGit also checks the remote before it switches to a remote branch
- Start window: right after a click on its icon WinGit shows a small window with its name and version, so it is clear at once that the app is starting
- Encoding of text files: Repository Settings → Text files → Encoding chooses how files that are not UTF-8 are read (e.g. windows-1251 for older Russian texts); the diff and the built-in editor use it, and the diff is shown again at once after OK. Without a choice WinGit reads such files in the system's encoding instead of as UTF-8

Version 0.6.2:
- Built-in text editor: "Open in Editor" in the menu of a file and for files with conflicts opens a WinGit window with syntax highlighting, line numbers, search and undo; the encoding and line endings of the file stay as they were. Another program (e.g. Notepad++ or VS Code) can be chosen in Settings → Editor; files are never run
- Security: the password you enter in WinGit's sign-in window now goes to Git through WinGit itself, no longer through a batch script (.cmd) that Windows would parse
- History window: a Path field shows only the commits that changed a file or folder; type it or choose it with "…"
- Repository Settings: the remote "origin" can be removed (after a confirmation that says what stays)
- The Merge dialog and the confirmations of a force push and of discarding changes show the Git commands they will run

Version 0.6.1:
- Git Command Log (Repository menu): every Git command WinGit ran, with its result and output (passwords hidden); the status bar shows the last one
- An error of a Git command can show it in the log; Copy for Report copies the list for a bug report
- The Reset dialog shows the Git command it will run
- New theme "System": WinGit is light or dark like Windows (Settings → Appearance)
- Repositories stored in WSL (\\wsl.localhost\...) can use the Git of their Linux distribution: faster, and no "dubious ownership" errors (Settings → Git, off by default)
- Open in Terminal opens a WSL shell for a repository stored in WSL
- Thanks to Jan Voňavka, who contributed both features

Version 0.6.0:
- Undo a commit from the history (Revert Commit): a new commit undoes it, so this is safe also for commits already pushed
- Reset a branch to an older commit: keep your changes in the files or staged, or delete them; WinGit first says which commits leave the branch and lists the edits a hard reset would lose
- Recover Lost Work (Repository menu): commits lost after a reset, an amend, a rebase or a force push can be found and brought back, as a new branch or by moving the branch back
- Plain explanation when an uncommitted change is in the way of moving a branch; nothing is changed then

Version 0.5.3:
- Merge with uncommitted changes in the way: WinGit offers to put them aside, merge and bring them back
- Merge or pull without a Git user: WinGit asks for your name and e-mail once and then finishes the job
- Pull of a server branch with no commit in common with yours (e.g. a repository created on the server with a README): explained, with a button to join both anyway
- Switching branches: plain explanations when the branch is open in another working folder, a merge or rebase is not finished, or the branch no longer exists
- A lock file left behind by a crashed Git (index.lock): explained, and WinGit offers to delete it when no Git program is running
- Files kept open by another program (an editor, Excel): WinGit lists the files it could not update and updates them once that program is closed

Version 0.5.2:
- Force push: when the server refuses a push after you changed commits that were already pushed (rebase, amend), you can replace the branch on the server; WinGit first lists the commits that will be removed, and never removes commits you have not seen yet
- Amend last commit: now also for a commit already pushed, with a warning that the branch then needs a force push
- Branch deleted on the server: the branch list shows its name in colour and marks it "deleted on the server"; instead of a cryptic error, Pull and Push explain it and offer to push the branch again, also from the branch context menu
- Settings: an option to check for a new version at start; WinGit then tells you only when a new version is out
- Security: the automatic fetch skips a repository whose own settings would make Git run a program (for example a repository downloaded as an archive); Fetch still works when you click it
- Security: "Open in Editor" for a file with conflicts no longer runs programs and scripts (.cmd, .exe, shortcuts, ...); such a file is shown in Explorer instead
- Security: a remote whose name looks like a Git option is refused, and the sign-in for HTTPS remotes no longer passes the server address through a batch script

Version 0.5.1:
- Diff: both sides scroll sideways together, and their rows stay aligned even when only one side has long lines
- Diff: the text cursor is now visible, so you see where a keyboard selection starts
- New Contrast Dark theme: near-black background and brighter text, easier on the eyes during long work (Settings → Appearance)
- Diff: added, removed and changed lines stand out more clearly in both dark themes
- Diff: choose the font and its size for the compared text (Settings → Diff Font); a sample shows the result, and the change applies at once
- Settings window: sections listed on the left, so each topic has its own page

Version 0.5.0:
- Conflicts: while a merge, rebase, cherry-pick or revert waits for you, a strip above the Files list says what is in progress and how many files still have conflicts, with buttons to finish or abort it
- A file with conflicts is shown side by side, one branch on the left and the other on the right; above each conflict choose what to keep: one side or both
- For the whole file: take one branch's version, mark it as resolved, or open it in an editor; a file deleted on one side can be kept or deleted
- Search in a diff: the previous / next match arrows are enabled only when there is something to search for
- Help menu: "Check for Updates…" tells whether a newer WinGit is out and opens its release page
- Pull with rebase: choose in Settings (or for one repository) whether a pull joins the commits with a merge or puts yours on top of the others; Remote → "Pull with Rebase" does it once
- With rebase, Git itself puts your uncommitted changes aside and brings them back (--autostash), so a pull with nothing new no longer asks about them

Version 0.4.3:
- The history in the main window shows the latest 50 commits; below them a link opens the history window with the whole history
- The Files list shows its file count in the title; the "?" next to it explains the list
- An empty Files list now says "No changed files"
- Clear push and pull errors with a one-click fix: pull and push again when the server has new commits; set local changes aside, pull and bring them back
- Pull conflicts, a branch that is not on the server yet, a protected branch and "nothing to push or pull" are explained in plain words
- The global Git user (name and e-mail) can be changed in Settings; before the first commit without it, WinGit asks for it
- A repository can be opened in Explorer or in a terminal (Git Bash, Windows Terminal or PowerShell); a file can be shown in Explorer
- New files can be ignored from the Files list: its file name, all files with its extension or its folder is added to .gitignore
- The diff context menu is now in WinGit's language, not the system language
- Settings: choose which Git program WinGit runs (by default git from PATH); its version is shown and checked at once
- Improved design of the Settings window
- Commit context menu: open in the history window, create a branch, copy the id or message

Version 0.4.2:
- Switching to another branch when your uncommitted changes are in the way: WinGit offers to stash them, switch and bring them back
- After such a switch you see every Git command WinGit ran and its output
- The new branch window shows the commit the branch starts from
- Pasted text in a branch or tag name gets "_" instead of spaces, so a task title can be pasted as it is
- SSH key: choose the private key for SSH remotes in Settings, or a separate key for one repository
- New Repository Settings window: the Git user for commits (now editable), the address of origin and the SSH key
- When you edit the address you see how WinGit will sign in: with the SSH key or with a user name and token
- Clear explanations of SSH errors (changed or unknown server key, missing or rejected key) with what to do

Version 0.4.1:
- New merge window: before merging you see which commits come in and how many files change
- A small picture shows how the history will look after the merge
- WinGit checks in advance whether the merge will cause conflicts, and in which files
- Choose whether to move the branch forward when possible or always make a merge commit
- A warning when you have uncommitted changes before a merge
- Branch list: a local branch shows the remote it tracks (for example "→ origin") and the commits to push or pull; the full name is in the tooltip

Version 0.4.0:
- New history window: the whole history of the current branch with the graph. Open it with the History button or by double-clicking a commit
- Select a commit to see its author, date, parents and full message, the changed files and the diff of each file
- Filter commits by message, author, commit id, branch or tag
- Even a very long history opens quickly: the newest commits show up at once, older ones are read in the background
- Double-click a branch in the history window to switch to it
- The history window remembers its size, position and pane sizes
- New icon for the History button

Version 0.3.7:
- Amend the last commit (when it is not pushed yet)
- An unfinished commit message is kept as a draft
- The commit dialog shows the Git user (name and e-mail) of the new commit
- Diff: search (Ctrl+F), changed words highlighted, a strip with all changes of the file
- Double-click a file to open its diff in a separate window
- Settings: interval of the automatic fetch, or turn it off
- Fixed: in Russian and Czech, removing a repository from the list did not open the confirmation dialog

Version 0.3.6:
- Interface in English, Russian or Czech
- Light or dark theme
- New Settings window: language, theme and the global Git user (name and e-mail)
- Diff: jump to the previous or next change (Shift+F7 / F7) with a change counter
- First release in the Microsoft Store

Version 0.3.5:
- Stash: put your changes aside (optionally with new files), apply, apply and delete, or delete a stash
- Small fixes

Version 0.3.4:
- Help menu with the About window (versions of WinGit, Java and Git, with a button to copy them), the website and issue reporting
- The commit date you set is remembered for the repository
- Builds for Linux (DEB, RPM and a portable archive)

Version 0.3.3:
- Fetch: get new commits from the server without changing your files
- The repository list and the history show commits on the server that are not pulled yet

Version 0.3.2:
- Remotes are listed directly in the branches tree, with their address
- Security fix: updated JGit (CVE-2025-4949)

Version 0.3.1:
- Rename tags, also on the server
- Renamed files are shown as renamed, with the old name in the tooltip
- The window title shows the repository name and folder and the WinGit version

Version 0.3.0:
- First public version: repositories (open, create, clone), files, branches, history graph and side-by-side diff
- Stage, unstage and discard; commit, push and pull
- Create, rename, delete, switch and merge branches; tags

### Product features

- Commit history graph with branches, merges and tags
- History window that opens even 100,000+ commits at once, with a filter by message, author, id, branch or tag
- Side-by-side diff with syntax highlighting
- Stage, unstage or discard files before you commit
- Commit, push, pull and fetch without the command line
- Failed push or pull explained in plain words, with a one-click fix
- Create, rename, delete and merge branches
- Before a merge, see the incoming commits, the history after it and any conflicts in advance
- Switch branches with uncommitted changes: WinGit stashes them, switches and brings them back
- Undo a commit (revert), reset a branch with clear warnings and bring back lost commits
- See every Git command WinGit runs, with its output, in the Git command log
- Clone repositories, manage tags and stashes
- All your repositories in one list, the changed ones stand out
- Background fetch shows new commits from your remotes
- English, Russian and Czech; light, dark and contrast dark theme
- Free and open source (Apache-2.0), no account, no telemetry

### Search terms

```
git
git client
git gui
version control
source control
repository
diff
```

### Screenshot captions (in screenshot order)

1. Repositories, files, the commit history graph and the diff in one window
2. Write the commit message and choose the files to commit
3. Dark theme

---

## Русский (ru-ru)

### Краткое описание

Бесплатный Git-клиент с открытым исходным кодом: граф истории, сравнение версий бок о бок, индекс, ветки и слияния в одном окне.

### Описание

WinGit — бесплатный настольный Git-клиент с открытым исходным кодом. Всё, что нужно для повседневной работы, собрано в одном окне: ваши репозитории, изменённые файлы, граф истории коммитов и сравнение версий бок о бок.

Делайте commit, push и pull, создавайте ветки и выполняйте слияния без командной строки. Все репозитории хранятся в одном списке, а те, в которых есть изменения, сразу видны. WinGit в фоне получает изменения из удалённых репозиториев, поэтому новые коммиты коллег появляются сами.

WinGit работает с установленным у вас Git, с вашими репозиториями, настройками и учётными данными (Git Credential Manager, OpenSSH). Программа не собирает данные, не требует учётной записи и не показывает рекламу.

Интерфейс доступен на русском, английском и чешском языках, со светлой, тёмной или контрастной тёмной темой либо с темой, как в Windows.

Требования: должен быть установлен Git для Windows (https://git-scm.com/download/win).

WinGit — ранняя, но уже рабочая версия; разработка ведётся открыто на https://github.com/biblelamp/WinGit. Мы будем рады сообщениям об ошибках, идеям и pull request.

### Что нового в этой версии

Версия 0.7.1:
- «История файла» в меню изменённого файла открывает окно истории только с коммитами, которые меняли этот файл, в том числе до его переименования или перемещения; в каждом коммите файл выделен под тем именем, которое у него тогда было. Этот же пункт есть в меню файла коммита в окне истории, а фильтр «Путь» там тоже учитывает переименования

Версия 0.7.0:
- Cherry-pick (копирование коммита) переносит один коммит из другой ветки в текущую, не сливая всю ветку; автор и сообщение остаются прежними. «Ветка → Cherry-pick» открывает окно с коммитами выбранной ветки, которых нет в текущей, и файлами каждого; уже скопированные отмечены. В истории в меню коммита есть «Cherry-pick в текущую ветку». Можно только подготовить изменения и посмотреть их до коммита
- «Отложить выбранные…» в меню изменённых файлов откладывает только выбранные файлы, в том числе новые; остальные остаются как есть. Если в индексе есть другие файлы, WinGit сначала предупредит: Git отложил бы и их правки
- Отложенное можно посмотреть, не применяя: двойной щелчок по записи в «Ветки → Отложенные» (или «Показать отложенное») показывает её файлы, в том числе новые, и что изменилось в каждом; там же кнопки «Применить», «Применить и удалить» и «Удалить»
- Исправлено: сразу после слияния «Отправить ↑N» и счётчик в списке репозиториев могли какое-то время не показываться (пока окно снова не получало фокус или не проверялся сервер): более медленное обновление всех репозиториев, начатое до слияния, возвращало старое число. Теперь остаётся новое

Версия 0.6.8:
- Безопасность: усилена защита от репозиториев, которым вы не доверяете, например из скачанного архива: WinGit распознаёт больше настроек и хуков, из-за которых Git запускает программы, и не даёт им запускаться самим. Подмодули такого репозитория не загружаются в фоне; Fetch работает как раньше. Рекомендуем обновиться
- В истории рядом с именем автора можно показывать цветной кружок с его инициалами; цвет у каждого автора всегда один и тот же. Включается в Настройки → Внешний вид («Показывать рядом с именем кружок с инициалами»; по умолчанию выключено). Если включить ещё и «Загружать картинки из интернета», вместо инициалов появится картинка автора с GitHub или Gravatar, когда она есть; GitHub тогда получает номер или имя аккаунта из адреса noreply, а Gravatar — хеш любой другой почты
- Команда Git, которую выполнит окно («Откатить», слияние, reset и другие), стала заметнее: логотип Git и «Будет выполнено:» над командой на плашке. Кнопка копирует команду; длинная команда переносится, и окно больше не растягивается за край экрана
- Исправлено: после смены экрана (другое разрешение или масштаб, отключённый монитор, например у ноутбука, унесённого домой от док-станции) окно WinGit могло остаться нарисованным в старом размере: прорисовывалась только его левая верхняя часть, а остальное оставалось пустым. Теперь окно заново раскладывается под новый экран, как только вы к нему возвращаетесь

Версия 0.6.7:
- В настройках репозитория виден вход, сохранённый для HTTPS-сервера: логин и пароль или токен, скрытый, пока не нажать «Показать». «Копировать» кладёт его в буфер обмена, не показывая; «Забыть» удаляет его из хранилища учётных данных (например, просроченный токен), и Git спросит его снова при следующем «Получить», «Забрать» или «Отправить». Для репозитория без доверия не читается. В окне входа значок-глаз в поле пароля показывает введённый или вставленный пароль или токен
- Исправление: для репозитория, папка которого удалена с диска, пункты «Настройки репозитория», «Открыть в проводнике» и «Открыть в терминале» недоступны (в контекстном меню списка репозиториев и в меню «Репозиторий»); «Убрать из списка» остаётся. Папка проверяется заново при открытии контекстного меню
- Исправление: длинный путь в колонке «Папка» списков файлов («Файлы», окно коммита, окно истории) сокращается в середине, а не в конце, поэтому файлы с одинаковым именем в разных папках различимы; подсказка показывает путь целиком
- Кнопка «Отправить» показывает, что она отправит: «Отправить ↑3», когда у текущей ветки есть коммиты, которых ещё нет на сервере, а подсказка называет ветку. Список репозиториев считает те же коммиты, в том числе сразу после слияния ветки, которая уже есть на сервере (например, main в release), а история их выделяет; раньше там не было ни того, ни другого

Версия 0.6.6:
- Исправление: после выхода компьютера из спящего режима WinGit мог казаться зависшим на срок до 10 минут: окно «Забрать», «Отправить» или «Получить» оставалось открытым с остановившейся полосой прогресса, хотя Git уже закончил, а панели могли оставаться в состоянии «Чтение…». Фоновое получение изменений больше не использует таймер Swing, из-за которого приложение не «просыпалось» после сна

Версия 0.6.5:
- Файл, переименованный или перемещённый в рабочей копии, сразу показывается в «Файлах» одной строкой «Переименован», как только WinGit его узнаёт (то же содержимое или имя, отличающееся только регистром букв), а не удалённым файлом и новым. «В индекс», «Коммит» и «Откатить» действуют на оба имени вместе; «Откатить» возвращает файлу старое имя
- Исправление: переименование файла только сменой регистра букв (например, notes.txt в Notes.txt или заметки.txt в Заметки.txt) можно закоммитить: в коммит попадает только новое имя. Раньше такой коммит мог получить файл под обоими именами или не пройти, а «Откатить» выдавало ошибку «File exists»
- Установщик стал меньше примерно на 40% (портативный ZIP для Windows — 33 МБ вместо 57 МБ): встроенная в WinGit среда Java теперь содержит только те части, которыми пользуется приложение, без отладочных данных и с языковыми данными только для английского, русского и чешского

Версия 0.6.4:
- Исправление: «Откатить» (раньше «Отменить») больше не может удалить новые файлы. У файла, которого ещё нет в последнем коммите (нового или только добавленного в индекс), нет версии, к которой можно вернуться, поэтому «Откатить» его пропускает: кнопка действует только на изменённые файлы среди выбранных и неактивна, если выбраны одни новые; убрать его из индекса можно кнопкой «Из индекса», удалить — кнопкой «Удалить». Раньше в новом репозитории, где все файлы добавлены в индекс, эта кнопка удаляла их с диска
- Кнопка «Откатить» на панели отделена от «Из индекса», а в её подтверждении по умолчанию выбрана кнопка «Нет». Во всех подтверждениях действий, после которых работу не вернуть (откат, удаление stash или не слитой ветки, сброс ветки в режиме hard, прерывание слияния, удаление без корзины), предупреждение о потере выделено жирным красным
- Без сервера (remote): в окне коммита кнопка «Коммит и push» неактивна и объясняет почему; «Отправить», «Забрать» и «Получить» объясняют, что коммиты сохранены на этом компьютере, и предлагают указать адрес сервера в настройках репозитория
- Настройки репозитория → Доверие: доверие к репозиторию можно снять (кнопка «Не доверять»); тогда WinGit снова читает его без запуска программ из его собственных настроек и показывает полосу над файлами

Версия 0.6.3:
- Безопасность: если в собственных настройках репозитория (.git/config) указаны программы для Git, например команды фильтров, которые может принести скачанный репозиторий, WinGit больше не запускает их при чтении репозитория и не загружает его изменения в фоне. Полоса над файлами показывает эти настройки; кнопка «Доверять репозиторию» снова разрешает их, и WinGit запоминает выбор
- Исправление: ссылка среди удалённых веток, которая не принадлежит ни одному настроенному удалённому репозиторию (например, pr/7, оставшаяся после ручной загрузки pull request), больше не показывается; переключение на неё переносило её файлы в рабочую копию как изменения текущей ветки. Перед переключением на удалённую ветку WinGit теперь также проверяет удалённый репозиторий
- Заставка: сразу после щелчка по значку WinGit показывает небольшое окно с названием и версией, чтобы было видно, что приложение уже запускается
- Кодировка текстовых файлов: «Настройки репозитория → Текстовые файлы → Кодировка» задаёт, как читать файлы не в UTF-8 (например, windows-1251 для старых русских текстов); её учитывают сравнение изменений и встроенный редактор, а после OK сравнение сразу показывается заново. Без выбора WinGit читает такие файлы в системной кодировке, а не как UTF-8

Версия 0.6.2:
- Встроенный текстовый редактор: «Открыть в редакторе» в меню файла и у файлов с конфликтами открывает окно WinGit с подсветкой синтаксиса, номерами строк, поиском и отменой; кодировка и концы строк файла остаются прежними. В «Настройки → Редактор» можно выбрать другую программу (например, Notepad++ или VS Code); файлы никогда не запускаются
- Безопасность: пароль из окна входа WinGit теперь передаётся Git самим WinGit, а не через пакетный файл (.cmd), который разбирает Windows
- Окно истории: поле «Путь» оставляет только коммиты, изменявшие файл или папку; путь можно ввести или выбрать кнопкой «…»
- Настройки репозитория: удалённый репозиторий «origin» можно удалить (после подтверждения, где сказано, что останется)
- Окно слияния и подтверждения force push и отмены изменений показывают команды Git, которые будут выполнены

Версия 0.6.1:
- Журнал команд Git (меню «Репозиторий»): каждая команда Git, которую выполнил WinGit, с результатом и выводом (пароли скрыты); последняя видна в строке состояния
- Из окна ошибки команды Git можно открыть её в журнале; «Копировать для отчёта» копирует список для сообщения об ошибке
- Окно сброса ветки показывает команду Git, которая будет выполнена
- Новая тема «Как в системе»: WinGit светлый или тёмный, как Windows (Настройки → Внешний вид)
- Репозитории, хранящиеся в WSL (\\wsl.localhost\...), могут работать через Git своего дистрибутива Linux: быстрее и без ошибок «dubious ownership» (Настройки → Git, по умолчанию выключено)
- «Открыть в терминале» для репозитория в WSL открывает оболочку WSL
- Спасибо Яну Воньявке (Jan Voňavka), который предложил обе функции

Версия 0.6.0:
- Отмена коммита прямо из истории (revert): новый коммит отменяет выбранный, поэтому так можно отменять и уже отправленные коммиты
- Сброс ветки на более старый коммит: изменения остаются в файлах или подготовленными либо удаляются; WinGit заранее показывает, какие коммиты уйдут из ветки, и перечисляет правки, которые пропадут при hard reset
- «Вернуть потерянное» (меню «Репозиторий»): коммиты, потерянные после reset, исправления коммита, rebase или force push, можно найти и вернуть — новой веткой или вернув ветку на место
- Понятное объяснение, если перемещению ветки мешает незакоммиченное изменение; тогда ничего не меняется

Версия 0.5.3:
- Слиянию мешают незакоммиченные изменения: WinGit предлагает отложить их, выполнить слияние и вернуть обратно
- Слияние или pull без пользователя Git: WinGit один раз спрашивает имя и почту и доводит дело до конца
- Pull ветки с сервера, у которой нет общих коммитов с вашей (например, репозиторий создан на сервере с README): понятное объяснение и кнопка, чтобы всё равно объединить
- Переключение веток: понятные объяснения, если ветка открыта в другой рабочей папке, не завершено слияние или rebase или ветки больше нет
- Файл блокировки, оставшийся после сбоя Git (index.lock): понятное объяснение, и WinGit предлагает удалить его, если ни одна программа Git не работает
- Файлы, открытые в другой программе (редактор, Excel): WinGit показывает, какие файлы не удалось обновить, и обновляет их, когда программа закрыта

Версия 0.5.2:
- Принудительная отправка (force push): если сервер не принял push после того, как вы изменили уже отправленные коммиты (rebase, amend), ветку на сервере можно заменить; WinGit сначала показывает коммиты, которые будут удалены, и никогда не удаляет коммиты, которых вы ещё не видели
- Исправление последнего коммита (amend): теперь и для уже отправленного коммита, с предупреждением, что ветку потом нужно отправить принудительно
- Ветка, удалённая на сервере: в списке веток её имя выделено цветом и помечено «удалена на сервере»; вместо непонятной ошибки Pull и Push объясняют, что случилось, и предлагают отправить ветку заново; то же есть в контекстном меню ветки
- Настройки: можно включить проверку новой версии при запуске; WinGit сообщит, только если вышла новая версия
- Безопасность: автоматический fetch пропускает репозиторий, собственные настройки которого заставили бы Git запустить программу (например, репозиторий, скачанный архивом); по кнопке Fetch всё работает как прежде
- Безопасность: «Открыть в редакторе» для файла с конфликтами больше не запускает программы и скрипты (.cmd, .exe, ярлыки и т.п.); такой файл показывается в Проводнике
- Безопасность: remote с именем, похожим на параметр Git, отклоняется, а вход для HTTPS-репозиториев больше не передаёт адрес сервера через пакетный скрипт

Версия 0.5.1:
- Сравнение: обе стороны прокручиваются по горизонтали вместе, и строки остаются на одном уровне, даже когда длинные строки только с одной стороны
- Сравнение: теперь виден текстовый курсор, поэтому понятно, откуда начинается выделение с клавиатуры
- Новая тема «Контрастная тёмная»: почти чёрный фон и более яркий текст, глаза меньше устают при долгой работе (Настройки → Внешний вид)
- Сравнение: добавленные, удалённые и изменённые строки заметнее в обеих тёмных темах
- Сравнение: можно выбрать шрифт и его размер для сравниваемого текста (Настройки → Шрифт Diff); образец сразу показывает результат, изменение применяется без перезапуска
- Окно настроек: разделы перечислены слева, у каждой темы своя страница

Версия 0.5.0:
- Конфликты: пока слияние, rebase, cherry-pick или revert ждёт вас, полоса над списком «Файлы» показывает, что идёт и сколько файлов ещё с конфликтами, и даёт кнопки, чтобы завершить или прервать
- Файл с конфликтами показан в две колонки: слева версия одной ветки, справа другой; над каждым конфликтом выберите, что оставить: одну сторону или обе
- Для всего файла: взять версию одной из веток, отметить как решённый или открыть в редакторе; файл, удалённый в одной из веток, можно оставить или удалить
- Поиск в сравнении: стрелки «предыдущее / следующее совпадение» активны, только когда введён текст для поиска
- Меню «Справка»: «Проверить обновления…» сообщает, вышла ли новая версия WinGit, и открывает страницу релиза
- Pull с rebase: в Настройках (или для одного репозитория) выберите, объединять ли коммиты при pull слиянием или ставить ваши поверх чужих; «Сервер → Забрать с rebase» делает это разово
- При rebase Git сам откладывает незакоммиченные изменения и возвращает их обратно (--autostash), поэтому pull, когда на сервере нет ничего нового, больше о них не спрашивает

Версия 0.4.3:
- История в главном окне показывает последние 50 коммитов; ссылка под ними открывает окно со всей историей
- Список «Файлы» показывает в заголовке число файлов; значок «?» рядом объясняет, что в нём
- Пустой список «Файлы» теперь пишет «Нет изменённых файлов»
- Понятные ошибки push и pull с исправлением в одну кнопку: забрать новые коммиты с сервера и отправить снова; отложить локальные изменения, сделать pull и вернуть их
- Конфликты при pull, ветка, которой ещё нет на сервере, защищённая ветка и «нечего отправлять или забирать» объясняются простыми словами
- Глобального пользователя Git (имя и e-mail) можно изменить в Настройках; если он не задан, WinGit спросит его перед первым коммитом
- Репозиторий можно открыть в проводнике или в терминале (Git Bash, Windows Terminal или PowerShell), а файл — показать в проводнике
- Новые файлы можно игнорировать прямо из списка «Файлы»: в .gitignore добавляется имя файла, все файлы с его расширением или его папка
- Контекстное меню сравнения теперь на языке WinGit, а не системы
- Настройки: выбор программы Git, которую запускает WinGit (по умолчанию git из PATH); её версия показывается и проверяется сразу
- Улучшен дизайн окна настроек
- Контекстное меню коммита: открыть в окне истории, создать ветку, скопировать id или сообщение

Версия 0.4.2:
- Переход на другую ветку, когда мешают незакоммиченные изменения: WinGit предложит отложить их, переключиться и вернуть изменения обратно
- После такого перехода видны все команды Git, которые выполнил WinGit, и их вывод
- Окно новой ветки показывает коммит, от которого она создаётся
- Во вставленном имени ветки или тега пробелы заменяются на «_», так что название задачи можно вставить как есть
- SSH-ключ: выбор приватного ключа для SSH-адресов в настройках или отдельного ключа для одного репозитория
- Новое окно «Настройки репозитория»: пользователь Git для коммитов (теперь его можно изменить), адрес origin и SSH-ключ
- При вводе адреса видно, как WinGit будет входить: по SSH-ключу или по логину и токену
- Понятные объяснения SSH-ошибок (сменился или неизвестен ключ сервера, ключ не найден или отклонён) с подсказкой, что делать

Версия 0.4.1:
- Новое окно слияния: до слияния видно, какие коммиты придут и сколько файлов изменится
- Небольшая схема показывает, как будет выглядеть история после слияния
- WinGit заранее проверяет, будут ли конфликты, и в каких файлах
- Можно выбрать: сдвигать ветку вперёд, когда это возможно, или всегда создавать коммит слияния
- Предупреждение о незакоммиченных изменениях перед слиянием
- Список веток: у локальной ветки виден отслеживаемый удалённый репозиторий (например, «→ origin») и коммиты к отправке или получению; полное имя — в подсказке

Версия 0.4.0:
- Новое окно истории: вся история текущей ветки с графом. Открывается кнопкой «История» или двойным щелчком по коммиту
- Для выбранного коммита видны автор, дата, родители и полное сообщение, изменённые файлы и сравнение каждого файла
- Фильтр коммитов по сообщению, автору, id коммита, ветке или тегу
- Даже очень длинная история открывается быстро: новые коммиты видны сразу, старые дочитываются в фоне
- Двойной щелчок по ветке в окне истории переключает на неё
- Окно истории запоминает свой размер, положение и размеры панелей
- Новая иконка кнопки «История»

Версия 0.3.7:
- Исправление последнего коммита (amend), пока он не отправлен на сервер
- Недописанное сообщение коммита сохраняется как черновик
- В окне коммита видно, от чьего имени (имя и e-mail Git) он будет создан
- Сравнение версий: поиск (Ctrl+F), подсветка изменённых слов, полоса со всеми изменениями файла
- Двойной щелчок по файлу открывает сравнение в отдельном окне
- Настройки: интервал автоматического fetch или его отключение
- Исправлено: на русском и чешском языках не открывался диалог удаления репозитория из списка

Версия 0.3.6:
- Интерфейс на английском, русском или чешском
- Светлая или тёмная тема
- Новое окно «Настройки»: язык, тема и общий пользователь Git (имя и e-mail)
- Сравнение: переход к предыдущему или следующему изменению (Shift+F7 / F7) со счётчиком изменений
- Первый выпуск в Microsoft Store

Версия 0.3.5:
- Stash: отложить изменения (при желании вместе с новыми файлами), применить, применить и удалить или удалить stash
- Небольшие исправления

Версия 0.3.4:
- Меню «Справка» с окном «О программе» (версии WinGit, Java и Git и кнопка, чтобы их скопировать), сайтом и сообщением об ошибке
- Заданная дата коммита запоминается для репозитория
- Сборки для Linux (DEB, RPM и переносной архив)

Версия 0.3.3:
- Fetch: получить новые коммиты с сервера, не меняя ваши файлы
- В списке репозиториев и в истории видны коммиты на сервере, которые ещё не забраны через Pull

Версия 0.3.2:
- Удалённые репозитории показаны прямо в дереве веток, вместе с адресом
- Исправление безопасности: обновлён JGit (CVE-2025-4949)

Версия 0.3.1:
- Переименование тегов, в том числе на сервере
- Переименованные файлы показываются как переименованные, старое имя — в подсказке
- В заголовке окна видны имя и папка репозитория и версия WinGit

Версия 0.3.0:
- Первая публичная версия: репозитории (открыть, создать, клонировать), файлы, ветки, граф истории и сравнение в две колонки
- Индекс (добавить, убрать, отменить изменения); commit, push и pull
- Создание, переименование, удаление, переключение и слияние веток; теги

### Функции продукта

- Граф истории коммитов с ветками, слияниями и тегами
- Окно истории сразу открывает даже 100 000+ коммитов, с фильтром по сообщению, автору, id, ветке или тегу
- Сравнение версий бок о бок с подсветкой синтаксиса
- Добавление файлов в индекс, удаление из индекса и отмена изменений перед коммитом
- Commit, push, pull и fetch без командной строки
- Неудачный push или pull объясняется простыми словами, с исправлением в одну кнопку
- Создание, переименование, удаление и слияние веток
- Перед слиянием видно входящие коммиты, историю после него и возможные конфликты
- Переключение веток с незакоммиченными изменениями: WinGit отложит их, переключится и вернёт
- Отмена коммита (revert), сброс ветки с понятными предупреждениями и возврат потерянных коммитов
- Каждая команда Git, которую выполняет WinGit, видна вместе с выводом в журнале команд
- Клонирование репозиториев, работа с тегами и stash
- Все репозитории в одном списке, изменённые сразу видны
- Фоновый fetch показывает новые коммиты из удалённых репозиториев
- Русский, английский и чешский языки; светлая, тёмная и контрастная тёмная тема
- Бесплатно и с открытым кодом (Apache-2.0), без учётной записи и телеметрии

### Условия поиска

```
git
git клиент
git gui
контроль версий
система контроля версий
репозиторий
diff
```

### Подписи к снимкам экрана

1. Репозитории, файлы, граф истории коммитов и сравнение версий в одном окне
2. Создание коммита и выбор файлов для коммита
3. Тёмная тема

---

## Čeština (cs-cz)

### Krátký popis

Bezplatný Git klient s otevřeným zdrojovým kódem: graf historie, porovnání verzí vedle sebe, staging, větve a slučování v jednom okně.

### Popis

WinGit je bezplatný desktopový Git klient s otevřeným zdrojovým kódem. Vše, co potřebujete pro každodenní práci, najdete v jednom okně: své repozitáře, změněné soubory, graf historie commitů a porovnání verzí vedle sebe.

Provádějte commit, push a pull, vytvářejte větve a slučujte je bez příkazového řádku. Všechny repozitáře máte v jednom seznamu a ty se změnami jsou hned vidět. WinGit na pozadí stahuje změny ze vzdálených repozitářů, takže nové commity kolegů se objeví samy.

WinGit pracuje s vaším nainstalovaným Gitem, s vašimi repozitáři, nastavením a přihlašovacími údaji (Git Credential Manager, OpenSSH). Neshromažďuje žádná data, nevyžaduje účet a nezobrazuje reklamy.

Rozhraní je k dispozici v češtině, angličtině a ruštině, se světlým, tmavým nebo kontrastním tmavým motivem, nebo s motivem podle Windows.

Požadavky: musí být nainstalován Git pro Windows (https://git-scm.com/download/win).

WinGit je raná, ale funkční verze, vyvíjená otevřeně na https://github.com/biblelamp/WinGit. Hlášení chyb, nápady i pull requesty jsou vítány.

### Co je nového v této verzi

Verze 0.7.1:
- Historie souboru v nabídce změněného souboru otevře okno historie jen s commity, které soubor změnily, i před jeho přejmenováním nebo přesunem; v každém commitu je soubor vybraný pod jménem, které tehdy měl. Stejná položka je v nabídce souboru commitu v okně historie a filtr Cesta tam přejmenování také sleduje

Verze 0.7.0:
- Cherry-pick (kopírování commitu) přenese jeden commit z jiné větve do aktuální, bez sloučení celé větve; autor a zpráva zůstanou stejné. Větev → Cherry-pick otevře okno s commity vybrané větve, které v aktuální nejsou, a soubory každého z nich; už zkopírované jsou označené. V historii má nabídka commitu položku „Cherry-pick do aktuální větve“. Změny lze také jen připravit a před commitem si je prohlédnout
- „Odložit vybrané…“ v nabídce změněných souborů odloží jen vybrané soubory, i nové; ostatní zůstanou, jak jsou. Jsou-li ve stage jiné soubory, WinGit na to nejdřív upozorní: Git by odložil i jejich změny
- Odložené změny lze prohlédnout bez použití: dvojklik na záznam ve Větve → Odložené změny (nebo „Zobrazit odložené“) ukáže jeho soubory, i nové, a co se v každém změnilo; hned tam jsou tlačítka Použít, Použít a smazat a Smazat
- Oprava: hned po sloučení se „Odeslat ↑N“ a počet v seznamu repozitářů mohly chvíli neukazovat (dokud okno znovu nezískalo fokus nebo se nezkontroloval server): pomalejší obnovení všech repozitářů, začaté před sloučením, vrátilo starý počet. Teď zůstane nový

Verze 0.6.8:
- Zabezpečení: přísnější ochrana před repozitáři, kterým nedůvěřujete, například ze staženého archivu: WinGit rozpozná více nastavení a hooků, kvůli kterým Git spouští programy, a nenechá je spouštět samovolně. Submoduly takového repozitáře se nestahují na pozadí; Fetch funguje jako dřív. Doporučujeme aktualizovat
- Historie může vedle jména autora zobrazovat barevný kroužek s jeho iniciálami; každý autor má stále stejnou barvu. Zapíná se v Nastavení → Vzhled („Zobrazovat vedle jména kroužek s iniciálami“; ve výchozím stavu vypnuto). Když zapnete i „Načítat obrázky z internetu“, nahradí ho obrázek autora z GitHubu nebo Gravataru, pokud existuje; GitHub pak dostane číslo nebo jméno účtu z adresy noreply a Gravatar hash každé jiné e-mailové adresy
- Příkaz Gitu, který okno spustí (Zahodit, sloučení, reset a další), je lépe vidět: logo Gitu a „Spustí se:“ nad příkazem na podložce. Tlačítko příkaz zkopíruje; dlouhý příkaz se zalomí, takže okno už nepřeroste přes okraj obrazovky
- Oprava: po změně obrazovky (jiné rozlišení nebo měřítko, odpojený monitor, např. u notebooku odneseného domů z dokovací stanice) mohlo okno WinGit zůstat vykreslené ve staré velikosti: vykreslila se jen jeho levá horní část a zbytek zůstal prázdný. Okno se teď pro novou obrazovku znovu rozvrhne, jakmile se k němu vrátíte

Verze 0.6.7:
- Nastavení repozitáře ukazují přihlášení uložené pro HTTPS server: jméno a heslo nebo token, skryté, dokud nekliknete na Zobrazit. Kopírovat ho vloží do schránky, aniž by se ukázal; Zapomenout ho odstraní z úložiště přihlašovacích údajů (např. prošlý token) a Git se na něj znovu zeptá při příštím Načíst, Stáhnout nebo Odeslat. U repozitáře, kterému nedůvěřujete, se nečte. V okně přihlášení ukáže ikona oka v poli hesla zadané nebo vložené heslo či token
- Oprava: u repozitáře, jehož složka byla smazána z disku, jsou Nastavení repozitáře, Otevřít v Průzkumníkovi a Otevřít v terminálu vypnuté (v kontextové nabídce seznamu repozitářů i v nabídce Repozitář); Odebrat ze seznamu zůstává. Složka se znovu ověří při otevření kontextové nabídky
- Oprava: dlouhá cesta ve sloupci Složka seznamů souborů (Soubory, okno commitu, okno historie) se zkracuje uprostřed, ne na konci, takže soubory stejného jména v různých složkách jdou rozlišit; nápověda ukazuje celou cestu
- Tlačítko Odeslat ukazuje, co odešle: „Odeslat ↑3“, když má aktuální větev commity, které ještě nejsou na serveru, a nápověda jmenuje větev. Seznam repozitářů počítá tytéž commity, i hned po sloučení větve, která už na serveru je (např. main do release), a historie je zvýrazní; dříve tam nebylo ani jedno

Verze 0.6.6:
- Oprava: po probuzení počítače z režimu spánku mohl WinGit vypadat až 10 minut jako zamrzlý: okno Stáhnout, Odeslat nebo Načíst zůstalo otevřené s nehybným ukazatelem průběhu, přestože Git už skončil, a panely mohly zůstat ve stavu „Načítám…“. Načítání na pozadí už nepoužívá časovač Swing, kvůli kterému se aplikace po spánku „neprobudila“

Verze 0.6.5:
- Soubor přejmenovaný nebo přesunutý v pracovní kopii se v Souborech hned ukáže jako jeden řádek Přejmenován, jakmile ho WinGit pozná (stejný obsah nebo jméno lišící se jen velikostí písmen), ne jako smazaný soubor a nový. Do stage, Commit a Zahodit pracují s oběma jmény najednou; Zahodit vrátí souboru staré jméno
- Oprava: přejmenování souboru jen změnou velikosti písmen (např. notes.txt na Notes.txt nebo заметки.txt na Заметки.txt) lze commitnout: commit obsahuje jen nové jméno. Dříve mohl takový commit dostat soubor pod oběma jmény nebo selhat a Zahodit hlásilo chybu „File exists“
- Instalační balíček je asi o 40 % menší (přenosný ZIP pro Windows má 33 MB místo 57 MB): prostředí Java dodávané s WinGitem teď obsahuje jen části, které aplikace používá, bez ladicích dat a s jazykovými daty jen pro angličtinu, ruštinu a češtinu

Verze 0.6.4:
- Oprava: Zahodit už nemůže smazat nové soubory. Soubor, který ještě není v posledním commitu (nový nebo jen přidaný do stage), nemá verzi, ke které by se vrátil, proto ho Zahodit vynechá: týká se jen změněných souborů mezi vybranými a je vypnuté, když jsou vybrané jen nové; ze stage ho vyjme tlačítko Ze stage, smaže ho tlačítko Smazat. V novém repozitáři se všemi soubory ve stage je toto tlačítko dříve smazalo z disku
- Tlačítko Zahodit je na liště oddělené od Ze stage a v jeho potvrzení je výchozí tlačítko Ne. Ve všech potvrzeních akcí, po kterých práci nelze vrátit (zahození změn, smazání stashe nebo nesloučené větve, reset větve v režimu hard, přerušení merge, smazání bez koše), je varování o tom, co se ztratí, tučně červeně
- Bez serveru (remote): v okně commitu je Commit a push vypnuté a řekne proč; Odeslat, Stáhnout a Načíst vysvětlí, že commity jsou uložené na tomto počítači a nabídnou zadat adresu serveru v nastavení repozitáře
- Nastavení repozitáře → Důvěra: důvěru k repozitáři lze zrušit (tlačítko Nedůvěřovat); WinGit ho pak opět čte bez spouštění programů z jeho vlastního nastavení a ukáže pruh nad soubory

Verze 0.6.3:
- Zabezpečení: pokud vlastní nastavení repozitáře (.git/config) uvádí programy, které má Git spouštět, například příkazy filtrů, které si může přinést stažený repozitář, WinGit je při čtení repozitáře už nespouští a nestahuje jeho změny na pozadí. Pruh nad soubory tato nastavení ukáže; tlačítko „Důvěřovat repozitáři“ je opět povolí a WinGit si volbu zapamatuje
- Oprava: odkaz mezi vzdálenými větvemi, který nepatří žádnému nastavenému vzdálenému repozitáři (např. pr/7, který zůstane po ručním stažení pull requestu), se už nezobrazuje; přepnutí na něj přeneslo jeho soubory do pracovní kopie jako změny aktuální větve. Před přepnutím na vzdálenou větev WinGit teď také ověří vzdálený repozitář
- Úvodní okno: hned po kliknutí na ikonu WinGit ukáže malé okno s názvem a verzí, aby bylo hned vidět, že se aplikace spouští
- Kódování textových souborů: „Nastavení repozitáře → Textové soubory → Kódování“ určuje, jak číst soubory, které nejsou v UTF-8 (např. windows-1250 pro starší české texty); používá ho porovnání změn i vestavěný editor a po OK se porovnání hned zobrazí znovu. Bez volby WinGit čte takové soubory v kódování systému, ne jako UTF-8

Verze 0.6.2:
- Vestavěný textový editor: „Otevřít v editoru“ v nabídce souboru a u souborů s konflikty otevře okno WinGitu se zvýrazněním syntaxe, čísly řádků, hledáním a vracením změn; kódování a konce řádků souboru zůstanou, jak byly. V Nastavení → Editor lze zvolit jiný program (např. Notepad++ nebo VS Code); soubory se nikdy nespouštějí
- Zabezpečení: heslo z přihlašovacího okna WinGitu teď Gitu předává sám WinGit, už ne dávkový soubor (.cmd), který by Windows rozebíraly
- Okno historie: pole Cesta ponechá jen commity, které změnily soubor nebo složku; cestu lze napsat nebo vybrat tlačítkem „…“
- Nastavení repozitáře: vzdálený repozitář „origin“ lze odebrat (po potvrzení, které řekne, co zůstane)
- Okno sloučení a potvrzení force push a zahození změn ukazují příkazy Gitu, které se spustí

Verze 0.6.1:
- Protokol příkazů Gitu (nabídka Repozitář): každý příkaz Gitu, který WinGit spustil, s výsledkem a výstupem (hesla jsou skrytá); poslední ukáže stavový řádek
- Z okna chyby příkazu Gitu ho lze otevřít v protokolu; Kopírovat pro hlášení zkopíruje seznam pro hlášení chyby
- Okno resetu větve ukáže příkaz Gitu, který spustí
- Nový motiv Podle systému: WinGit je světlý nebo tmavý podle Windows (Nastavení → Vzhled)
- Repozitáře uložené ve WSL (\\wsl.localhost\...) mohou používat Git své linuxové distribuce: rychleji a bez chyb „dubious ownership“ (Nastavení → Git, ve výchozím stavu vypnuto)
- Otevřít v terminálu otevře pro repozitář ve WSL shell WSL
- Díky Janu Voňavkovi, který obě funkce přispěl

Verze 0.6.0:
- Vrácení commitu přímo z historie (revert): nový commit ho vrátí, takže lze vracet i commity, které už jsou na serveru
- Reset větve na starší commit: změny zůstanou v souborech nebo připravené, nebo se smažou; WinGit předem ukáže, které commity z větve odejdou, a vypíše úpravy, které hard reset ztratí
- Obnovit ztracenou práci (nabídka Repozitář): commity ztracené po reset, opravě commitu, rebase nebo force push jde najít a vrátit – novou větví nebo vrácením větve zpět
- Srozumitelné vysvětlení, když přesunu větve brání necommitnutá změna; nic se pak nezmění

Verze 0.5.3:
- Slučování brání necommitnuté změny: WinGit nabídne je odložit, provést merge a vrátit je zpět
- Merge nebo pull bez uživatele Gitu: WinGit se jednou zeptá na jméno a e-mail a práci dokončí
- Pull větve ze serveru, která nemá s vaší žádný společný commit (např. repozitář vytvořený na serveru s README): srozumitelné vysvětlení a tlačítko, jak je přesto spojit
- Přepínání větví: srozumitelná vysvětlení, když je větev otevřená v jiné pracovní složce, není dokončen merge nebo rebase, nebo větev už neexistuje
- Zamykací soubor, který zůstal po pádu Gitu (index.lock): vysvětlení a WinGit nabídne jeho smazání, když žádný program Gitu neběží
- Soubory otevřené v jiném programu (editor, Excel): WinGit ukáže, které soubory nemohl aktualizovat, a aktualizuje je, až se program zavře

Verze 0.5.2:
- Násilné odeslání (force push): když server odmítne push poté, co jste změnili už odeslané commity (rebase, amend), lze větev na serveru nahradit; WinGit nejdřív ukáže commity, které budou odstraněny, a nikdy neodstraní commity, které jste ještě neviděli
- Úprava posledního commitu (amend): nyní i pro už odeslaný commit, s upozorněním, že větev pak bude nutné odeslat násilně
- Větev smazaná na serveru: seznam větví zvýrazní její název barvou a označí ji „smazána na serveru“; místo nesrozumitelné chyby Pull a Push vysvětlí, co se stalo, a nabídnou větev znovu odeslat; totéž je v kontextové nabídce větve
- Nastavení: lze zapnout hledání nové verze při spuštění; WinGit se ozve, jen když vyšla nová verze
- Bezpečnost: automatický fetch vynechá repozitář, jehož vlastní nastavení by přimělo Git spustit program (například repozitář stažený jako archiv); po kliknutí na Fetch vše funguje jako dřív
- Bezpečnost: „Otevřít v editoru“ u souboru s konflikty už nespouští programy a skripty (.cmd, .exe, zástupce, …); takový soubor se zobrazí v Průzkumníkovi
- Bezpečnost: remote s názvem, který vypadá jako parametr Gitu, je odmítnut a přihlášení k HTTPS repozitářům už nepředává adresu serveru přes dávkový skript

Verze 0.5.1:
- Porovnání: obě strany se posouvají vodorovně společně a řádky zůstávají zarovnané, i když dlouhé řádky má jen jedna strana
- Porovnání: textový kurzor je nyní vidět, takže je jasné, odkud začíná výběr z klávesnice
- Nový motiv Kontrastní tmavý: téměř černé pozadí a jasnější text, oči se při dlouhé práci méně unaví (Nastavení → Vzhled)
- Porovnání: přidané, odebrané a změněné řádky jsou v obou tmavých motivech výraznější
- Porovnání: lze vybrat písmo a jeho velikost pro porovnávaný text (Nastavení → Písmo Diff); ukázka hned zobrazí výsledek a změna platí ihned
- Okno Nastavení: oddíly jsou vypsané vlevo, každé téma má svou stránku

Verze 0.5.0:
- Konflikty: dokud na vás čeká merge, rebase, cherry-pick nebo revert, pruh nad seznamem Soubory ukazuje, co probíhá a kolik souborů má ještě konflikty, s tlačítky pro dokončení nebo přerušení
- Soubor s konflikty je zobrazený ve dvou sloupcích: vlevo verze jedné větve, vpravo druhé; nad každým konfliktem vyberte, co ponechat: jednu stranu nebo obě
- Pro celý soubor: vzít verzi jedné z větví, označit jako vyřešený nebo otevřít v editoru; soubor smazaný v jedné z větví lze ponechat nebo smazat
- Hledání v porovnání: šipky „předchozí / další shoda“ jsou aktivní, jen když je zadaný text k hledání
- Nabídka Nápověda: „Zkontrolovat aktualizace…“ zjistí, zda vyšla nová verze WinGit, a otevře stránku vydání
- Pull s rebase: v Nastavení (nebo pro jeden repozitář) zvolte, zda pull spojí commity sloučením, nebo dá vaše nad ostatní; „Server → Stáhnout s rebase“ to udělá jednorázově
- Při rebase Git necommitnuté změny sám odloží a pak vrátí zpět (--autostash), takže pull bez nových commitů se na ně už neptá

Verze 0.4.3:
- Historie v hlavním okně ukazuje posledních 50 commitů; odkaz pod nimi otevře okno s celou historií
- Seznam Soubory ukazuje v titulku počet souborů; ikona „?“ vedle vysvětlí, co obsahuje
- Prázdný seznam Soubory nyní píše „Žádné změněné soubory“
- Srozumitelné chyby push a pull s opravou jedním tlačítkem: stáhnout nové commity ze serveru a odeslat znovu; odložit místní změny, provést pull a vrátit je
- Konflikty při pull, větev, která ještě není na serveru, chráněná větev a „není co odeslat nebo stáhnout“ jsou vysvětleny jednoduchými slovy
- Globálního uživatele Gitu (jméno a e-mail) lze změnit v Nastavení; pokud není nastavený, WinGit se na něj zeptá před prvním commitem
- Repozitář lze otevřít v Průzkumníkovi nebo v terminálu (Git Bash, Windows Terminal nebo PowerShell) a soubor zobrazit v Průzkumníkovi
- Nové soubory lze ignorovat přímo ze seznamu Soubory: do .gitignore se přidá název souboru, všechny soubory s jeho příponou nebo jeho složka
- Kontextová nabídka porovnání je nyní v jazyce WinGit, ne systému
- Nastavení: výběr programu Git, který WinGit spouští (výchozí je git z PATH); jeho verze se hned zobrazí a ověří
- Vylepšený vzhled okna Nastavení
- Kontextová nabídka commitu: otevřít v okně historie, vytvořit větev, zkopírovat ID nebo zprávu

Verze 0.4.2:
- Přepnutí na jinou větev, když překážejí necommitnuté změny: WinGit nabídne je odložit, přepnout a změny vrátit zpět
- Po takovém přepnutí uvidíte všechny příkazy Gitu, které WinGit spustil, i jejich výstup
- Okno nové větve ukáže commit, ze kterého větev vzniká
- Ve vloženém názvu větve nebo tagu se mezery nahradí „_“, takže název úkolu lze vložit tak, jak je
- SSH klíč: výběr soukromého klíče pro SSH adresy v Nastavení nebo samostatného klíče pro jeden repozitář
- Nové okno Nastavení repozitáře: uživatel Gitu pro commity (nyní lze upravit), adresa origin a SSH klíč
- Při zadávání adresy uvidíte, jak se WinGit přihlásí: SSH klíčem, nebo jménem a tokenem
- Srozumitelná vysvětlení chyb SSH (změněný nebo neznámý klíč serveru, chybějící nebo odmítnutý klíč) s radou, co dělat

Verze 0.4.1:
- Nové okno pro merge: ještě před merge vidíte, které commity přibudou a kolik souborů se změní
- Malé schéma ukáže, jak bude historie po merge vypadat
- WinGit předem zjistí, zda merge způsobí konflikty a ve kterých souborech
- Můžete zvolit, zda větev jen posunout dopředu, když to jde, nebo vždy vytvořit merge commit
- Upozornění na necommitnuté změny před merge
- Seznam větví: u lokální větve je vidět sledovaný vzdálený repozitář (například „→ origin“) a commity k odeslání nebo stažení; celé jméno je v nápovědě

Verze 0.4.0:
- Nové okno historie: celá historie aktuální větve s grafem. Otevře se tlačítkem Historie nebo dvojklikem na commit
- U vybraného commitu je vidět autor, datum, rodiče a celá zpráva, změněné soubory a porovnání každého souboru
- Filtr commitů podle zprávy, autora, id commitu, větve nebo tagu
- I velmi dlouhá historie se otevře rychle: nejnovější commity jsou vidět hned, starší se dočítají na pozadí
- Dvojklik na větev v okně historie na ni přepne
- Okno historie si pamatuje svou velikost, polohu a velikosti panelů
- Nová ikona tlačítka Historie

Verze 0.3.7:
- Úprava posledního commitu (amend), dokud není odeslán na server
- Nedokončená zpráva commitu se uloží jako koncept
- Okno commitu ukazuje, pod jakým uživatelem Gitu (jméno a e-mail) commit vznikne
- Porovnání verzí: hledání (Ctrl+F), zvýraznění změněných slov, pruh se všemi změnami souboru
- Dvojklik na soubor otevře porovnání v samostatném okně
- Nastavení: interval automatického fetch nebo jeho vypnutí
- Opraveno: v ruštině a češtině se neotevřel dialog pro odebrání repozitáře ze seznamu

Verze 0.3.6:
- Rozhraní v angličtině, ruštině nebo češtině
- Světlý nebo tmavý motiv
- Nové okno Nastavení: jazyk, motiv a globální uživatel Gitu (jméno a e-mail)
- Porovnání: přechod na předchozí nebo další změnu (Shift+F7 / F7) s počítadlem změn
- První vydání v Microsoft Store

Verze 0.3.5:
- Stash: odložit změny (volitelně i s novými soubory), použít, použít a smazat nebo smazat stash
- Drobné opravy

Verze 0.3.4:
- Nabídka Nápověda s oknem O aplikaci (verze WinGit, Javy a Gitu s tlačítkem pro jejich zkopírování), webem a nahlášením chyby
- Zadané datum commitu se pro repozitář pamatuje
- Sestavení pro Linux (DEB, RPM a přenosný archiv)

Verze 0.3.3:
- Fetch: načtení nových commitů ze serveru beze změny vašich souborů
- Seznam repozitářů a historie ukazují commity na serveru, které ještě nejsou stažené přes Pull

Verze 0.3.2:
- Vzdálené repozitáře jsou přímo ve stromu větví, i s adresou
- Bezpečnostní oprava: aktualizovaný JGit (CVE-2025-4949)

Verze 0.3.1:
- Přejmenování tagů, i na serveru
- Přejmenované soubory se zobrazují jako přejmenované, původní název je v nápovědě
- Titulek okna ukazuje název a složku repozitáře a verzi WinGit

Verze 0.3.0:
- První veřejná verze: repozitáře (otevřít, vytvořit, klonovat), soubory, větve, graf historie a porovnání ve dvou sloupcích
- Stage, unstage a zahození změn; commit, push a pull
- Vytváření, přejmenování, mazání, přepínání a merge větví; tagy

### Funkce produktu

- Graf historie commitů s větvemi, slučováním a tagy
- Okno historie otevře hned i 100 000+ commitů, s filtrem podle zprávy, autora, ID, větve nebo tagu
- Porovnání verzí vedle sebe se zvýrazněním syntaxe
- Přidání souborů do stage, odebrání ze stage nebo zahození změn před commitem
- Commit, push, pull a fetch bez příkazového řádku
- Nepovedený push nebo pull vysvětlený jednoduchými slovy, s opravou jedním tlačítkem
- Vytváření, přejmenování, mazání a slučování větví
- Před slučováním uvidíte příchozí commity, historii po něm a případné konflikty předem
- Přepnutí větve s necommitnutými změnami: WinGit je odloží, přepne a vrátí zpět
- Vrácení commitu (revert), reset větve s jasnými varováními a obnovení ztracených commitů
- Každý příkaz Gitu, který WinGit spustí, uvidíte i s výstupem v protokolu příkazů
- Klonování repozitářů, správa tagů a stashů
- Všechny repozitáře v jednom seznamu, změněné jsou hned vidět
- Fetch na pozadí ukazuje nové commity ze vzdálených repozitářů
- Čeština, angličtina a ruština; světlý, tmavý a kontrastní tmavý motiv
- Zdarma a open source (Apache-2.0), bez účtu a bez telemetrie

### Hledané výrazy

```
git
git klient
git gui
správa verzí
verzovací systém
repozitář
diff
```

### Popisky snímků obrazovky

1. Repozitáře, soubory, graf historie commitů a porovnání verzí v jednom okně
2. Zpráva commitu a výběr souborů do commitu
3. Tmavý motiv
