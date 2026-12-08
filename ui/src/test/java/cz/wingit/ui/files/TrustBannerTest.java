package cz.wingit.ui.files;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

import cz.wingit.core.DefaultGitService;
import cz.wingit.core.GitService;
import cz.wingit.core.cli.GitCli;
import cz.wingit.ui.Messages;

class TrustBannerTest {

    private final GitService git = new DefaultGitService(new GitCli());
    private final TrustBanner banner = new TrustBanner(git, new FilesPane(git), repo -> { });
    private final Path repo = Path.of("downloaded").toAbsolutePath();

    @Test
    void namesTheSettingsAndOffersToTrust() {
        banner.show(repo, List.of("filter.crypt", "core.sshCommand"));

        assertThat(banner.isVisible()).isTrue();
        assertThat(banner.hintLabel().getText()).contains("filter.crypt, core.sshCommand").doesNotContain("{");
        assertThat(banner.trustButton().getText()).isEqualTo(Messages.get("trust.banner.trust"));
        assertThat(banner.trustButton().isEnabled()).isTrue();
        assertThat(banner.detailsButton().getText()).isEqualTo(Messages.get("trust.banner.details"));
    }

    @Test
    void longListIsShortenedAndNoSettingsHide() {
        banner.show(repo, List.of("filter.a", "filter.b", "filter.c", "include"));
        assertThat(banner.hintLabel().getText()).contains("filter.a, filter.b, filter.c, …")
                .doesNotContain("include");

        banner.show(repo, List.of());
        assertThat(banner.isVisible()).isFalse();
    }
}
