package com.hitesh.usermanagementservice.security.social;

import com.hitesh.usermanagementservice.domain.AuthProvider;

/**
 * Normalized user profile returned by social identity providers.
 */
public record SocialUserInfo(
        AuthProvider provider,
        String providerUserId,
        String email,
        boolean emailVerified,
        String firstName,
        String lastName,
        String avatarUrl
) {
}
