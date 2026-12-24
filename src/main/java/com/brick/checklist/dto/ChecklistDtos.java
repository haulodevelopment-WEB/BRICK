package com.brick.checklist.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ChecklistDtos {

    private ChecklistDtos() {}

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateChecklistRequest {
        private String title;
        private String description;
        private UUID projectId;
        private String recurrence;
        private Boolean pinned;
        private String templateCode;
        private List<String> items;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateChecklistRequest {
        private String title;
        private String description;
        private UUID projectId;
        private Boolean clearProject;
        private String recurrence;
        private Boolean pinned;
        private String status;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChecklistItemRequest {
        private String text;
        private Boolean done;
        private LocalDate dueDate;
        private Boolean clearDueDate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReorderItemsRequest {
        private List<UUID> itemIds;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ConvertItemToTaskRequest {
        private UUID projectId;
        private LocalDate dueDate;
        private String priority;
        private String column;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChecklistItemResponse {
        private UUID id;
        private String text;
        private boolean done;
        private int sortOrder;
        private LocalDate dueDate;
        private UUID convertedTaskId;
        private String convertedTaskTitle;
        private boolean overdue;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChecklistResponse {
        private UUID id;
        private String title;
        private String description;
        private UUID projectId;
        private String projectName;
        private String recurrence;
        private boolean pinned;
        private String status;
        private LocalDate lastResetDate;
        private LocalDate userToday;
        private int totalItems;
        private int completedItems;
        private int completionPercent;
        private boolean allComplete;
        private List<ChecklistItemResponse> items;
        private Instant deletedAt;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChecklistRunResponse {
        private UUID id;
        private LocalDate runDate;
        private int totalItems;
        private int completedItems;
        private int completionPercent;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChecklistTemplateDto {
        private String code;
        private String title;
        private String description;
        private String defaultRecurrence;
        private List<String> items;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WelcomeChecklistResponse {
        private boolean dismissed;
        private boolean hasProject;
        private boolean hasTask;
        private boolean hasNote;
        private boolean hasMeetingOrCalendarConnected;
        private int completedCount;
        private int totalCount;
    }
}
