package com.hitesh.usermanagementservice.dto;

import com.hitesh.usermanagementservice.domain.AuthProvider;
import com.hitesh.usermanagementservice.domain.Role;
import com.hitesh.usermanagementservice.domain.SocialAccount;
import com.hitesh.usermanagementservice.domain.User;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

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
        Instant updatedAt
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
                user.getUpdatedAt()
        );
    }
}
