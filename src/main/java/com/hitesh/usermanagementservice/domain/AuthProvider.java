package com.hitesh.usermanagementservice.domain;

import java.util.Locale;

/**
 * Supported authentication / registration providers.
 */
public enum AuthProvider {
    LOCAL,
    GOOGLE,
    GITHUB,
    FACEBOOK;

    /**
     * Parses a provider identifier (case-insensitive) into an {@link AuthProvider}.
     *
     * @throws IllegalArgumentException if the provider name is blank or unsupported
     */
    public static AuthProvider fromString(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Authentication provider must not be blank");
        }
        return AuthProvider.valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}
