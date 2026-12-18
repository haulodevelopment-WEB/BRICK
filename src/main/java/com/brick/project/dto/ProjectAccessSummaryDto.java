package com.brick.project.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectAccessSummaryDto {
    private UUID projectId;
    private String projectCode;
    private String projectName;
    private String description;
    private String status;
    private String priority;
    private LocalDate startDate;
    private LocalDate dueDate;
    private String visibilityScope;
    private String accessPolicy;
    private String callerAccessMode; // FULL | LIMITED_TASK_ONLY
    private boolean canEditProject;
    private boolean canManageAccess;
    private boolean canManageMembers;
    private boolean canChangeLead;
    private boolean canTransferTeam;

    private UUID departmentId;
    private String departmentName;
    private String departmentCode;
    private String departmentStatus;
    private String departmentDescription;
    private UUID primaryTeamId;
    private String primaryTeamName;
    private UUID projectOwnerId;
    private String projectOwnerName;
    private UUID projectLeadId;
    private String projectLeadName;

    @Builder.Default
    private List<LeaderContactDto> leadershipContacts = new java.util.ArrayList<>();
    private List<AssignedTeamDto> assignedTeams;
    private List<MemberAccessDto> teamMembers;
    private List<MemberAccessDto> explicitMembers;
    private List<AccessGrantDto> accessGrants;
    private List<TaskAccessGrantDto> taskAccessGrants;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LeaderContactDto {
        private String roleLabel;
        private String unitType;
        private String unitName;
        private UUID userId;
        private UUID employeeId;
        private String fullName;
        private String initials;
        private String email;
        private String jobTitle;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AssignedTeamDto {
        private UUID teamId;
        private String teamCode;
        private String teamName;
        private UUID departmentId;
        private String departmentName;
        private boolean primary;
        private String teamLeadName;
        private UUID teamLeadUserId;
        private String teamLeadEmail;
        private String assistantTeamLeadName;
        private UUID assistantTeamLeadUserId;
        private String assistantTeamLeadEmail;
        private long memberCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MemberAccessDto {
        private UUID memberId;
        private UUID userId;
        private String fullName;
        private String email;
        private String initials;
        private String role;
        private String status;
        private String sourceType;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AccessGrantDto {
        private UUID id;
        private String granteeType; // TEAM | USER
        private UUID granteeId;
        private String granteeName;
        private String granteeSub;
        private String accessScope; // FULL_COLLABORATION | LIMITED_COLLABORATION
        private String permissionLevel; // VIEWER | CONTRIBUTOR | MANAGER
        private UUID permissionSetId;
        private String permissionSetName;
        private String grantedByName;
        private String reason;
        private Instant validFrom;
        private Instant validUntil;
        private String status;
        private Instant createdAt;
        private List<UUID> grantedTaskIds;
        private List<UUID> grantedDocumentIds;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskAccessGrantDto {
        private UUID id;
        private UUID grantId;
        private UUID taskId;
        private String taskCode;
        private String taskTitle;
        private String granteeType;
        private UUID granteeId;
        private String granteeName;
        private boolean canEdit;
        private boolean canComment;
        private boolean canViewAttachments;
        private String status;
        private Instant createdAt;
    }
}
