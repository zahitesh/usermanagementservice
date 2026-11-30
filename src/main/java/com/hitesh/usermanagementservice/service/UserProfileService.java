package com.hitesh.usermanagementservice.service;

import com.hitesh.usermanagementservice.domain.SocialAccount;
import com.hitesh.usermanagementservice.domain.User;
import com.hitesh.usermanagementservice.dto.ChangePasswordRequest;
import com.hitesh.usermanagementservice.dto.UpdateProfileRequest;
import com.hitesh.usermanagementservice.dto.UserProfileResponse;
import com.hitesh.usermanagementservice.exception.BadRequestException;
import com.hitesh.usermanagementservice.exception.InvalidCredentialsException;
import com.hitesh.usermanagementservice.repository.SocialAccountRepository;
import com.hitesh.usermanagementservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Manages user profile viewing, editing, and password changes using the user's email header.
 */
@Service
@RequiredArgsConstructor
public class UserProfileService {

    private final UserRepository userRepository;
    private final SocialAccountRepository socialAccountRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(String email) {
        User user = UserLookup.findByEmailOrThrow(userRepository, email);
        List<SocialAccount> accounts = socialAccountRepository.findAllByUserId(user.getId());
        return UserProfileResponse.from(user, accounts);
    }

    @Transactional
    public UserProfileResponse updateProfile(String email, UpdateProfileRequest request, boolean fullReplace) {
        User user = UserLookup.findByEmailOrThrow(userRepository, email);

        if (fullReplace) {
            if (request.firstName() == null || request.firstName().isBlank()) {
                throw new BadRequestException("First name is required");
            }
            if (request.lastName() == null || request.lastName().isBlank()) {
                throw new BadRequestException("Last name is required");
            }
            user.setFirstName(request.firstName().trim());
            user.setLastName(request.lastName().trim());
            user.setPhoneNumber(trimToNull(request.phoneNumber()));
            user.setAvatarUrl(trimToNull(request.avatarUrl()));
            user.setAddressLine1(trimToNull(request.addressLine1()));
            user.setAddressLine2(trimToNull(request.addressLine2()));
            user.setCity(trimToNull(request.city()));
            user.setState(trimToNull(request.state()));
            user.setPostalCode(trimToNull(request.postalCode()));
            user.setCountry(trimToNull(request.country()));
        } else {
            applyPartialUpdates(user, request);
        }

        User saved = userRepository.save(user);
        List<SocialAccount> accounts = socialAccountRepository.findAllByUserId(saved.getId());
        return UserProfileResponse.from(saved, accounts);
    }

    @Transactional
    public void changePassword(String email, ChangePasswordRequest request) {
        User user = UserLookup.findByEmailOrThrow(userRepository, email);
        if (user.hasLocalPassword()) {
            if (request.currentPassword() == null || request.currentPassword().isBlank()) {
                throw new BadRequestException("Current password is required");
            }
            if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
                throw new InvalidCredentialsException("Current password is incorrect");
            }
            if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
                throw new BadRequestException("New password must be different from the current password");
            }
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
    }

    private void applyPartialUpdates(User user, UpdateProfileRequest request) {
        if (request.firstName() != null) {
            if (request.firstName().isBlank()) {
                throw new BadRequestException("First name must not be blank");
            }
            user.setFirstName(request.firstName().trim());
        }
        if (request.lastName() != null) {
            if (request.lastName().isBlank()) {
                throw new BadRequestException("Last name must not be blank");
            }
            user.setLastName(request.lastName().trim());
        }
        if (request.phoneNumber() != null) {
            user.setPhoneNumber(trimToNull(request.phoneNumber()));
        }
        if (request.avatarUrl() != null) {
            user.setAvatarUrl(trimToNull(request.avatarUrl()));
        }
        if (request.addressLine1() != null) {
            user.setAddressLine1(trimToNull(request.addressLine1()));
        }
        if (request.addressLine2() != null) {
            user.setAddressLine2(trimToNull(request.addressLine2()));
        }
        if (request.city() != null) {
            user.setCity(trimToNull(request.city()));
        }
        if (request.state() != null) {
            user.setState(trimToNull(request.state()));
        }
        if (request.postalCode() != null) {
            user.setPostalCode(trimToNull(request.postalCode()));
        }
        if (request.country() != null) {
            user.setCountry(trimToNull(request.country()));
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
