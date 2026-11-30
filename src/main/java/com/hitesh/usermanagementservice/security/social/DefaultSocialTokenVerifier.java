package com.hitesh.usermanagementservice.security.social;

import com.hitesh.usermanagementservice.config.AppProperties;
import com.hitesh.usermanagementservice.domain.AuthProvider;
import com.hitesh.usermanagementservice.exception.SocialAuthenticationException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Default {@link SocialTokenVerifier} calling provider verification endpoints
 * for Google, GitHub, and Facebook.
 */
@Component
public class DefaultSocialTokenVerifier implements SocialTokenVerifier {

    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
            new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST_OF_MAPS_TYPE =
            new ParameterizedTypeReference<>() {};

    private final RestClient restClient;
    private final AppProperties appProperties;

    @Autowired
    public DefaultSocialTokenVerifier(ObjectProvider<RestClient.Builder> restClientBuilderProvider, AppProperties appProperties) {
        this(restClientBuilderProvider.getIfAvailable(RestClient::builder), appProperties);
    }

    public DefaultSocialTokenVerifier(RestClient.Builder restClientBuilder, AppProperties appProperties) {
        this.restClient = restClientBuilder.build();
        this.appProperties = appProperties;
    }

    @Override
    public SocialUserInfo verify(AuthProvider provider, String token) {
        if (token == null || token.isBlank()) {
            throw new SocialAuthenticationException("Social token must not be blank");
        }
        return switch (provider) {
            case GOOGLE -> verifyGoogle(token);
            case GITHUB -> verifyGithub(token);
            case FACEBOOK -> verifyFacebook(token);
            case LOCAL -> throw new SocialAuthenticationException("LOCAL authentication must use /api/v1/auth/login");
        };
    }

    private SocialUserInfo verifyGoogle(String idToken) {
        try {
            Map<String, Object> claims = restClient.get()
                    .uri("https://oauth2.googleapis.com/tokeninfo?id_token={idToken}", idToken)
                    .retrieve()
                    .body(MAP_TYPE);

            if (claims == null || claims.isEmpty()) {
                throw new SocialAuthenticationException("Invalid Google ID token");
            }

            String configuredClientId = appProperties.getOauth2().getGoogleClientId();
            if (configuredClientId != null && !configuredClientId.isBlank()) {
                Object aud = claims.get("aud");
                if (aud == null || !configuredClientId.equals(aud.toString())) {
                    throw new SocialAuthenticationException("Google token audience mismatch");
                }
            }
            return SocialUserInfoExtractor.extract(AuthProvider.GOOGLE, claims);
        } catch (RestClientException ex) {
            throw new SocialAuthenticationException("Failed to verify Google token", ex);
        }
    }

    private SocialUserInfo verifyGithub(String accessToken) {
        try {
            Map<String, Object> user = restClient.get()
                    .uri("https://api.github.com/user")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .header(HttpHeaders.ACCEPT, "application/vnd.github+json")
                    .retrieve()
                    .body(MAP_TYPE);

            if (user == null || user.isEmpty()) {
                throw new SocialAuthenticationException("Invalid GitHub access token");
            }

            Map<String, Object> enriched = new HashMap<>(user);
            Object email = enriched.get("email");
            if (email == null || email.toString().isBlank()) {
                String primaryEmail = fetchGithubPrimaryEmail(accessToken);
                if (primaryEmail != null) {
                    enriched.put("email", primaryEmail);
                }
            }
            return SocialUserInfoExtractor.extract(AuthProvider.GITHUB, enriched);
        } catch (RestClientException ex) {
            throw new SocialAuthenticationException("Failed to verify GitHub token", ex);
        }
    }

    private String fetchGithubPrimaryEmail(String accessToken) {
        List<Map<String, Object>> emails = restClient.get()
                .uri("https://api.github.com/user/emails")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .header(HttpHeaders.ACCEPT, "application/vnd.github+json")
                .retrieve()
                .body(LIST_OF_MAPS_TYPE);

        if (emails == null) {
            return null;
        }
        return emails.stream()
                .filter(entry -> Boolean.TRUE.equals(entry.get("verified")) && Boolean.TRUE.equals(entry.get("primary")))
                .map(entry -> entry.get("email"))
                .filter(java.util.Objects::nonNull)
                .map(Object::toString)
                .findFirst()
                .orElseGet(() -> emails.stream()
                        .filter(entry -> Boolean.TRUE.equals(entry.get("verified")))
                        .map(entry -> entry.get("email"))
                        .filter(java.util.Objects::nonNull)
                        .map(Object::toString)
                        .findFirst()
                        .orElse(null));
    }

    private SocialUserInfo verifyFacebook(String accessToken) {
        try {
            Map<String, Object> profile = restClient.get()
                    .uri(
                            "https://graph.facebook.com/me?fields=id,name,first_name,last_name,email,picture.type(large)&access_token={token}",
                            accessToken
                    )
                    .retrieve()
                    .body(MAP_TYPE);

            if (profile == null || profile.isEmpty()) {
                throw new SocialAuthenticationException("Invalid Facebook access token");
            }
            return SocialUserInfoExtractor.extract(AuthProvider.FACEBOOK, profile);
        } catch (RestClientException ex) {
            throw new SocialAuthenticationException("Failed to verify Facebook token", ex);
        }
    }
}
