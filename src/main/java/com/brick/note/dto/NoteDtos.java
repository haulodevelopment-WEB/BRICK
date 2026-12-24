package com.brick.note.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class NoteDtos {

    private NoteDtos() {}

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateNoteRequest {
        private String title;
        private String bodyMarkdown;
        private String color;
        private Boolean pinned;
        private Boolean archived;
        private UUID projectId;
        private UUID taskId;
        private List<String> tags;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateNoteRequest {
        private String title;
        private String bodyMarkdown;
        private String color;
        private Boolean pinned;
        private Boolean archived;
        private UUID projectId;
        private UUID taskId;
        private Boolean clearProject;
        private Boolean clearTask;
        private List<String> tags;
        private Long expectedVersion;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ConvertNoteLineToTaskRequest {
        private String line;
        private UUID projectId;
        private LocalDate dueDate;
        private String priority;
        private String column;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NoteResponse {
        private UUID id;
        private String title;
        private String bodyMarkdown;
        private String color;
        private boolean pinned;
        private boolean archived;
        private UUID projectId;
        private String projectName;
        private UUID taskId;
        private String taskTitle;
        private List<String> tags;
        private Long version;
        private Instant deletedAt;
        private Instant createdAt;
        private Instant updatedAt;
    }
}
