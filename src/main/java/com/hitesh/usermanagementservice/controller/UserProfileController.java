package com.hitesh.usermanagementservice.controller;

import com.hitesh.usermanagementservice.domain.AuthProvider;
import com.hitesh.usermanagementservice.dto.ChangePasswordRequest;
import com.hitesh.usermanagementservice.dto.MessageResponse;
import com.hitesh.usermanagementservice.dto.SocialAccountResponse;
import com.hitesh.usermanagementservice.dto.UpdateProfileRequest;
import com.hitesh.usermanagementservice.dto.UserProfileResponse;
import com.hitesh.usermanagementservice.service.SocialAccountService;
import com.hitesh.usermanagementservice.service.UserProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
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
 * Profile management endpoints accepting the user's email via the {@code X-User-Email} header.
 */
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserProfileController {

    private static final String USER_EMAIL_HEADER = "X-User-Email";

    private final UserProfileService userProfileService;
    private final SocialAccountService socialAccountService;

    @GetMapping("/me")
    public ResponseEntity<UserProfileResponse> getProfile(@RequestHeader(USER_EMAIL_HEADER) String email) {
        return ResponseEntity.ok(userProfileService.getProfile(email));
    }

    @PutMapping("/me")
    public ResponseEntity<UserProfileResponse> replaceProfile(
            @RequestHeader(USER_EMAIL_HEADER) String email,
            @Valid @RequestBody UpdateProfileRequest request
    ) {
        return ResponseEntity.ok(userProfileService.updateProfile(email, request, true));
    }

    @PatchMapping("/me")
    public ResponseEntity<UserProfileResponse> updateProfile(
            @RequestHeader(USER_EMAIL_HEADER) String email,
            @Valid @RequestBody UpdateProfileRequest request
    ) {
        return ResponseEntity.ok(userProfileService.updateProfile(email, request, false));
    }

    @PutMapping("/me/password")
    public ResponseEntity<MessageResponse> changePassword(
            @RequestHeader(USER_EMAIL_HEADER) String email,
            @Valid @RequestBody ChangePasswordRequest request
    ) {
        userProfileService.changePassword(email, request);
        return ResponseEntity.ok(new MessageResponse("Password updated successfully"));
    }

    @GetMapping("/me/social-accounts")
    public ResponseEntity<List<SocialAccountResponse>> getSocialAccounts(
            @RequestHeader(USER_EMAIL_HEADER) String email
    ) {
        return ResponseEntity.ok(socialAccountService.getLinkedAccounts(email));
    }

    @DeleteMapping("/me/social-accounts/{provider}")
    public ResponseEntity<MessageResponse> unlinkSocialAccount(
            @RequestHeader(USER_EMAIL_HEADER) String email,
            @PathVariable String provider
    ) {
        socialAccountService.unlinkAccount(email, AuthProvider.fromString(provider));
        return ResponseEntity.ok(new MessageResponse("Social account unlinked successfully"));
    }
}
