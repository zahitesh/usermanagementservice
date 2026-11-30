package com.hitesh.usermanagementservice.security.social;

import com.hitesh.usermanagementservice.domain.AuthProvider;

/**
 * Verifies an external social provider token (ID token or access token)
 * and returns the normalized user profile.
 */
public interface SocialTokenVerifier {

    SocialUserInfo verify(AuthProvider provider, String token);
}
