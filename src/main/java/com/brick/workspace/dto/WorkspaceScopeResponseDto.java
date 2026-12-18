package com.brick.workspace.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkspaceScopeResponseDto {
    private UUID organizationId;
    private String organizationName;
    private String accessLevel; // ORGANIZATION | DEPARTMENT | TEAM | SELF
    private String effectiveRoleLabel;
    private boolean canSelectDepartment;
    private boolean canSelectTeam;
    private boolean canViewEmployees;
    private boolean canViewDepartments;
    private boolean canViewTeams;
    private boolean canManageRoles;
    private boolean canViewStructure;
    private boolean canManageInvitations;
    private ScopeSelectionDto defaultScope;
    private List<DepartmentNodeDto> departments;
    private List<ScopeOptionDto> availableScopes;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ScopeSelectionDto {
        private String scopeType; // ORGANIZATION | DEPARTMENT | TEAM | SELF
        private UUID departmentId;
        private UUID teamId;
        private String label;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DepartmentNodeDto {
        private UUID id;
        private String name;
        private List<TeamNodeDto> teams;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TeamNodeDto {
        private UUID id;
        private UUID departmentId;
        private String departmentName;
        private String code;
        private String name;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ScopeOptionDto {
        private String scopeType;
        private UUID departmentId;
        private UUID teamId;
        private String label;
    }
}
