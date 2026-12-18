package com.brick.inbox.dto;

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
public class DeadlinesOverviewDto {

    private String timezone;
    private LocalDate currentDate;
    private Counts counts;
    private List<DeadlineEntryDto> overdue;
    private List<DeadlineEntryDto> dueToday;
    private List<DeadlineEntryDto> upcoming7Days;
    private List<DeadlineEntryDto> next30Days;
    private List<DeadlineEntryDto> completed;
    private List<DeadlineEntryDto> rescheduled;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Counts {
        private int overdue;
        private int dueToday;
        private int upcoming7Days;
        private int next30Days;
        private int completed;
        private int rescheduled;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DeadlineEntryDto {
        private String entityType; // PROJECT, TASK, MILESTONE
        private UUID entityId;
        private UUID projectId;
        private String projectName;
        private UUID departmentId;
        private String departmentName;
        private UUID teamId;
        private String teamName;
        private UUID assigneeUserId;
        private String assigneeName;
        private String title;
        private String subtitle;
        private String priority;
        private String status;
        private LocalDate startDate;
        private LocalDate dueDate;
        private LocalDate rescheduledFromDate;
        private Instant completedAt;
        private long daysRemaining;
        private String timeRemainingLabel;
        private String bucket;
        private String actionUrl;
        private String secondaryUrl;
    }
}
