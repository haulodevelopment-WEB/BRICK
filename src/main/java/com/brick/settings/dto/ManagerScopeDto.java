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
public class ManagerScopeDto {
    private UUID id;
    private UUID userId;
    private UUID employeeId;
    private String managerName;
    private String managerEmail;
    private String managerInitials;
    private String scopeType;
    private UUID targetId;
    private String targetName;
    private boolean canManageWork;
    private boolean canApproveRequests;
    private boolean canViewAttendance;
    private Instant createdAt;
}
