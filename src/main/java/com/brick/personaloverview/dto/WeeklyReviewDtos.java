package com.brick.personaloverview.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class WeeklyReviewDtos {

    private WeeklyReviewDtos() {}

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WeeklyReviewResponse {
        private String isoWeek;
        private LocalDate weekStart;
        private LocalDate weekEnd;
        private LocalDate nextWeekStart;
        private LocalDate nextWeekEnd;
        private String timezone;
        private boolean dismissed;
        private int completedTasksCount;
        private int totalLoggedMinutes;
        private List<TaskItem> completedTasks;
        private List<ProjectTimeSummary> hoursPerProject;
        private List<HealthChangeItem> healthChanges;
        private List<TaskItem> carriedOverTasks;
        private ChecklistCompletionSummary checklistCompletion;
        private List<DeadlineItem> nextWeekDeadlines;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PersonalStatsResponse {
        private String period;
        private LocalDate fromDate;
        private LocalDate toDate;
        private String timezone;
        private int tasksCompleted;
        private int tasksInReview;
        private int totalLoggedMinutes;
        private List<ProjectTimeSummary> timePerProject;
        private List<ProjectHealthItem> projectsAtRisk;
        private ChecklistCompletionSummary checklistCompletion;
        private List<DeadlineItem> upcomingDeadlines;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskItem {
        private UUID id;
        private String title;
        private String status;
        private String priority;
        private String kanbanColumn;
        private UUID projectId;
        private String projectName;
        private LocalDate dueDate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProjectTimeSummary {
        private UUID projectId;
        private String projectName;
        private int minutes;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HealthChangeItem {
        private UUID projectId;
        private String projectName;
        private String previousStatus;
        private String newStatus;
        private Integer previousScore;
        private int newScore;
        private String reason;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProjectHealthItem {
        private UUID projectId;
        private String projectName;
        private String health;
        private String status;
        private LocalDate dueDate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChecklistCompletionSummary {
        private int runsCount;
        private int totalItems;
        private int completedItems;
        private int completionPercent;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DeadlineItem {
        private String type; // TASK, MILESTONE, PROJECT
        private UUID id;
        private String title;
        private String projectName;
        private LocalDate dueDate;
    }
}
