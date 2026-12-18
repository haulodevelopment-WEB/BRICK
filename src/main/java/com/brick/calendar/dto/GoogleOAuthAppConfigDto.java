package com.brick.calendar.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GoogleOAuthAppConfigDto {
    private boolean configured;
    private String source; // ORGANIZATION_DB | SERVER_ENV | NONE
    private boolean canManage;
    private String clientId;
    private boolean hasClientSecret;
    private String maskedClientSecret;
    private String redirectUri;
    private String defaultRedirectUri;
    private Instant updatedAt;
}
