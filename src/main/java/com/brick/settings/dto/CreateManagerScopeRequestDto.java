package com.brick.settings.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateManagerScopeRequestDto {
    private UUID userId;
    private UUID employeeId;
    private String scopeType;
    private UUID targetId;
    private Boolean canManageWork;
    private Boolean canApproveRequests;
    private Boolean canViewAttendance;
}
