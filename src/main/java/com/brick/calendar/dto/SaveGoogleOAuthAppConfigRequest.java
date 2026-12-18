package com.brick.calendar.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SaveGoogleOAuthAppConfigRequest {
    private String clientId;
    private String clientSecret;
    private String redirectUri;
}
