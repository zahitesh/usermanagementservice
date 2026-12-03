package com.hitesh.usermanagementservice.service;

import com.hitesh.usermanagementservice.config.AppProperties;
import com.hitesh.usermanagementservice.domain.PasswordResetToken;
import com.hitesh.usermanagementservice.domain.User;
import com.hitesh.usermanagementservice.dto.PasswordResetConfirmRequest;
import com.hitesh.usermanagementservice.dto.PasswordResetTokenStatusResponse;
import com.hitesh.usermanagementservice.exception.AccountLockedException;
import com.hitesh.usermanagementservice.exception.InvalidTokenException;
import com.hitesh.usermanagementservice.kafka.UserEventProducer;
import com.hitesh.usermanagementservice.repository.PasswordResetTokenRepository;
import com.hitesh.usermanagementservice.repository.UserRepository;
import com.hitesh.usermanagementservice.security.TokenHashUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Optional;

/**
 * Manages secure single-use password reset link generation, validation, and completion.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordResetService {

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties appProperties;
    private final UserEventProducer userEventProducer;

    @Transactional
    public Optional<String> requestPasswordReset(String email) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        return userRepository.findByEmailIgnoreCase(normalizedEmail)
                .filter(User::isEnabled)
                .map(this::createResetLink);
    }

    @Transactional(readOnly = true)
    public PasswordResetTokenStatusResponse validateResetToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return new PasswordResetTokenStatusResponse(false, "Password reset token is required");
        }
        String tokenHash = TokenHashUtils.sha256Hex(rawToken.trim());
        Instant now = Instant.now();
        return passwordResetTokenRepository.findByTokenHash(tokenHash)
                .map(token -> {
                    if (token.isUsed()) {
                        return new PasswordResetTokenStatusResponse(false, "Password reset link has already been used");
                    }
                    if (token.isExpired(now)) {
                        return new PasswordResetTokenStatusResponse(false, "Password reset link has expired");
                    }
                    return new PasswordResetTokenStatusResponse(true, "Password reset token is valid");
                })
                .orElseGet(() -> new PasswordResetTokenStatusResponse(false, "Invalid password reset link"));
    }

    @Transactional
    public void confirmPasswordReset(PasswordResetConfirmRequest request) {
        String tokenHash = TokenHashUtils.sha256Hex(request.token().trim());
        PasswordResetToken resetToken = passwordResetTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new InvalidTokenException("Invalid password reset link"));

        Instant now = Instant.now();
        if (resetToken.isUsed()) {
            throw new InvalidTokenException("Password reset link has already been used");
        }
        if (resetToken.isExpired(now)) {
            throw new InvalidTokenException("Password reset link has expired");
        }

        User user = resetToken.getUser();
        if (!user.isEnabled()) {
            throw new AccountLockedException("User account is disabled");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setFailedLoginAttempts(0);
        user.setLockUntil(null);
        user.setEmailVerified(true);
        userRepository.save(user);

        resetToken.setUsedAt(now);
        passwordResetTokenRepository.save(resetToken);
    }

    private String createResetLink(User user) {
        Instant now = Instant.now();
        passwordResetTokenRepository.invalidateAllActiveByUserId(user.getId(), now);

        String rawToken = TokenHashUtils.generateSecureToken();
        Instant expiresAt = now.plus(appProperties.getPasswordReset().getTokenExpirationMinutes(), ChronoUnit.MINUTES);

        PasswordResetToken token = PasswordResetToken.builder()
                .user(user)
                .tokenHash(TokenHashUtils.sha256Hex(rawToken))
                .expiresAt(expiresAt)
                .build();
        passwordResetTokenRepository.save(token);

        String resetLink = UriComponentsBuilder.fromUriString(appProperties.getPasswordReset().getBaseUrl())
                .queryParam("token", rawToken)
                .toUriString();

        long expMinutes = appProperties.getPasswordReset().getTokenExpirationMinutes();
        log.info("Generated password reset link for {}", user.getEmail());
        userEventProducer.publishPasswordResetRequested(user, resetLink, expMinutes);
        return resetLink;
    }
}
