package com.brick.employee.dto;

import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmployeeProfileResponseDto {
    private EmployeeDto profile;
    private String viewerRelationship;
    private String operationalRole;
    private String operationalRoleLabel;
    private Integer accessLevel;
    private String accessLevelLabel;
    private String accessRoleCode;
    private String accessRoleName;
    private OrganizationInfo organizationInfo;
    private List<EmployeeTeamMembershipDto> teams;
    private List<EmployeeProjectSummaryDto> projects;
    private List<EmployeeTaskItemDto> tasks;
    private List<EmployeeActivityItemDto> activity;
    private List<EmployeeTransferHistoryDto> transferHistory;
    private List<DepartmentMembershipHistoryDto> departmentHistory;
    private List<EmployeeResponsibilityDto> responsibilities;
    private List<EmployeeSharedDocumentDto> documents;
    private WorkSummary workSummary;
    private FieldVisibility fieldVisibility;
    private Capabilities capabilities;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrganizationInfo {
        private UUID organizationId;
        private String organizationName;
        private String organizationRole;
        private UUID primaryDepartmentId;
        private String primaryDepartmentName;
        private String departmentRole;
        private String reportingManagerName;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EmployeeTeamMembershipDto {
        private UUID teamId;
        private String teamCode;
        private String teamName;
        private UUID departmentId;
        private String departmentName;
        private String memberRole;
        private String status;
        private LocalDate joinedDate;
        private Instant leftAt;
        private boolean teamLead;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EmployeeProjectSummaryDto {
        private UUID projectId;
        private String projectCode;
        private String projectName;
        private String teamName;
        private String role;
        private String status;
        private String priority;
        private LocalDate dueDate;
        private Integer progress;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EmployeeTaskItemDto {
        private UUID taskId;
        private String title;
        private String projectName;
        private String priority;
        private String status;
        private LocalDate dueDate;
        private boolean blocked;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EmployeeActivityItemDto {
        private UUID id;
        private String eventType;
        private String title;
        private String summary;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EmployeeTransferHistoryDto {
        private UUID id;
        private String fromDepartmentName;
        private String toDepartmentName;
        private LocalDate effectiveDate;
        private String reason;
        private String additionalNotes;
        private String previousJobTitle;
        private String newJobTitle;
        private String departmentRole;
        private String teamAction;
        private String transferredByName;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DepartmentMembershipHistoryDto {
        private UUID id;
        private UUID departmentId;
        private String departmentName;
        private String departmentRole;
        private String membershipStatus;
        private boolean primary;
        private Instant joinedAt;
        private Instant leftAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkSummary {
        private long totalProjects;
        private long completedProjects;
        private long activeProjects;
        private long totalTasks;
        private long completedTasks;
        private long pendingTasks;
        private long overdueTasks;
        private Double onTimeCompletionRate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FieldVisibility {
        private boolean self;
        private boolean emailVisible;
        private boolean phoneVisible;
        private boolean bioVisible;
        private boolean dateOfBirthVisible;
        private boolean addressVisible;
        private boolean emergencyContactVisible;
        private boolean performanceVisible;
        private boolean documentsVisible;
        private boolean workDetailsVisible;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Capabilities {
        private boolean canManage;
        private boolean canTransfer;
        private boolean canChangeStatus;
        private boolean canManageTeams;
    }
}
