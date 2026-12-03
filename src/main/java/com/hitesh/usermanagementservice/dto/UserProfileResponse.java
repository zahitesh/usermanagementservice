package com.hitesh.usermanagementservice.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.hitesh.usermanagementservice.domain.AuthProvider;
import com.hitesh.usermanagementservice.domain.Role;
import com.hitesh.usermanagementservice.domain.SocialAccount;
import com.hitesh.usermanagementservice.domain.User;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record UserProfileResponse(
        UUID id,
        String email,
        String firstName,
        String lastName,
        String phoneNumber,
        String avatarUrl,
        String addressLine1,
        String addressLine2,
        String city,
        String state,
        String postalCode,
        String country,
        boolean emailVerified,
        boolean hasPassword,
        Set<Role> roles,
        List<AuthProvider> linkedProviders,
        Instant lastLoginAt,
        Instant createdAt,
        Instant updatedAt,
        String accessToken,
        String tokenType,
        Long expiresInSeconds
) {
    public static UserProfileResponse from(User user, List<SocialAccount> socialAccounts) {
        List<AuthProvider> providers = socialAccounts.stream()
                .map(SocialAccount::getProvider)
                .distinct()
                .toList();
        return new UserProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getPhoneNumber(),
                user.getAvatarUrl(),
                user.getAddressLine1(),
                user.getAddressLine2(),
                user.getCity(),
                user.getState(),
                user.getPostalCode(),
                user.getCountry(),
                user.isEmailVerified(),
                user.hasLocalPassword(),
                Set.copyOf(user.getRoles()),
                providers,
                user.getLastLoginAt(),
                user.getCreatedAt(),
                user.getUpdatedAt(),
                null,
                null,
                null
        );
    }

    public UserProfileResponse withToken(String accessToken, long expiresInSeconds) {
        return new UserProfileResponse(
                id,
                email,
                firstName,
                lastName,
                phoneNumber,
                avatarUrl,
                addressLine1,
                addressLine2,
                city,
                state,
                postalCode,
                country,
                emailVerified,
                hasPassword,
                roles,
                linkedProviders,
                lastLoginAt,
                createdAt,
                updatedAt,
                accessToken,
                "Bearer",
                expiresInSeconds
        );
    }
}
