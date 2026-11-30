package com.hitesh.usermanagementservice.dto;

import com.hitesh.usermanagementservice.domain.AuthProvider;
import com.hitesh.usermanagementservice.domain.SocialAccount;

import java.time.Instant;
import java.util.UUID;

public record SocialAccountResponse(
        UUID id,
        AuthProvider provider,
        String email,
        String displayName,
        String avatarUrl,
        Instant linkedAt
) {
    public static SocialAccountResponse from(SocialAccount account) {
        return new SocialAccountResponse(
                account.getId(),
                account.getProvider(),
                account.getEmail(),
                account.getDisplayName(),
                account.getAvatarUrl(),
                account.getLinkedAt()
        );
    }
}
