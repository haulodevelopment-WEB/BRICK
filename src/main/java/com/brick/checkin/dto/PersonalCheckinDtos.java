package com.brick.checkin.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class PersonalCheckinDtos {

    private PersonalCheckinDtos() {}

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SavePersonalCheckinRequest {
        private String workCompleted;
        private String workPlanned;
        private String blockers;
        private String moodTag;
        private Integer totalWorkMinutes;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CheckinBlockerToTaskRequest {
        private String title;
        private String blockerReason;
        private UUID projectId;
        private String priority;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PersonalCheckinEntryDto {
        private UUID id;
        private LocalDate updateDate;
        private String status;
        private String workCompleted;
        private String workPlanned;
        private String blockers;
        private String moodTag;
        private Integer totalWorkMinutes;
        private boolean late;
        private Instant submittedAt;
        private Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PersonalCheckinTodayResponse {
        private boolean enabled;
        private String reminderTime;
        private LocalDate today;
        private PersonalCheckinEntryDto entry;
    }
}
