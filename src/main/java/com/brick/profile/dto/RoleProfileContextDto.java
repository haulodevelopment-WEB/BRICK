package com.brick.profile.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Unified role-specific operational context DTOs for My Profile dynamic role tabs:
 * My Team, My Department, Organization Performance, and HR / Operations.
 */
public final class RoleProfileContextDto {

    private RoleProfileContextDto() {}

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TeamRoleContextDto {
        private boolean canManageAnyTeam;
        private int teamCount;
        private int totalMembers;
        private int activeProjects;
        private int totalTasks;
        private int completedTasks;
        private int overdueTasks;
        private Double completionRatePercent;
        private List<TeamLeadershipSummaryDto> teams;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TeamLeadershipSummaryDto {
        private UUID teamId;
        private String teamCode;
        private String teamName;
        private String departmentName;
        private String myRoleInTeam;
        private boolean leader;
        private Instant leadSince;
        private String teamLeadName;
        private String assistantLeadName;
        private int memberCount;
        private int activeProjectsCount;
        private int totalTasksCount;
        private int completedTasksCount;
        private int overdueTasksCount;
        private Double completionRatePercent;
        private List<MemberWorkloadRowDto> memberWorkload;
        private List<RoleActivitySummaryDto> recentActivity;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MemberWorkloadRowDto {
        private UUID employeeId;
        private String fullName;
        private String memberRole;
        private int assignedTasks;
        private int openTasks;
        private int completedTasks;
        private int overdueTasks;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DepartmentRoleContextDto {
        private boolean canManageDepartment;
        private int departmentsCount;
        private int totalMembers;
        private int totalTeams;
        private int activeProjects;
        private int completedTasks;
        private int overdueTasks;
        private Double completionRatePercent;
        private List<DepartmentScopeSummaryDto> departments;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DepartmentScopeSummaryDto {
        private UUID departmentId;
        private String departmentCode;
        private String departmentName;
        private String departmentHeadName;
        private String myRoleInDepartment;
        private int memberCount;
        private int teamCount;
        private int activeProjectsCount;
        private int totalTasksCount;
        private int completedTasksCount;
        private int overdueTasksCount;
        private Double completionRatePercent;
        private List<DepartmentTeamRowDto> teams;
        private List<RoleActivitySummaryDto> recentActivity;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DepartmentTeamRowDto {
        private UUID teamId;
        private String teamName;
        private String teamLeadName;
        private int memberCount;
        private int openTasksCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrganizationRoleContextDto {
        private String organizationName;
        private String scopeLabel;
        private boolean orgWide;
        private boolean canManageOrganization;
        private long departmentsCount;
        private long teamsCount;
        private long employeesCount;
        private long activeProjectsCount;
        private long completedProjectsCount;
        private long totalTasksCount;
        private long completedTasksCount;
        private Double onTimeCompletionRate;
        private long pendingInvitationsCount;
        private long pendingTimesheetsCount;
        private List<LeadershipAssignmentSummaryDto> leadershipAssignments;
        private List<RoleActivitySummaryDto> recentActivity;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LeadershipAssignmentSummaryDto {
        private String level;
        private String unitName;
        private String leaderName;
        private String roleLabel;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HrRoleContextDto {
        private long activeEmployeesCount;
        private long suspendedEmployeesCount;
        private long deactivatedEmployeesCount;
        private long pendingInvitationsCount;
        private long presentTodayCount;
        private long onLeaveTodayCount;
        private List<HrEmployeeSummaryDto> employees;
        private List<RoleActivitySummaryDto> recentLifecycleActivity;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HrEmployeeSummaryDto {
        private UUID employeeId;
        private String employeeCode;
        private String fullName;
        private String departmentName;
        private String jobTitle;
        private String status;
        private LocalDate joiningDate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RoleActivitySummaryDto {
        private UUID id;
        private String summary;
        private String actorName;
        private String category;
        private Instant timestamp;
    }
}
