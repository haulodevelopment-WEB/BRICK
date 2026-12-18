package com.brick.project.dto;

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
public class ProjectTransferPreviewDto {
    private UUID projectId;
    private String projectName;
    private UUID currentDepartmentId;
    private String currentDepartmentName;
    private UUID currentTeamId;
    private String currentTeamName;
    private UUID currentLeadUserId;
    private String currentLeadName;

    private UUID targetDepartmentId;
    private String targetDepartmentName;
    private UUID targetTeamId;
    private String targetTeamName;
    private UUID recommendedLeadUserId;
    private String recommendedLeadName;

    private boolean leadEligibleInTargetTeam;
    private boolean requiresLeadSelection;
    private int openTasksCount;
    private int activeGrantsCount;

    private List<AffectedUserDto> usersLosingAccess;
    private List<AffectedUserDto> usersGainingAccess;
    private List<AffectedUserDto> targetTeamCandidates;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AffectedUserDto {
        private UUID userId;
        private String fullName;
        private String role;
        private String jobTitle;
    }
}
