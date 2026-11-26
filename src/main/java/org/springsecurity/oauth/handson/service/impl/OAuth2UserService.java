package org.springsecurity.oauth.handson.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springsecurity.oauth.handson.dto.OAuthUserProfile;
import org.springsecurity.oauth.handson.properties.OAuth2ProfileProperties;
import org.springsecurity.oauth.handson.properties.OAuth2ProfileProperties.ProfileAttributes;
import org.springsecurity.oauth.handson.service.UserAccountService;

import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class OAuth2UserService extends DefaultOAuth2UserService {

    private final UserAccountService userAccountService;
    private final OAuth2ProfileProperties profileProperties;

    @Override
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User oauth2User = super.loadUser(userRequest);
        String provider = userRequest.getClientRegistration().getRegistrationId();
        ProfileAttributes attributes = profileProperties.getProfileAttributes().get(provider);
        if (attributes == null) {
            throw new OAuth2AuthenticationException(new OAuth2Error(
                    "missing_profile_attribute_mapping",
                    "No OAuth2 profile attribute mapping is configured for provider " + provider,
                    null));
        }

        OAuthUserProfile profile = OAuthUserProfile.builder()
                .provider(provider)
                .providerUserId(oauth2User.getName())
                .email(readAttribute(oauth2User.getAttributes(), attributes.email()))
                .fullName(readAttribute(oauth2User.getAttributes(), attributes.fullName()))
                .pictureUrl(readAttribute(oauth2User.getAttributes(), attributes.pictureUrl()))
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

    private String readAttribute(Map<String, Object> userAttributes, String attributePath) {
        if (attributePath == null || attributePath.isBlank()) {
            return null;
        }

        Object value = userAttributes;
        for (String pathSegment : attributePath.split("\\.")) {
            if (!(value instanceof Map<?, ?> nestedAttributes)) {
                return null;
            }
            value = nestedAttributes.get(pathSegment);
            if (value == null) {
                return null;
            }
        }
        return value.toString();
    }
}
