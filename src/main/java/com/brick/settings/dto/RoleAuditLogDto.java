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
public class RoleAuditLogDto {
    private UUID id;
    private String actorName;
    private String actorEmail;
    private String actorRole;
    private String action;
    private String entityType;
    private UUID entityId;
    private String beforeState;
    private String afterState;
    private String reason;
    private Instant createdAt;
}
