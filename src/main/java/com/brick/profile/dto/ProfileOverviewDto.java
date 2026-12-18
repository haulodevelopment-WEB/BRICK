package com.brick.profile.dto;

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
public class ProfileOverviewDto {

    private WorkStatsDto stats;
    private List<ProfileProjectItemDto> currentProjects;
    private List<ProfileScheduleItemDto> upcomingSchedule;
    private List<ProfileActivityItemDto> recentActivity;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkStatsDto {
        private long assignedProjects;
        private long assignedTasks;
        private long completedTasks;
        private long upcomingMeetings;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileProjectItemDto {
        private UUID id;
        private String projectCode;
        private String name;
        private String ownerName;
        private String teamName;
        private String role;
        private String status;
        private Integer progress;
        private LocalDate dueDate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileScheduleItemDto {
        private UUID id;
        private String itemType; // MEETING, TASK, MILESTONE, LEAVE, EVENT
        private String title;
        private LocalDate date;
        private String timeRange;
        private String subtitle;
        private String url;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileActivityItemDto {
        private UUID id;
        private String title;
        private String description;
        private String category;
        private String projectName;
        private Instant timestamp;
        private String url;
    }
}
