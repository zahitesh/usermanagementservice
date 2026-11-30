package com.hitesh.usermanagementservice.security.social;

import com.hitesh.usermanagementservice.domain.AuthProvider;
import com.hitesh.usermanagementservice.domain.User;
import com.hitesh.usermanagementservice.security.UserPrincipal;
import com.hitesh.usermanagementservice.service.SocialAccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

/**
 * Loads OAuth2 user profiles (e.g. GitHub, Facebook) during browser-based OAuth2 login
 * and creates or links the corresponding local {@link User}.
 */
@Service
@RequiredArgsConstructor
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

    private final SocialAccountService socialAccountService;

    @Override
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User oauth2User = super.loadUser(userRequest);
        String registrationId = userRequest.getClientRegistration().getRegistrationId();
        try {
            AuthProvider provider = AuthProvider.fromString(registrationId);
            SocialUserInfo socialInfo = SocialUserInfoExtractor.extract(provider, oauth2User.getAttributes());
            User user = socialAccountService.upsertSocialUser(socialInfo);
            return new UserPrincipal(user, oauth2User.getAttributes(), null, null);
        } catch (RuntimeException ex) {
            throw new OAuth2AuthenticationException(new OAuth2Error("social_auth_error", ex.getMessage(), null), ex);
        }
    }
}
