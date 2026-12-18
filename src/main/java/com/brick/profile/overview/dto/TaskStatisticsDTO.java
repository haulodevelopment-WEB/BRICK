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
public class TaskStatisticsDTO {

    private long totalAssignedTasks;
    private long tasksCompleted;
    private long tasksInProgress;
    private long pendingTasks;
    private long blockedTasks;
    private long overdueTasks;
    private long tasksAwaitingReview;
    private long reopenedTasks;
    private long cancelledTasks;
    private long completionCyclesCount;

    private long onTimeTasks;
    private long delayedTasks;

    private Double averageElapsedDays;     // nullable -> N/A
    private Double averageTrackedHours;    // nullable -> N/A
    private Double averageDelayDays;       // nullable -> N/A
    private Double onTimeTaskRate;         // nullable -> N/A
    private Double taskCompletionRate;     // nullable -> N/A
    private Double reviewApprovalRate;     // nullable -> N/A
    private Double reworkRate;             // nullable -> N/A

    private StatusDistributionDto statusDistribution;
    private List<CompletedTaskRecordDto> completedTasks;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StatusDistributionDto {
        private long completed;
        private long inProgress;
        private long overdue;
        private long pending;
        private long blocked;
        private long awaitingReview;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CompletedTaskRecordDto {
        private UUID id;
        private String taskCode;
        private String title;
        private UUID projectId;
        private String projectName;
        private String priority;
        private Instant startedAt;
        private Instant completedAt;
        private LocalDate completedOn;
        private LocalDate dueDate;
        private Double elapsedDays;
        private long trackedMinutes;
        private String deliveryStatus; // ON_TIME, DELAYED, NO_DEADLINE
        private Long delayDays;
    }
}
