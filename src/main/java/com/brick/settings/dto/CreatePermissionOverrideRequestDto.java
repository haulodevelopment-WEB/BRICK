package com.brick.settings.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreatePermissionOverrideRequestDto {
    private UUID userId;
    private UUID employeeId;
    private String moduleName;
    private String actionName;
    private String effect;
    private String scopeType;
    private UUID scopeId;
    private Instant expiresAt;
    private String reason;
}
