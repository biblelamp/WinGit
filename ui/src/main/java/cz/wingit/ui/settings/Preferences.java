package cz.wingit.ui.settings;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

/**
 * Everything the Settings dialog edits: the appearance (applied at the next start), the automatic
 * fetch interval, the SSH key and the Git executable (applied at once).
 *
 * @param sshKey        private key for SSH remotes of repositories without their own; empty: ssh's defaults
 * @param gitExecutable the Git to run; empty: {@code git} from {@code PATH}
 */
public record Preferences(Appearance appearance, FetchInterval fetch, Optional<Path> sshKey,
                          Optional<Path> gitExecutable) {

    public static final Preferences DEFAULT = new Preferences(Appearance.DEFAULT, FetchInterval.DEFAULT,
            Optional.empty(), Optional.empty());

    public Preferences {
        Objects.requireNonNull(appearance, "appearance");
        Objects.requireNonNull(fetch, "fetch");
        Objects.requireNonNull(sshKey, "sshKey");
        Objects.requireNonNull(gitExecutable, "gitExecutable");
    }

    /** Without a chosen Git executable. */
    public Preferences(Appearance appearance, FetchInterval fetch, Optional<Path> sshKey) {
        this(appearance, fetch, sshKey, Optional.empty());
    }
}
