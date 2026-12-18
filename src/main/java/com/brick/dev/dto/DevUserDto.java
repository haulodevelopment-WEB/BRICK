package com.brick.dev.dto;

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
public class DevUserDto {
    private UUID id;
    private String fullName;
    private String email;
    private String role;
    private String hierarchyRole;
    private String displayRole;
    private String departmentName;
    private String teamName;
    private String organizationName;
    private UUID organizationId;
    private String status;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant lastLoginAt;
    private Instant lastPasswordChangedAt;
    private boolean passwordKnown;
    private String unhashedPasswordNote;
}
