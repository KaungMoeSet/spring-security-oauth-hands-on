package org.springsecurity.oauth.handson.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springsecurity.oauth.handson.dto.OAuthUserProfile;
import org.springsecurity.oauth.handson.service.UserAccountService;

@Service
@RequiredArgsConstructor
@Slf4j
public class GitHubOAuth2UserService extends DefaultOAuth2UserService {

    private final UserAccountService userAccountService;

    @Override
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User oauth2User = super.loadUser(userRequest);
        String provider = userRequest.getClientRegistration().getRegistrationId();

        OAuthUserProfile profile = OAuthUserProfile.builder()
                .provider(provider)
                .providerUserId(oauth2User.getName())
                .email(oauth2User.getAttribute("email"))
                .fullName(oauth2User.getAttribute("name"))
                .pictureUrl(oauth2User.getAttribute("avatar_url"))
                .build();

        try {
            userAccountService.upsertUser(profile);
            log.info("Persisted OAuth2 user profile for provider={}", provider);
        } catch (RuntimeException ex) {
            log.error("Failed to persist OAuth2 user profile for provider={}", provider, ex);
            throw ex;
        }

        return oauth2User;
    }
}
