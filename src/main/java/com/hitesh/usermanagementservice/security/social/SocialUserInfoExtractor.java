package com.hitesh.usermanagementservice.security.social;

import com.hitesh.usermanagementservice.domain.AuthProvider;
import com.hitesh.usermanagementservice.exception.SocialAuthenticationException;

import java.util.Map;

/**
 * Maps provider-specific OAuth2/OIDC attribute payloads into a uniform {@link SocialUserInfo}.
 */
public final class SocialUserInfoExtractor {

    private SocialUserInfoExtractor() {
    }

    public static SocialUserInfo extract(AuthProvider provider, Map<String, Object> attributes) {
        if (attributes == null || attributes.isEmpty()) {
            throw new SocialAuthenticationException("Social provider returned empty profile attributes");
        }

        return switch (provider) {
            case GOOGLE -> extractGoogle(attributes);
            case GITHUB -> extractGithub(attributes);
            case FACEBOOK -> extractFacebook(attributes);
            case LOCAL -> throw new SocialAuthenticationException("LOCAL is not a social provider");
        };
    }

    private static SocialUserInfo extractGoogle(Map<String, Object> attributes) {
        String id = stringAttr(attributes, "sub");
        String email = stringAttr(attributes, "email");
        boolean emailVerified = booleanAttr(attributes, "email_verified");
        String firstName = stringAttr(attributes, "given_name");
        String lastName = stringAttr(attributes, "family_name");
        String fullName = stringAttr(attributes, "name");
        String avatarUrl = stringAttr(attributes, "picture");
        return buildValidated(AuthProvider.GOOGLE, id, email, emailVerified, firstName, lastName, fullName, avatarUrl);
    }

    private static SocialUserInfo extractGithub(Map<String, Object> attributes) {
        String id = attributes.get("id") != null ? String.valueOf(attributes.get("id")) : null;
        String email = stringAttr(attributes, "email");
        boolean emailVerified = email != null && !email.isBlank();
        String fullName = stringAttr(attributes, "name");
        if (fullName == null || fullName.isBlank()) {
            fullName = stringAttr(attributes, "login");
        }
        String avatarUrl = stringAttr(attributes, "avatar_url");
        return buildValidated(AuthProvider.GITHUB, id, email, emailVerified, null, null, fullName, avatarUrl);
    }

    @SuppressWarnings("unchecked")
    private static SocialUserInfo extractFacebook(Map<String, Object> attributes) {
        String id = stringAttr(attributes, "id");
        String email = stringAttr(attributes, "email");
        boolean emailVerified = email != null && !email.isBlank();
        String firstName = stringAttr(attributes, "first_name");
        String lastName = stringAttr(attributes, "last_name");
        String fullName = stringAttr(attributes, "name");
        String avatarUrl = null;
        Object pictureObj = attributes.get("picture");
        if (pictureObj instanceof Map<?, ?> pictureMap) {
            Object dataObj = pictureMap.get("data");
            if (dataObj instanceof Map<?, ?> dataMap) {
                Object urlObj = dataMap.get("url");
                if (urlObj != null) {
                    avatarUrl = urlObj.toString();
                }
            }
        }
        return buildValidated(AuthProvider.FACEBOOK, id, email, emailVerified, firstName, lastName, fullName, avatarUrl);
    }

    private static SocialUserInfo buildValidated(
            AuthProvider provider,
            String providerUserId,
            String email,
            boolean emailVerified,
            String firstName,
            String lastName,
            String fullName,
            String avatarUrl
    ) {
        if (providerUserId == null || providerUserId.isBlank()) {
            throw new SocialAuthenticationException("Missing provider user id from " + provider);
        }
        if (email == null || email.isBlank()) {
            throw new SocialAuthenticationException(
                    "Email address not provided by " + provider + ". Ensure email scope is granted."
            );
        }

        String resolvedFirst = firstName;
        String resolvedLast = lastName;
        if ((resolvedFirst == null || resolvedFirst.isBlank()) && fullName != null && !fullName.isBlank()) {
            String[] parts = fullName.trim().split("\\s+", 2);
            resolvedFirst = parts[0];
            if (parts.length > 1 && (resolvedLast == null || resolvedLast.isBlank())) {
                resolvedLast = parts[1];
            }
        }
        if (resolvedFirst == null || resolvedFirst.isBlank()) {
            resolvedFirst = "User";
        }
        if (resolvedLast == null || resolvedLast.isBlank()) {
            resolvedLast = "";
        }

        return new SocialUserInfo(
                provider,
                providerUserId,
                email.trim().toLowerCase(),
                emailVerified,
                resolvedFirst,
                resolvedLast,
                avatarUrl
        );
    }

    private static String stringAttr(Map<String, Object> attributes, String key) {
        Object value = attributes.get(key);
        return value != null ? value.toString() : null;
    }

    private static boolean booleanAttr(Map<String, Object> attributes, String key) {
        Object value = attributes.get(key);
        if (value instanceof Boolean bool) {
            return bool;
        }
        return value != null && Boolean.parseBoolean(value.toString());
    }
}
