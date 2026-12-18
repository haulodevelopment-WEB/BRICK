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
public class UserPermissionOverrideDto {
    private UUID id;
    private UUID userId;
    private UUID employeeId;
    private String userName;
    private String userEmail;
    private String moduleName;
    private String actionName;
    private String effect;
    private String scopeType;
    private UUID scopeId;
    private String scopeTargetName;
    private String reason;
    private String grantedByName;
    private Instant expiresAt;
    private Instant createdAt;
}
