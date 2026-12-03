package com.hitesh.usermanagementservice.service;

import com.hitesh.usermanagementservice.config.AppProperties;
import com.hitesh.usermanagementservice.domain.AuthProvider;
import com.hitesh.usermanagementservice.domain.Role;
import com.hitesh.usermanagementservice.domain.SocialAccount;
import com.hitesh.usermanagementservice.domain.User;
import com.hitesh.usermanagementservice.dto.LoginRequest;
import com.hitesh.usermanagementservice.dto.RegisterRequest;
import com.hitesh.usermanagementservice.dto.SocialLoginRequest;
import com.hitesh.usermanagementservice.dto.UserProfileResponse;
import com.hitesh.usermanagementservice.exception.AccountLockedException;
import com.hitesh.usermanagementservice.exception.EmailAlreadyExistsException;
import com.hitesh.usermanagementservice.exception.InvalidCredentialsException;
import com.hitesh.usermanagementservice.kafka.UserEventProducer;
import com.hitesh.usermanagementservice.repository.SocialAccountRepository;
import com.hitesh.usermanagementservice.repository.UserRepository;
import com.hitesh.usermanagementservice.security.social.SocialTokenVerifier;
import com.hitesh.usermanagementservice.security.social.SocialUserInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Handles user registration (email and social) and credential login.
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final SocialAccountRepository socialAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final SocialTokenVerifier socialTokenVerifier;
    private final SocialAccountService socialAccountService;
    private final AppProperties appProperties;
    private final UserEventProducer userEventProducer;

    @Transactional
    public User register(RegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new EmailAlreadyExistsException(normalizedEmail);
        }

        User user = User.builder()
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.password()))
                .firstName(request.firstName().trim())
                .lastName(request.lastName().trim())
                .phoneNumber(trimToNull(request.phoneNumber()))
                .roles(new HashSet<>(Set.of(Role.ROLE_USER)))
                .emailVerified(false)
                .enabled(true)
                .lastLoginAt(Instant.now())
                .build();

        User saved = userRepository.save(user);
        userEventProducer.publishUserRegistered(saved);
        return saved;
    }

    @Transactional(noRollbackFor = {InvalidCredentialsException.class, AccountLockedException.class})
    public User login(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new InvalidCredentialsException("Invalid email or password"));

        Instant now = Instant.now();
        if (!user.isEnabled()) {
            throw new AccountLockedException("User account is disabled");
        }
        if (user.isAccountLocked(now)) {
            throw new AccountLockedException(
                    "Account is temporarily locked due to multiple failed login attempts. Please try again later."
            );
        }
        if (!user.hasLocalPassword()) {
            throw new InvalidCredentialsException(
                    "This account uses social login. Sign in with your social provider or reset your password."
            );
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            handleFailedLogin(user, now);
            throw new InvalidCredentialsException("Invalid email or password");
        }

        user.setFailedLoginAttempts(0);
        user.setLockUntil(null);
        user.setLastLoginAt(now);
        return userRepository.save(user);
    }

    @Transactional
    public User socialLogin(SocialLoginRequest request) {
        AuthProvider provider = AuthProvider.fromString(request.provider());
        SocialUserInfo socialInfo = socialTokenVerifier.verify(provider, request.token());
        return socialAccountService.upsertSocialUser(socialInfo);
    }

    @Transactional(readOnly = true)
    public UserProfileResponse buildProfileResponse(User user) {
        List<SocialAccount> accounts = socialAccountRepository.findAllByUserId(user.getId());
        return UserProfileResponse.from(user, accounts);
    }

    private void handleFailedLogin(User user, Instant now) {
        int attempts = user.getFailedLoginAttempts() + 1;
        user.setFailedLoginAttempts(attempts);
        int maxAttempts = appProperties.getSecurity().getMaxFailedLoginAttempts();
        if (attempts >= maxAttempts) {
            user.setLockUntil(now.plus(appProperties.getSecurity().getLockDurationMinutes(), ChronoUnit.MINUTES));
            userRepository.save(user);
            throw new AccountLockedException(
                    "Account locked due to too many failed login attempts. Please try again later."
            );
        }
        userRepository.save(user);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
