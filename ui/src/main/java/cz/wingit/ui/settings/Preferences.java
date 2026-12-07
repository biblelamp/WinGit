package cz.wingit.ui.settings;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

import cz.wingit.ui.EditorFont;

/**
 * Everything the Settings dialog edits: the appearance (applied at the next start), the automatic
 * fetch interval, the SSH key, the Git executable, Git in WSL and the font of the diff (applied at once),
 * whether to look for a new WinGit version at start, and the text editor (applied at once).
 *
 * @param sshKey          private key for SSH remotes of repositories without their own; empty: ssh's defaults
 * @param gitExecutable   the Git to run; empty: {@code git} from {@code PATH}
 * @param editorFont      font of the text in the diff
 * @param checkForUpdates look for a new release at start (off by default: no contact with the server unasked)
 * @param wslGit          run the Linux {@code git} of WSL for repositories inside WSL (Windows only, off by
 *                        default: the distribution must have Git)
 * @param textEditor      the program text files are opened in; empty: WinGit's own editor
 */
public record Preferences(Appearance appearance, FetchInterval fetch, Optional<Path> sshKey,
                          Optional<Path> gitExecutable, EditorFont editorFont, boolean checkForUpdates,
                          boolean wslGit, Optional<Path> textEditor) {

    public static final Preferences DEFAULT = new Preferences(Appearance.DEFAULT, FetchInterval.DEFAULT,
            Optional.empty(), Optional.empty(), EditorFont.DEFAULT, false, false, Optional.empty());

    public Preferences {
        Objects.requireNonNull(appearance, "appearance");
        Objects.requireNonNull(fetch, "fetch");
        Objects.requireNonNull(sshKey, "sshKey");
        Objects.requireNonNull(gitExecutable, "gitExecutable");
        Objects.requireNonNull(editorFont, "editorFont");
        Objects.requireNonNull(textEditor, "textEditor");
    }

    /** With WinGit's own text editor. */
    public Preferences(Appearance appearance, FetchInterval fetch, Optional<Path> sshKey,
                       Optional<Path> gitExecutable, EditorFont editorFont, boolean checkForUpdates,
                       boolean wslGit) {
        this(appearance, fetch, sshKey, gitExecutable, editorFont, checkForUpdates, wslGit, Optional.empty());
    }

    /** Without Git in WSL. */
    public Preferences(Appearance appearance, FetchInterval fetch, Optional<Path> sshKey,
                       Optional<Path> gitExecutable, EditorFont editorFont, boolean checkForUpdates) {
        this(appearance, fetch, sshKey, gitExecutable, editorFont, checkForUpdates, false);
    }

    /** Without the update check at start. */
    public Preferences(Appearance appearance, FetchInterval fetch, Optional<Path> sshKey,
                       Optional<Path> gitExecutable, EditorFont editorFont) {
        this(appearance, fetch, sshKey, gitExecutable, editorFont, false);
    }

    /** With the default diff font. */
    public Preferences(Appearance appearance, FetchInterval fetch, Optional<Path> sshKey,
                       Optional<Path> gitExecutable) {
        this(appearance, fetch, sshKey, gitExecutable, EditorFont.DEFAULT);
    }

    /** Without a chosen Git executable, with the default diff font. */
    public Preferences(Appearance appearance, FetchInterval fetch, Optional<Path> sshKey) {
        this(appearance, fetch, sshKey, Optional.empty());
    }

    public Preferences withAppearance(Appearance value) {
        return new Preferences(value, fetch, sshKey, gitExecutable, editorFont, checkForUpdates, wslGit, textEditor);
    }

    public Preferences withFetch(FetchInterval value) {
        return new Preferences(appearance, value, sshKey, gitExecutable, editorFont, checkForUpdates, wslGit, textEditor);
    }

    public Preferences withSshKey(Optional<Path> value) {
        return new Preferences(appearance, fetch, value, gitExecutable, editorFont, checkForUpdates, wslGit, textEditor);
    }

    public Preferences withGitExecutable(Optional<Path> value) {
        return new Preferences(appearance, fetch, sshKey, value, editorFont, checkForUpdates, wslGit, textEditor);
    }

    public Preferences withEditorFont(EditorFont value) {
        return new Preferences(appearance, fetch, sshKey, gitExecutable, value, checkForUpdates, wslGit, textEditor);
    }

    public Preferences withCheckForUpdates(boolean value) {
        return new Preferences(appearance, fetch, sshKey, gitExecutable, editorFont, value, wslGit, textEditor);
    }

    public Preferences withWslGit(boolean value) {
        return new Preferences(appearance, fetch, sshKey, gitExecutable, editorFont, checkForUpdates, value, textEditor);
    }

    public Preferences withTextEditor(Optional<Path> value) {
        return new Preferences(appearance, fetch, sshKey, gitExecutable, editorFont, checkForUpdates, wslGit, value);
    }
}
