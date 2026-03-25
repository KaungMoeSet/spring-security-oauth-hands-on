package org.springsecurity.oauth.handson.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.Set;

@Data
@Builder
public class OAuthUserProfile {
    private String provider;
    private String providerUserId;
    private String email;
    private String fullName;
    private String pictureUrl;
    private String accessTokenValue;
    private Instant accessTokenExpiresAt;
    private Set<String> accessTokenScopes;
}
