package com.hitesh.usermanagementservice.security.social;

import com.hitesh.usermanagementservice.config.AppProperties;
import com.hitesh.usermanagementservice.domain.SocialAccount;
import com.hitesh.usermanagementservice.domain.User;
import com.hitesh.usermanagementservice.dto.UserProfileResponse;
import com.hitesh.usermanagementservice.exception.ResourceNotFoundException;
import com.hitesh.usermanagementservice.repository.SocialAccountRepository;
import com.hitesh.usermanagementservice.repository.UserRepository;
import com.hitesh.usermanagementservice.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Handles successful browser OAuth2/OIDC login by redirecting to the configured
 * frontend URI or returning the authenticated user's profile JSON.
 */
@Component
@RequiredArgsConstructor
public class OAuth2AuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    private final UserRepository userRepository;
    private final SocialAccountRepository socialAccountRepository;
    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication
    ) throws IOException {
        String redirectUri = appProperties.getOauth2().getAuthorizedRedirectUri();
        if (redirectUri != null && !redirectUri.isBlank()) {
            response.sendRedirect(redirectUri);
            return;
        }

        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        List<SocialAccount> accounts = socialAccountRepository.findAllByUserId(user.getId());
        UserProfileResponse profile = UserProfileResponse.from(user, accounts);

        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(profile));
    }
}
