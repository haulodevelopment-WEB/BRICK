package com.brick.profile.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ProfileWorkDto {

    private ProfileWorkDto() {}

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileTasksResponse {
        private long totalAssigned;
        private long completed;
        private long inProgress;
        private long overdue;
        private long awaitingReview;
        private List<TaskItem> items;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskItem {
        private UUID id;
        private String taskCode;
        private String title;
        private String projectName;
        private UUID projectId;
        private String status;
        private String priority;
        private LocalDate dueDate;
        private boolean overdue;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileMeetingsResponse {
        private long upcoming;
        private long organized;
        private long attended;
        private long pendingInvitations;
        private long rejectedInvitations;
        private long actionItemsCount;
        private List<MeetingItem> items;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MeetingItem {
        private UUID id;
        private String title;
        private String meetingType;
        private LocalDate meetingDate;
        private String startTime;
        private String endTime;
        private String organizerName;
        private String myRole;
        private String myResponseStatus;
        private String status;
        private String bucket; // UPCOMING, ORGANIZED, ATTENDED, PENDING, REJECTED
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileDocumentsResponse {
        private List<DocumentItem> uploaded;
        private List<DocumentItem> sharedWithMe;
        private List<DocumentItem> recentlyAccessed;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DocumentItem {
        private UUID id;
        private String docNumber;
        private String title;
        private String category;
        private String projectName;
        private UUID projectId;
        private String authorName;
        private String fileType;
        private String fileUrl;
        private Instant updatedAt;
    }
}
