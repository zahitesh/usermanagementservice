package com.hitesh.usermanagementservice.controller;

import com.hitesh.usermanagementservice.config.AppProperties;
import com.hitesh.usermanagementservice.domain.User;
import com.hitesh.usermanagementservice.dto.LoginRequest;
import com.hitesh.usermanagementservice.dto.MessageResponse;
import com.hitesh.usermanagementservice.dto.PasswordResetConfirmRequest;
import com.hitesh.usermanagementservice.dto.PasswordResetRequest;
import com.hitesh.usermanagementservice.dto.PasswordResetTokenStatusResponse;
import com.hitesh.usermanagementservice.dto.RegisterRequest;
import com.hitesh.usermanagementservice.dto.SocialLoginRequest;
import com.hitesh.usermanagementservice.dto.UserProfileResponse;
import com.hitesh.usermanagementservice.security.JwtTokenService;
import com.hitesh.usermanagementservice.security.UserPrincipal;
import com.hitesh.usermanagementservice.service.AuthService;
import com.hitesh.usermanagementservice.service.PasswordResetService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for registration (email & social), login, logout, and password reset.
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final PasswordResetService passwordResetService;
    private final SecurityContextRepository securityContextRepository;
    private final JwtTokenService jwtTokenService;
    private final AppProperties appProperties;

    @PostMapping("/register")
    public ResponseEntity<UserProfileResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        User user = authService.register(request);
        establishSession(user, httpRequest, httpResponse);
        return ResponseEntity.status(HttpStatus.CREATED).body(issueAuthResponse(user, httpResponse));
    }

    @PostMapping("/login")
    public ResponseEntity<UserProfileResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        User user = authService.login(request);
        establishSession(user, httpRequest, httpResponse);
        return ResponseEntity.ok(issueAuthResponse(user, httpResponse));
    }

    @PostMapping("/social")
    public ResponseEntity<UserProfileResponse> socialLogin(
            @Valid @RequestBody SocialLoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        User user = authService.socialLogin(request);
        establishSession(user, httpRequest, httpResponse);
        return ResponseEntity.ok(issueAuthResponse(user, httpResponse));
    }

    @PostMapping("/logout")
    public ResponseEntity<MessageResponse> logout(
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        new SecurityContextLogoutHandler().logout(
                httpRequest,
                httpResponse,
                SecurityContextHolder.getContext().getAuthentication()
        );
        return ResponseEntity.ok(new MessageResponse("Logged out successfully"));
    }

    @PostMapping("/password-reset/request")
    public ResponseEntity<MessageResponse> requestPasswordReset(@Valid @RequestBody PasswordResetRequest request) {
        passwordResetService.requestPasswordReset(request.email());
        return ResponseEntity.ok(new MessageResponse(
                "If an account with that email exists, a password reset link has been generated."
        ));
    }

    @GetMapping("/password-reset/validate")
    public ResponseEntity<PasswordResetTokenStatusResponse> validatePasswordResetToken(
            @RequestParam(name = "token", required = false) String token
    ) {
        return ResponseEntity.ok(passwordResetService.validateResetToken(token));
    }

    @PostMapping("/password-reset/confirm")
    public ResponseEntity<MessageResponse> confirmPasswordReset(
            @Valid @RequestBody PasswordResetConfirmRequest request
    ) {
        passwordResetService.confirmPasswordReset(request);
        return ResponseEntity.ok(new MessageResponse("Password has been reset successfully"));
    }

    private UserProfileResponse issueAuthResponse(User user, HttpServletResponse response) {
        String token = jwtTokenService.generateToken(user);
        response.setHeader("X-Auth-Token", token);
        return authService.buildProfileResponse(user)
                .withToken(token, appProperties.getSecurity().getJwtExpirationSeconds());
    }

    private void establishSession(User user, HttpServletRequest request, HttpServletResponse response) {
        UserPrincipal principal = new UserPrincipal(user);
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }
}
