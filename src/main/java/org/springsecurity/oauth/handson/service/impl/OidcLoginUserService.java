package org.springsecurity.oauth.handson.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;
import org.springsecurity.oauth.handson.dto.OAuthUserProfile;
import org.springsecurity.oauth.handson.service.UserAccountService;

@Service
@RequiredArgsConstructor
@Slf4j
public class OidcLoginUserService extends OidcUserService {

    private final UserAccountService userAccountService;

    @Override
    public OidcUser loadUser(OidcUserRequest userRequest) {
        OidcUser oidcUser = super.loadUser(userRequest);
        String provider = userRequest.getClientRegistration().getRegistrationId();

        OAuthUserProfile profile = OAuthUserProfile.builder()
                .provider(provider)
                .providerUserId(oidcUser.getSubject())
                .email(oidcUser.getEmail())
                .fullName(oidcUser.getFullName())
                .pictureUrl(oidcUser.getPicture())
                .build();

        try {
            userAccountService.upsertUser(profile);
            log.info("Persisted OIDC user profile for provider={}", provider);
        } catch (RuntimeException ex) {
            log.error("Failed to persist OIDC user profile for provider={}", provider, ex);
            throw ex;
        }

        return oidcUser;
    }
}
