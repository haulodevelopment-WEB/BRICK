package com.brick.security.dto;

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
public class PlatformSupportGrantDto {
    private UUID id;
    private UUID platformUserId;
    private String platformUserName;
    private String platformUserEmail;
    private UUID organizationId;
    private String organizationName;
    private UUID grantedByUserId;
    private String grantedByName;
    private String reason;
    private boolean active;
    private Instant expiresAt;
    private Instant createdAt;
}
