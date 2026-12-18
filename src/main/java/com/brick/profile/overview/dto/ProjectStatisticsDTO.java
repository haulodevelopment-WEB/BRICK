package com.brick.profile.overview.dto;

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
public class ProjectStatisticsDTO {

    private long totalProjectsAssigned;
    private long projectsCompleted;
    private long projectsInProgress;
    private long projectsOverdue;
    private long projectsOnHold;
    private long projectsCancelled;
    private long onTimeProjects;
    private long delayedProjects;
    private long milestonesCompleted;

    private Double averageCompletionDays;      // nullable -> N/A when no valid completed projects
    private Double averageTrackedProjectHours; // nullable -> N/A when no approved project hours
    private Double averageDelayDays;           // nullable -> N/A when no delayed projects
    private Double onTimeRate;                 // nullable -> N/A when no deadline-bound completed projects
    private Double completionRate;             // nullable -> N/A when no eligible non-cancelled projects

    private List<CompletedProjectRecordDto> completedProjects;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CompletedProjectRecordDto {
        private UUID id;
        private String projectCode;
        private String name;
        private LocalDate startedOn;
        private Instant completedAt;
        private LocalDate completedOn;
        private LocalDate dueDate;
        private Double durationDays;
        private long trackedMinutes;
        private String deliveryStatus; // ON_TIME, DELAYED, NO_DEADLINE
        private Long delayDays;
        private String teamName;
    }
}
