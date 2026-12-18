package cz.wingit.core.avatar;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;

import org.junit.jupiter.api.Test;

class AvatarAddressTest {

    @Test
    void githubNoreplyAddressGivesTheAccountPicture() {
        assertThat(AvatarAddress.of("583231+octocat@users.noreply.github.com"))
                .contains(URI.create("https://avatars.githubusercontent.com/u/583231?s=96"));
        assertThat(AvatarAddress.of("49699333+dependabot[bot]@users.noreply.github.com"))
                .contains(URI.create("https://avatars.githubusercontent.com/u/49699333?s=96"));
        assertThat(AvatarAddress.of("Octo-Cat@users.noreply.github.com"))
                .contains(URI.create("https://github.com/octo-cat.png?size=96"));
    }

    @Test
    void otherAddressGivesGravatarByTheHashOnly() {
        // the example of the Gravatar documentation: spaces and letter case do not matter
        assertThat(AvatarAddress.of(" MyEmailAddress@example.com "))
                .contains(URI.create("https://gravatar.com/avatar/"
                        + "84059b07d4be67b806386c0aad8070a23f18836bbaae342275dc0a83414c32ee?s=96&d=404"));
        assertThat(AvatarAddress.of("someone@users.noreply.github.com.example.com").orElseThrow().getHost())
                .isEqualTo("gravatar.com");
    }

    @Test
    void noAddressWithoutAnEmail() {
        assertThat(AvatarAddress.of(null)).isEmpty();
        assertThat(AvatarAddress.of("  ")).isEmpty();
        assertThat(AvatarAddress.of("root")).isEmpty();
        assertThat(AvatarAddress.of("root@")).isEmpty();
        assertThat(AvatarAddress.of("@host")).isEmpty();
    }
}
