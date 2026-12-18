package com.brick.calendar.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GoogleConnectInitResponseDto {
    private boolean configured;
    private boolean canManageConfig;
    private String redirectUri;
    private String authorizationUrl;
    private String state;
    private String message;
    private List<ScopeExplanationDto> scopes;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ScopeExplanationDto {
        private String scope;
        private String label;
        private String reason;
    }
}
