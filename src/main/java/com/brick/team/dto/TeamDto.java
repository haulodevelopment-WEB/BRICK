package com.brick.team.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeamDto {

    private UUID id;
    private String name;
    private String code;
    private String description;
    private UUID departmentId;
    private String departmentCode;
    private String departmentName;
    private String category;
    private String status;
    private String icon;
    private String logoUrl;
    private String visibility;
    private UUID teamLeadId;
    private String teamLeadName;
    private String teamLeadInitials;
    private String teamLeadJobTitle;
    private UUID assistantTeamLeadId;
    private String assistantTeamLeadName;
    private UUID reportingManagerId;
    private String reportingManagerName;
    private int memberCount;
    private int projectCount;
    private int openTaskCount;
    private boolean myTeam;
    private String currentUserRole;
    private List<TeamMemberDto> members;
    private List<String> permissions;
    private List<TeamLeadHistoryDto> leadHistory;
    private List<TeamActivityDto> recentActivity;
    private Capabilities capabilities;
    private Instant archivedAt;
    private Instant createdAt;
    private String createdByName;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Capabilities {
        private boolean canView;
        private boolean canEdit;
        private boolean canManageMembers;
        private boolean canAssignTasks;
        private boolean canChangeLead;
        private boolean canTransfer;
        private boolean canArchive;
        private boolean canEditSettings;
        private boolean canEditPermissions;
        private boolean canViewReports;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TeamLeadHistoryDto {
        private UUID id;
        private UUID leadEmployeeId;
        private String leadName;
        private String leadInitials;
        private String roleType;
        private boolean active;
        private String assignedByName;
        private Instant assignedAt;
        private Instant endedAt;
        private String changeReason;
    }
}
