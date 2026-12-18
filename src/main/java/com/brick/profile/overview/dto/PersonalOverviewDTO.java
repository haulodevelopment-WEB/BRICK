package com.brick.profile.overview.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PersonalOverviewDTO {

    private ReportingPeriodDto reportingPeriod;
    private SummaryCardsDto cards;
    private ProjectStatisticsDTO projectStats;
    private TaskStatisticsDTO taskStats;
    private TimeStatisticsDTO timeStats;
    private PerformanceTrendDTO trends;
    private UpcomingWorkloadDto upcomingWorkload;
    private FilterOptionsDto filterOptions;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReportingPeriodDto {
        private String periodKey;
        private String label;
        private LocalDate fromDate;
        private LocalDate toDate;
        private String timezone;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SummaryCardsDto {
        private long projectsCompleted;
        private long tasksCompleted;
        private long totalTrackedMinutes;
        private Double averageProjectCompletionDays; // nullable -> N/A
        private Double averageTaskCompletionHours;   // nullable -> N/A
        private Double onTimeCompletionRate;         // nullable -> N/A
        private long deadlineItemsTotal;
        private long deadlineItemsOnTime;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpcomingWorkloadDto {
        private long tasksDueNext7Days;
        private long tasksDueNext30Days;
        private long projectsDueNext30Days;
        private long milestonesDueNext30Days;
        private long upcomingMeetingsNext7Days;
        private List<WorkloadItemDto> items;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkloadItemDto {
        private UUID id;
        private String itemType; // TASK, PROJECT, MILESTONE, MEETING
        private String title;
        private String subtitle;
        private LocalDate dueDate;
        private String priority;
        private String url;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FilterOptionsDto {
        private List<ProjectFilterOption> projects;
        private List<TaskFilterOption> assignableTasks;
        private String departmentName;
        private List<String> teamNames;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProjectFilterOption {
        private UUID id;
        private String name;
        private String projectCode;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskFilterOption {
        private UUID id;
        private String title;
        private UUID projectId;
        private String projectName;
    }
}
