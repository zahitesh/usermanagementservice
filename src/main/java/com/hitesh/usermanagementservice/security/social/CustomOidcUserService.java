package com.hitesh.usermanagementservice.security.social;

import com.hitesh.usermanagementservice.domain.AuthProvider;
import com.hitesh.usermanagementservice.domain.User;
import com.hitesh.usermanagementservice.security.UserPrincipal;
import com.hitesh.usermanagementservice.service.SocialAccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

/**
 * Loads OIDC user profiles (e.g. Google) during browser-based OAuth2 login
 * and creates or links the corresponding local {@link User}.
 */
@Service
@RequiredArgsConstructor
public class CustomOidcUserService extends OidcUserService {

    private final SocialAccountService socialAccountService;

    @Override
    public OidcUser loadUser(OidcUserRequest userRequest) throws OAuth2AuthenticationException {
        OidcUser oidcUser = super.loadUser(userRequest);
        String registrationId = userRequest.getClientRegistration().getRegistrationId();
        try {
            AuthProvider provider = AuthProvider.fromString(registrationId);
            SocialUserInfo socialInfo = SocialUserInfoExtractor.extract(provider, oidcUser.getAttributes());
            User user = socialAccountService.upsertSocialUser(socialInfo);
            return new UserPrincipal(user, oidcUser.getAttributes(), oidcUser.getIdToken(), oidcUser.getUserInfo());
        } catch (RuntimeException ex) {
            throw new OAuth2AuthenticationException(new OAuth2Error("social_auth_error", ex.getMessage(), null), ex);
        }
    }
}
