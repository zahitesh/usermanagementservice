package com.hitesh.usermanagementservice;

import com.hitesh.usermanagementservice.config.AppProperties;
import com.hitesh.usermanagementservice.domain.AuthProvider;
import com.hitesh.usermanagementservice.exception.SocialAuthenticationException;
import com.hitesh.usermanagementservice.security.social.DefaultSocialTokenVerifier;
import com.hitesh.usermanagementservice.security.social.SocialUserInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class DefaultSocialTokenVerifierTest {

    private MockRestServiceServer mockServer;
    private AppProperties appProperties;
    private DefaultSocialTokenVerifier verifier;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(builder).build();
        appProperties = new AppProperties();
        verifier = new DefaultSocialTokenVerifier(builder, appProperties);
    }

    @Test
    void shouldVerifyGoogleIdToken() {
        appProperties.getOauth2().setGoogleClientId("my-google-client-id");

        mockServer.expect(requestTo("https://oauth2.googleapis.com/tokeninfo?id_token=google-id-token"))
                .andRespond(withSuccess("""
                        {
                          "sub": "1001",
                          "aud": "my-google-client-id",
                          "email": "User@Gmail.com",
                          "email_verified": "true",
                          "given_name": "Ada",
                          "family_name": "Lovelace",
                          "picture": "https://lh3.googleusercontent.com/ada.jpg"
                        }
                        """, MediaType.APPLICATION_JSON));

        SocialUserInfo info = verifier.verify(AuthProvider.GOOGLE, "google-id-token");

        assertThat(info.provider()).isEqualTo(AuthProvider.GOOGLE);
        assertThat(info.providerUserId()).isEqualTo("1001");
        assertThat(info.email()).isEqualTo("user@gmail.com");
        assertThat(info.emailVerified()).isTrue();
        assertThat(info.firstName()).isEqualTo("Ada");
        assertThat(info.lastName()).isEqualTo("Lovelace");
        mockServer.verify();
    }

    @Test
    void shouldRejectGoogleTokenAudienceMismatch() {
        appProperties.getOauth2().setGoogleClientId("expected-client-id");

        mockServer.expect(requestTo("https://oauth2.googleapis.com/tokeninfo?id_token=wrong-aud-token"))
                .andRespond(withSuccess("""
                        {
                          "sub": "1001",
                          "aud": "other-client-id",
                          "email": "user@gmail.com",
                          "email_verified": "true"
                        }
                        """, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> verifier.verify(AuthProvider.GOOGLE, "wrong-aud-token"))
                .isInstanceOf(SocialAuthenticationException.class)
                .hasMessageContaining("audience mismatch");
        mockServer.verify();
    }

    @Test
    void shouldVerifyGithubTokenAndFallbackToEmailsEndpoint() {
        mockServer.expect(requestTo("https://api.github.com/user"))
                .andExpect(header("Authorization", "Bearer gh-token"))
                .andRespond(withSuccess("""
                        {
                          "id": 4242,
                          "login": "octocat",
                          "name": "The Octocat",
                          "email": null,
                          "avatar_url": "https://avatars.githubusercontent.com/u/4242"
                        }
                        """, MediaType.APPLICATION_JSON));

        mockServer.expect(requestTo("https://api.github.com/user/emails"))
                .andExpect(header("Authorization", "Bearer gh-token"))
                .andRespond(withSuccess("""
                        [
                          {"email": "secondary@example.com", "primary": false, "verified": true},
                          {"email": "primary@example.com", "primary": true, "verified": true}
                        ]
                        """, MediaType.APPLICATION_JSON));

        SocialUserInfo info = verifier.verify(AuthProvider.GITHUB, "gh-token");

        assertThat(info.provider()).isEqualTo(AuthProvider.GITHUB);
        assertThat(info.providerUserId()).isEqualTo("4242");
        assertThat(info.email()).isEqualTo("primary@example.com");
        assertThat(info.firstName()).isEqualTo("The");
        assertThat(info.lastName()).isEqualTo("Octocat");
        mockServer.verify();
    }

    @Test
    void shouldVerifyFacebookToken() {
        mockServer.expect(requestTo("https://graph.facebook.com/me?fields=id,name,first_name,last_name,email,picture.type(large)&access_token=fb-token"))
                .andRespond(withSuccess("""
                        {
                          "id": "fb-777",
                          "first_name": "Grace",
                          "last_name": "Hopper",
                          "email": "grace@example.com",
                          "picture": { "data": { "url": "https://graph.facebook.com/fb-777/picture" } }
                        }
                        """, MediaType.APPLICATION_JSON));

        SocialUserInfo info = verifier.verify(AuthProvider.FACEBOOK, "fb-token");

        assertThat(info.provider()).isEqualTo(AuthProvider.FACEBOOK);
        assertThat(info.providerUserId()).isEqualTo("fb-777");
        assertThat(info.email()).isEqualTo("grace@example.com");
        assertThat(info.avatarUrl()).isEqualTo("https://graph.facebook.com/fb-777/picture");
        mockServer.verify();
    }
}
