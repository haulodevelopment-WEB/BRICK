package com.brick.team.dto;

import lombok.*;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeamListingResponseDto {
    private SummaryStats summary;
    private List<TeamDto> items;
    private long totalElements;
    private int totalPages;
    private int page;
    private int size;
    private boolean canCreateTeam;
    private boolean canViewAllTeamsTab;
    private boolean canViewArchivedTab;
    private boolean canViewSettingsTab;
    private boolean canManageDepartments;
    private String effectiveRoleLabel;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SummaryStats {
        private long totalTeams;
        private long activeTeams;
        private long totalTeamMembers;
        private long teamsWithoutLead;
        private long activeProjectCount;
        private long openTasksCount;
    }
}
