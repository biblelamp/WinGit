package cz.wingit.ui.settings;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

import cz.wingit.ui.EditorFont;

/**
 * Everything the Settings dialog edits: the appearance (applied at the next start), the automatic
 * fetch interval, the SSH key, the Git executable and the font of the diff (applied at once), and whether
 * to look for a new WinGit version at start.
 *
 * @param sshKey          private key for SSH remotes of repositories without their own; empty: ssh's defaults
 * @param gitExecutable   the Git to run; empty: {@code git} from {@code PATH}
 * @param editorFont      font of the text in the diff
 * @param checkForUpdates look for a new release at start (off by default: no contact with the server unasked)
 */
public record Preferences(Appearance appearance, FetchInterval fetch, Optional<Path> sshKey,
                          Optional<Path> gitExecutable, EditorFont editorFont, boolean checkForUpdates) {

    public static final Preferences DEFAULT = new Preferences(Appearance.DEFAULT, FetchInterval.DEFAULT,
            Optional.empty(), Optional.empty(), EditorFont.DEFAULT, false);

    public Preferences {
        Objects.requireNonNull(appearance, "appearance");
        Objects.requireNonNull(fetch, "fetch");
        Objects.requireNonNull(sshKey, "sshKey");
        Objects.requireNonNull(gitExecutable, "gitExecutable");
        Objects.requireNonNull(editorFont, "editorFont");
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
        return new Preferences(value, fetch, sshKey, gitExecutable, editorFont, checkForUpdates);
    }

    public Preferences withFetch(FetchInterval value) {
        return new Preferences(appearance, value, sshKey, gitExecutable, editorFont, checkForUpdates);
    }

    public Preferences withSshKey(Optional<Path> value) {
        return new Preferences(appearance, fetch, value, gitExecutable, editorFont, checkForUpdates);
    }

    public Preferences withGitExecutable(Optional<Path> value) {
        return new Preferences(appearance, fetch, sshKey, value, editorFont, checkForUpdates);
    }

    public Preferences withEditorFont(EditorFont value) {
        return new Preferences(appearance, fetch, sshKey, gitExecutable, value, checkForUpdates);
    }

    public Preferences withCheckForUpdates(boolean value) {
        return new Preferences(appearance, fetch, sshKey, gitExecutable, editorFont, value);
    }
}
