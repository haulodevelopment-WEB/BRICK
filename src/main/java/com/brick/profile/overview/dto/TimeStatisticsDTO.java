package com.brick.profile.overview.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
public class TimeStatisticsDTO {

    // Official Approved Totals Only
    private long totalTrackedMinutes;
    private long dailyAverageMinutes;
    private long weeklyAverageMinutes;
    private long billableMinutes;
    private long nonBillableMinutes;
    private long projectMinutes;
    private long taskMinutes;
    private long meetingMinutes;
    private long otherMinutes;

    // Separate Pending / Timesheet Counts
    private long pendingMinutes;
    private long approvedTimesheetsCount;
    private long pendingTimesheetsCount;

    private List<TimeEntryItemDto> entries;
    private List<TimesheetItemDto> timesheets;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TimeEntryItemDto {
        private UUID id;
        private UUID projectId;
        private String projectName;
        private UUID taskId;
        private String taskTitle;
        private UUID meetingId;
        private String meetingTitle;
        private UUID timesheetId;
        private String activityCategory;
        private LocalDate entryDate;
        private Integer durationMinutes;
        private boolean billable;
        private String approvalStatus;
        private String description;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TimesheetItemDto {
        private UUID id;
        private LocalDate periodStart;
        private LocalDate periodEnd;
        private String status;
        private Integer totalMinutes;
        private Integer billableMinutes;
        private Instant submittedAt;
        private Instant reviewedAt;
        private String notes;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateTimeEntryRequest {
        private UUID projectId;
        private UUID taskId;
        private UUID meetingId;

        @Size(max = 30)
        private String activityCategory; // PROJECT, TASK, MEETING, OTHER

        @NotNull(message = "Entry date is required")
        private LocalDate entryDate;

        @NotNull(message = "Duration in minutes is required")
        @Min(value = 1, message = "Duration must be at least 1 minute")
        @Max(value = 1440, message = "Duration cannot exceed 1440 minutes in a day")
        private Integer durationMinutes;

        private Boolean billable;

        @Size(max = 30)
        private String approvalStatus; // PENDING (default) or APPROVED when authorized

        @Size(max = 500)
        private String description;
    }
}
