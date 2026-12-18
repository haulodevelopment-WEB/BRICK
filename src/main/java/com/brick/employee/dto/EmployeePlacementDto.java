package com.brick.employee.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class EmployeePlacementDto {

    private EmployeePlacementDto() {
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TeamPlacementItemDto {
        private UUID teamId;
        private String teamName;
        private String memberRole;
        private boolean teamLead;
        private UUID teamLeadEmployeeId;
        private UUID teamLeadUserId;
        private String teamLeadName;
        private String teamLeadJobTitle;
        private Integer teamLeadLevel;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrganizationPlacementResponseDto {
        private UUID employeeId;
        private UUID userId;
        private String employeeIdNumber;
        private String fullName;
        private String initials;
        private String email;
        private String jobTitle;
        private String status;

        private Integer accessLevel;
        private String accessLevelLabel;
        private String accessRoleCode;
        private String accessRoleName;
        private String roleType;
        private String roleTitle;

        private UUID departmentId;
        private String departmentName;
        private UUID departmentHeadEmployeeId;
        private String departmentHeadName;
        private String departmentHeadJobTitle;
        private Integer departmentHeadLevel;

        private List<TeamPlacementItemDto> teams;
        private UUID primaryTeamId;
        private String primaryTeamName;
        private UUID teamLeadEmployeeId;
        private String teamLeadName;
        private String teamLeadJobTitle;
        private Integer teamLeadLevel;

        private UUID organizationOwnerEmployeeId;
        private String organizationOwnerName;
        private String organizationOwnerJobTitle;
        private Integer organizationOwnerLevel;

        private UUID reportingManagerEmployeeId;
        private UUID reportingManagerUserId;
        private String reportingManagerName;
        private String reportingManagerJobTitle;
        private String reportingManagerRoleName;
        private Integer reportingManagerLevel;

        private boolean unassigned;
        private boolean canChangeRole;
        private boolean canChangeDepartment;
        private boolean canChangeReportingManager;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HierarchyChainNodeDto {
        private UUID employeeId;
        private UUID userId;
        private String fullName;
        private String initials;
        private String jobTitle;
        private Integer accessLevel;
        private String accessLevelLabel;
        private String accessRoleName;
        private String relationLabel; // Owner, Department Head, Team Lead, Reporting Manager, Selected Employee
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReportingHistoryItemDto {
        private UUID id;
        private String managerName;
        private String relationshipType;
        private String status;
        private Instant effectiveFrom;
        private Instant effectiveUntil;
        private String createdByName;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EmployeeReportingHierarchyDto {
        private UUID employeeId;
        private String employeeName;
        private List<HierarchyChainNodeDto> chain;
        private List<HierarchyChainNodeDto> directReports;
        private List<ReportingHistoryItemDto> history;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChangeReportingManagerRequestDto {
        private UUID reportingManagerId;
        private String relationshipType;
        private String reason;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChangeEmployeeRoleRequestDto {
        private UUID roleId;
        private String reason;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChangePrimaryDepartmentRequestDto {
        private UUID departmentId;
        private String teamAction;
        private String reason;
    }

    // Organizational Hierarchy Tree (/api/workspace/organization-hierarchy)
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HierarchyEmployeeLeafDto {
        private UUID employeeId;
        private UUID userId;
        private String employeeIdNumber;
        private String fullName;
        private String initials;
        private String jobTitle;
        private Integer accessLevel;
        private String accessLevelLabel;
        private String accessRoleName;
        private String placementRoleLabel; // Lead, Member, Dept Head, Admin, Owner
        private String status;
        private String cardTheme;
        private String avatarUrl;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HierarchyTeamNodeDto {
        private UUID teamId;
        private String teamName;
        private String teamCode;
        private HierarchyEmployeeLeafDto teamLead;
        private int memberCount;
        private List<HierarchyEmployeeLeafDto> members;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HierarchyDepartmentNodeDto {
        private UUID departmentId;
        private String departmentName;
        private String subtitle;
        private HierarchyEmployeeLeafDto departmentHead;
        private int teamCount;
        private int memberCount;
        private List<HierarchyTeamNodeDto> teams;
        private List<HierarchyEmployeeLeafDto> directMembers;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrganizationHierarchyResponseDto {
        private UUID organizationId;
        private String organizationName;
        private HierarchyEmployeeLeafDto owner;
        private List<HierarchyEmployeeLeafDto> owners;
        private List<HierarchyEmployeeLeafDto> orgAdmins;
        private List<HierarchyDepartmentNodeDto> departments;
        private List<HierarchyEmployeeLeafDto> unassignedEmployees;
        private int visibleEmployeeCount;
        private int visibleDepartmentCount;
        private int visibleTeamCount;
    }
}
