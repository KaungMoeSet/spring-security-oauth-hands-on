package org.springsecurity.oauth.handson.properties;

import lombok.Getter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.LinkedHashMap;
import java.util.Map;

@Configuration
@ConfigurationProperties(prefix = "app.oauth2")
@Getter
public class OAuth2ProfileProperties {

    private final Map<String, ProfileAttributes> profileAttributes = new LinkedHashMap<>();

    public record ProfileAttributes(
        String email,
        String fullName,
        String pictureUrl
    ) { }
}
