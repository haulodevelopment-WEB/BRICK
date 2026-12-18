package com.brick.workspace.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkspaceOverviewDto {

    private OrganizationSummaryDto organization;
    @Builder.Default
    private List<OrganizationOptionDto> availableOrganizations = new ArrayList<>();
    private DateRangeDto dateRange;
    private SummaryDto summary;
    @Builder.Default
    private List<DepartmentDistributionItemDto> departmentDistribution = new ArrayList<>();
    @Builder.Default
    private List<TeamDistributionItemDto> teamDistribution = new ArrayList<>();
    @Builder.Default
    private List<DepartmentOverviewRowDto> departments = new ArrayList<>();
    @Builder.Default
    private List<TeamOverviewRowDto> teams = new ArrayList<>();
    @Builder.Default
    private List<UnassignedEmployeeDto> unassignedEmployees = new ArrayList<>();
    @Builder.Default
    private List<AttentionItemDto> attentionItems = new ArrayList<>();
    @Builder.Default
    private List<ActivityItemDto> recentActivity = new ArrayList<>();
    @Builder.Default
    private List<LeaderContactDto> leadership = new ArrayList<>();
    private WorkspacePermissionsDto permissions;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LeaderContactDto {
        private String roleLabel;
        private String unitType;
        private UUID unitId;
        private String unitName;
        private UUID employeeId;
        private UUID userId;
        private String fullName;
        private String initials;
        private String email;
        private String jobTitle;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrganizationSummaryDto {
        private UUID id;
        private String name;
        private String legalName;
        private String industry;
        private String companySize;
        private String status;
        private boolean archivedOrSuspended;
        private String currentUserRole;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrganizationOptionDto {
        private UUID id;
        private String name;
        private String role;
        private String status;
        private boolean active;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DateRangeDto {
        private String rangeKey;
        private LocalDate fromDate;
        private LocalDate toDate;
        private LocalDate previousFromDate;
        private LocalDate previousToDate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SummaryDto {
        private long totalEmployees;
        private long activeEmployees;
        private long pendingInvitations;
        private long expiringInvitations;
        private long unassignedEmployees;
        private long totalDepartments;
        private long activeDepartments;
        private long totalTeams;
        private long activeTeams;
        private long activeProjects;
        private long assignedDepartmentEmployees;
        private long totalTeamMemberships;
        private long multiTeamEmployees;

        // Date-range scoped period metrics (never alter lifetime totals)
        private long newEmployeesInRange;
        private long newEmployeesPreviousRange;
        private long invitationsSentInRange;
        private long projectsCreatedInRange;
        private long projectsCreatedPreviousRange;
        private long activityChangesInRange;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DepartmentOverviewRowDto {
        private UUID id;
        private String name;
        private String code;
        private String category;
        private String status;
        private String visibility;
        private String icon;
        private String coverImageUrl;
        private UUID headEmployeeId;
        private String headName;
        private String headInitials;
        private int teamCount;
        private int activeTeamCount;
        private int employeeCount;
        private int activeProjectCount;
        private boolean canEdit;
        private boolean canManageEmployees;
        private boolean canCreateTeam;
        private boolean canArchive;
        private String detailUrl;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TeamOverviewRowDto {
        private UUID id;
        private String name;
        private String code;
        private String category;
        private String status;
        private String visibility;
        private String icon;
        private String logoUrl;
        private UUID departmentId;
        private String departmentName;
        private UUID teamLeadId;
        private UUID teamLeadUserId;
        private String teamLeadName;
        private String teamLeadInitials;
        private String teamLeadEmail;
        private int memberCount;
        private int projectCount;
        private int activeProjectCount;
        private boolean canEdit;
        private boolean canManageMembers;
        private boolean canChangeLead;
        private boolean canArchive;
        private String detailUrl;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DepartmentDistributionItemDto {
        private UUID departmentId;
        private String departmentName;
        private String departmentCode;
        private int employeeCount;
        private double sharePercent;
        private int activeTeamCount;
        private int activeProjectCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TeamDistributionItemDto {
        private UUID teamId;
        private String teamName;
        private String teamCode;
        private UUID departmentId;
        private String departmentName;
        private String teamLeadName;
        private String teamLeadInitials;
        private int memberCount;
        private int projectCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UnassignedEmployeeDto {
        private UUID employeeId;
        private String employeeIdNumber;
        private String fullName;
        private String initials;
        private String email;
        private String jobTitle;
        private String status;
        private LocalDate joiningDate;
        @Builder.Default
        private List<String> teamNames = new ArrayList<>();
        private String detailUrl;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DistributionDto {
        private long assignedEmployeesCount;
        private long unassignedEmployeesCount;
        private long totalTeamMemberships;
        private long multiTeamEmployeesCount;
        @Builder.Default
        private List<DepartmentDistributionItemDto> departmentDistribution = new ArrayList<>();
        @Builder.Default
        private List<TeamDistributionItemDto> teamDistribution = new ArrayList<>();
        @Builder.Default
        private List<UnassignedEmployeeDto> unassignedEmployees = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StructureDto {
        private UUID organizationId;
        private String organizationName;
        private String ownerName;
        private int totalDepartments;
        private int totalTeams;
        private int distinctEmployeesInTree;
        private int totalTeamMembershipsInTree;
        @Builder.Default
        private List<StructureDepartmentDto> departments = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StructureDepartmentDto {
        private UUID id;
        private String name;
        private String code;
        private String status;
        private UUID headEmployeeId;
        private UUID headUserId;
        private String headName;
        private String headInitials;
        private String headEmail;
        private int employeeCount;
        private String detailUrl;
        @Builder.Default
        private List<StructureTeamDto> teams = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StructureTeamDto {
        private UUID id;
        private String name;
        private String code;
        private String status;
        private UUID teamLeadId;
        private UUID teamLeadUserId;
        private String teamLeadName;
        private String teamLeadInitials;
        private String teamLeadEmail;
        private int memberCount;
        private int projectCount;
        private String detailUrl;
        @Builder.Default
        private List<StructureMemberDto> members = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StructureMemberDto {
        private UUID employeeId;
        private String fullName;
        private String initials;
        private String jobTitle;
        private String memberRole;
        private String primaryDepartmentName;
        private int multiTeamCount;
        private String detailUrl;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AttentionItemDto {
        private String key;
        private String severity; // ACTION_REQUIRED, NEEDS_ATTENTION, INFO
        private String title;
        private String description;
        private long count;
        private String actionLabel;
        private String actionType; // NAVIGATE, MODAL_ASSIGN_DEPT, MODAL_CREATE_TEAM
        private String targetUrl;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActivityItemDto {
        private String id;
        private String actionType;
        private String actionLabel;
        private String actorName;
        private String actorRole;
        private String targetType;
        private String targetId;
        private String targetName;
        private String details;
        private Instant timestamp;
        private String formattedTime;
        private String targetUrl;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FilterOptionDto {
        private String id;
        private String label;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActivityPageDto {
        @Builder.Default
        private List<ActivityItemDto> items = new ArrayList<>();
        private int page;
        private int size;
        private long totalElements;
        private int totalPages;
        @Builder.Default
        private List<String> availableEventTypes = new ArrayList<>();
        @Builder.Default
        private List<FilterOptionDto> availableEmployees = new ArrayList<>();
        @Builder.Default
        private List<FilterOptionDto> availableDepartments = new ArrayList<>();
        @Builder.Default
        private List<FilterOptionDto> availableTeams = new ArrayList<>();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkspacePermissionsDto {
        private String effectiveRoleLabel;
        private String statisticsScope; // FULL, AUTHORIZED, DEPARTMENT, TEAM, LIMITED
        private boolean organizationArchived;
        private boolean canViewAllDepartments;
        private boolean canViewAllTeams;
        private boolean canViewWorkforceDetails;
        private boolean canViewUnassignedEmployees;
        private boolean canViewPendingInvitations;
        private boolean canViewAttentionItems;
        private boolean canViewRecentActivity;
        private boolean canInviteEmployee;
        private boolean canAssignDepartment;
        private boolean canTransferEmployee;
        private boolean canCreateDepartment;
        private boolean canCreateTeam;
        private boolean canManageTeamMembers;
        private boolean canCreateProject;
        private boolean canManageOrganization;
    }
}
