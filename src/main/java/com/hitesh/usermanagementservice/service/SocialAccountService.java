package com.hitesh.usermanagementservice.service;

import com.hitesh.usermanagementservice.domain.AuthProvider;
import com.hitesh.usermanagementservice.domain.Role;
import com.hitesh.usermanagementservice.domain.SocialAccount;
import com.hitesh.usermanagementservice.domain.User;
import com.hitesh.usermanagementservice.dto.SocialAccountResponse;
import com.hitesh.usermanagementservice.exception.AccountLockedException;
import com.hitesh.usermanagementservice.exception.BadRequestException;
import com.hitesh.usermanagementservice.exception.ResourceNotFoundException;
import com.hitesh.usermanagementservice.repository.SocialAccountRepository;
import com.hitesh.usermanagementservice.repository.UserRepository;
import com.hitesh.usermanagementservice.security.social.SocialUserInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Handles social account registration, linking, and retrieval.
 */
@Service
@RequiredArgsConstructor
public class SocialAccountService {

    private final UserRepository userRepository;
    private final SocialAccountRepository socialAccountRepository;

    /**
     * Finds an existing user for the given social profile or creates/links one automatically.
     */
    @Transactional
    public User upsertSocialUser(SocialUserInfo socialInfo) {
        Instant now = Instant.now();
        String normalizedEmail = socialInfo.email().trim().toLowerCase(Locale.ROOT);
        String displayName = buildDisplayName(socialInfo.firstName(), socialInfo.lastName());

        return socialAccountRepository
                .findByProviderAndProviderUserId(socialInfo.provider(), socialInfo.providerUserId())
                .map(existingSocial -> updateExistingSocialAccount(existingSocial, socialInfo, displayName, now))
                .orElseGet(() -> linkOrCreateUser(socialInfo, normalizedEmail, displayName, now));
    }

    @Transactional(readOnly = true)
    public List<SocialAccountResponse> getLinkedAccounts(String email) {
        User user = UserLookup.findByEmailOrThrow(userRepository, email);
        return socialAccountRepository.findAllByUserId(user.getId()).stream()
                .map(SocialAccountResponse::from)
                .toList();
    }

    @Transactional
    public void unlinkAccount(String email, AuthProvider provider) {
        if (provider == AuthProvider.LOCAL) {
            throw new BadRequestException("Cannot unlink LOCAL authentication");
        }
        User user = UserLookup.findByEmailOrThrow(userRepository, email);

        SocialAccount account = socialAccountRepository.findByUserIdAndProvider(user.getId(), provider)
                .orElseThrow(() -> new ResourceNotFoundException("No " + provider + " account linked"));

        List<SocialAccount> allAccounts = socialAccountRepository.findAllByUserId(user.getId());
        if (!user.hasLocalPassword() && allAccounts.size() <= 1) {
            throw new BadRequestException(
                    "Cannot unlink your only sign-in method. Set a local password before unlinking."
            );
        }

        socialAccountRepository.delete(account);
    }

    private User updateExistingSocialAccount(
            SocialAccount existingSocial,
            SocialUserInfo socialInfo,
            String displayName,
            Instant now
    ) {
        User user = existingSocial.getUser();
        ensureUserActive(user, now);

        existingSocial.setEmail(socialInfo.email());
        existingSocial.setDisplayName(displayName);
        if (socialInfo.avatarUrl() != null) {
            existingSocial.setAvatarUrl(socialInfo.avatarUrl());
        }
        if ((user.getAvatarUrl() == null || user.getAvatarUrl().isBlank()) && socialInfo.avatarUrl() != null) {
            user.setAvatarUrl(socialInfo.avatarUrl());
        }
        if (socialInfo.emailVerified()) {
            user.setEmailVerified(true);
        }
        user.setLastLoginAt(now);
        socialAccountRepository.save(existingSocial);
        return userRepository.save(user);
    }

    private User linkOrCreateUser(
            SocialUserInfo socialInfo,
            String normalizedEmail,
            String displayName,
            Instant now
    ) {
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .map(existing -> {
                    ensureUserActive(existing, now);
                    if (socialInfo.emailVerified()) {
                        existing.setEmailVerified(true);
                    }
                    if ((existing.getAvatarUrl() == null || existing.getAvatarUrl().isBlank())
                            && socialInfo.avatarUrl() != null) {
                        existing.setAvatarUrl(socialInfo.avatarUrl());
                    }
                    existing.setLastLoginAt(now);
                    return userRepository.save(existing);
                })
                .orElseGet(() -> userRepository.save(User.builder()
                        .email(normalizedEmail)
                        .firstName(socialInfo.firstName())
                        .lastName(socialInfo.lastName())
                        .avatarUrl(socialInfo.avatarUrl())
                        .roles(new HashSet<>(Set.of(Role.ROLE_USER)))
                        .emailVerified(socialInfo.emailVerified())
                        .enabled(true)
                        .lastLoginAt(now)
                        .build()));

        SocialAccount socialAccount = SocialAccount.builder()
                .user(user)
                .provider(socialInfo.provider())
                .providerUserId(socialInfo.providerUserId())
                .email(normalizedEmail)
                .displayName(displayName)
                .avatarUrl(socialInfo.avatarUrl())
                .build();
        socialAccountRepository.save(socialAccount);
        return user;
    }

    private void ensureUserActive(User user, Instant now) {
        if (!user.isEnabled()) {
            throw new AccountLockedException("User account is disabled");
        }
        if (user.isAccountLocked(now)) {
            throw new AccountLockedException("User account is temporarily locked");
        }
    }

    private String buildDisplayName(String firstName, String lastName) {
        if (lastName == null || lastName.isBlank()) {
            return firstName;
        }
        return firstName + " " + lastName;
    }
}
