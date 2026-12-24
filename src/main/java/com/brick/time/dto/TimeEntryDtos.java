package com.brick.time.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public final class TimeEntryDtos {

    private TimeEntryDtos() {}

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SaveTimeEntryRequest {
        private LocalDate entryDate;
        private Integer durationMinutes;
        private LocalTime startTime;
        private LocalTime endTime;
        private UUID projectId;
        private Boolean clearProject;
        private UUID taskId;
        private Boolean clearTask;
        private String note;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TimeEntryResponse {
        private UUID id;
        private LocalDate entryDate;
        private Integer durationMinutes;
        private LocalTime startTime;
        private LocalTime endTime;
        private UUID projectId;
        private String projectName;
        private UUID taskId;
        private String taskTitle;
        private String note;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProjectTimeGroup {
        private UUID projectId;
        private String projectName;
        private int totalMinutes;
        private List<TimeEntryResponse> entries;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DailyTimeTotal {
        private LocalDate date;
        private int totalMinutes;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TimeLogSummaryResponse {
        private String view;
        private LocalDate startDate;
        private LocalDate endDate;
        private LocalDate today;
        private int totalMinutes;
        private List<DailyTimeTotal> dailyTotals;
        private List<ProjectTimeGroup> groups;
        private List<TimeEntryResponse> entries;
        private boolean personal;
    }
}
