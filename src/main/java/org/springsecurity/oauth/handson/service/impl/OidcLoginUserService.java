package org.springsecurity.oauth.handson.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;
import org.springsecurity.oauth.handson.dto.OAuthUserProfile;
import org.springsecurity.oauth.handson.entity.UserAccount;
import org.springsecurity.oauth.handson.service.UserAccountService;

@Service
@RequiredArgsConstructor
@Slf4j
public class OidcLoginUserService extends OidcUserService {

    private final UserAccountService userAccountService;

    @Override
    public OidcUser loadUser(OidcUserRequest userRequest) {
        OidcUser oidcUser = super.loadUser(userRequest);
        log.info("OidcUser Request: {}", oidcUser);

        OAuth2AccessToken accessToken = userRequest.getAccessToken();

        OAuthUserProfile profile = OAuthUserProfile.builder()
                .provider(userRequest.getClientRegistration().getRegistrationId())
                .providerUserId(oidcUser.getSubject())
                .email(oidcUser.getEmail())
                .fullName(oidcUser.getFullName())
                .pictureUrl(oidcUser.getPicture())
                .accessTokenValue(accessToken != null ? accessToken.getTokenValue() : null)
                .accessTokenExpiresAt(accessToken != null ? accessToken.getExpiresAt() : null)
                .accessTokenScopes(accessToken != null ? accessToken.getScopes() : null)
                .build();
        log.info("OidcUser Profile: provider={}, subject={}, scopes={}", profile.getProvider(), profile.getProviderUserId(), profile.getAccessTokenScopes());

        UserAccount userAccount = userAccountService.upsertUser(profile);
        log.info("User Account: {}", userAccount);

        return oidcUser;
    }
}
