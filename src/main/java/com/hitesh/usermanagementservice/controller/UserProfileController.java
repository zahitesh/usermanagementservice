package com.hitesh.usermanagementservice.controller;

import com.hitesh.usermanagementservice.domain.AuthProvider;
import com.hitesh.usermanagementservice.dto.ChangePasswordRequest;
import com.hitesh.usermanagementservice.dto.MessageResponse;
import com.hitesh.usermanagementservice.dto.SocialAccountResponse;
import com.hitesh.usermanagementservice.dto.UpdateProfileRequest;
import com.hitesh.usermanagementservice.dto.UserProfileResponse;
import com.hitesh.usermanagementservice.security.UserPrincipal;
import com.hitesh.usermanagementservice.service.SocialAccountService;
import com.hitesh.usermanagementservice.service.UserProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Authenticated profile management endpoints.
 */
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserProfileController {

    private static final String USER_EMAIL_HEADER = "X-User-Email";

    private final UserProfileService userProfileService;
    private final SocialAccountService socialAccountService;

    @GetMapping("/me")
    public ResponseEntity<UserProfileResponse> getProfile(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestHeader(value = USER_EMAIL_HEADER, required = false) String headerEmail
    ) {
        String email = resolveAuthenticatedEmail(principal, headerEmail);
        return ResponseEntity.ok(userProfileService.getProfile(email));
    }

    @PutMapping("/me")
    public ResponseEntity<UserProfileResponse> replaceProfile(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestHeader(value = USER_EMAIL_HEADER, required = false) String headerEmail,
            @Valid @RequestBody UpdateProfileRequest request
    ) {
        String email = resolveAuthenticatedEmail(principal, headerEmail);
        return ResponseEntity.ok(userProfileService.updateProfile(email, request, true));
    }

    @PatchMapping("/me")
    public ResponseEntity<UserProfileResponse> updateProfile(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestHeader(value = USER_EMAIL_HEADER, required = false) String headerEmail,
            @Valid @RequestBody UpdateProfileRequest request
    ) {
        String email = resolveAuthenticatedEmail(principal, headerEmail);
        return ResponseEntity.ok(userProfileService.updateProfile(email, request, false));
    }

    @PutMapping("/me/password")
    public ResponseEntity<MessageResponse> changePassword(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestHeader(value = USER_EMAIL_HEADER, required = false) String headerEmail,
            @Valid @RequestBody ChangePasswordRequest request
    ) {
        String email = resolveAuthenticatedEmail(principal, headerEmail);
        userProfileService.changePassword(email, request);
        return ResponseEntity.ok(new MessageResponse("Password updated successfully"));
    }

    @GetMapping("/me/social-accounts")
    public ResponseEntity<List<SocialAccountResponse>> getSocialAccounts(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestHeader(value = USER_EMAIL_HEADER, required = false) String headerEmail
    ) {
        String email = resolveAuthenticatedEmail(principal, headerEmail);
        return ResponseEntity.ok(socialAccountService.getLinkedAccounts(email));
    }

    @DeleteMapping("/me/social-accounts/{provider}")
    public ResponseEntity<MessageResponse> unlinkSocialAccount(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestHeader(value = USER_EMAIL_HEADER, required = false) String headerEmail,
            @PathVariable String provider
    ) {
        String email = resolveAuthenticatedEmail(principal, headerEmail);
        socialAccountService.unlinkAccount(email, AuthProvider.fromString(provider));
        return ResponseEntity.ok(new MessageResponse("Social account unlinked successfully"));
    }

    private String resolveAuthenticatedEmail(UserPrincipal principal, String headerEmail) {
        if (principal == null) {
            throw new AccessDeniedException("Authentication is required");
        }
        String authenticatedEmail = principal.getEmail();
        if (headerEmail != null && !headerEmail.isBlank()
                && !authenticatedEmail.equalsIgnoreCase(headerEmail.trim())) {
            throw new AccessDeniedException("Cannot access or modify another user's profile");
        }
        return authenticatedEmail;
    }
}
