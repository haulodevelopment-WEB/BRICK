package com.brick.employee.dto;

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
public class DepartmentDto {
    private UUID id;
    private String code;
    private String name;
    private String subtitle;
    private String description;
    private UUID headEmployeeId;
    private UUID headUserId;
    private String headName;
    private String headInitials;
    private UUID assistantHeadId;
    private String assistantHeadName;
    private String visibility;
    private String status;
    private boolean allowTeamCreation;
    private int teamCount;
    private int memberCount;
    private int projectCount;
    private String createdByName;
    private Instant createdAt;
    private Instant updatedAt;
}
