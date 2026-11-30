package com.hitesh.usermanagementservice.service;

import com.hitesh.usermanagementservice.domain.User;
import com.hitesh.usermanagementservice.exception.BadRequestException;
import com.hitesh.usermanagementservice.exception.ResourceNotFoundException;
import com.hitesh.usermanagementservice.repository.UserRepository;

import java.util.Locale;

/**
 * Shared package-private helper for resolving users by normalized email address.
 */
final class UserLookup {

    private UserLookup() {
    }

    static User findByEmailOrThrow(UserRepository userRepository, String email) {
        if (email == null || email.isBlank()) {
            throw new BadRequestException("X-User-Email header must not be blank");
        }
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        return userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + normalizedEmail));
    }
}
