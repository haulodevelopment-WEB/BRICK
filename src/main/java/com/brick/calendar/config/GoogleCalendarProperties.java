package com.brick.calendar.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "brick.calendar.google")
@Getter
@Setter
public class GoogleCalendarProperties {
    private String clientId = "";
    private String clientSecret = "";
    private String redirectUri = "http://localhost:8080/api/calendar/google/callback";
    private String webhookUrl = "";
    private String authBaseUrl = "https://accounts.google.com/o/oauth2/v2/auth";
    private String tokenUrl = "https://oauth2.googleapis.com/token";
    private String revokeUrl = "https://oauth2.googleapis.com/revoke";
    private String apiBaseUrl = "https://www.googleapis.com/calendar/v3";
    private String userInfoUrl = "https://www.googleapis.com/oauth2/v2/userinfo";
    private String encryptionSecret = "";
    private String appBaseUrl = "http://localhost:8080";

    public boolean isOAuthConfigured() {
        return clientId != null && !clientId.isBlank()
                && clientSecret != null && !clientSecret.isBlank();
    }
}
