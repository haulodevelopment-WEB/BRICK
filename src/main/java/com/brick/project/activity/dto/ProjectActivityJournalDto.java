package com.brick.project.activity.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public class ProjectActivityJournalDto {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProjectHeaderDto {
        private String projectId;
        private String projectCode;
        private String projectName;
        private String projectStatus;
        private String health;
        private boolean archived;
        private String departmentName;
        private String teamName;
        private String projectLeadName;
        private String ownerName;
        private String startDate;
        private String dueDate;
        private String dueDateFormatted;
        private Long daysRemaining;
        private boolean overdue;
        private int progress;
        private boolean canEditDeadline;
        private boolean canManageImportance;
        private boolean canComment;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FieldChangeDto {
        private String field;
        private String previousValue;
        private String updatedValue;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActivityJournalItemDto {
        private String id;
        private String projectId;
        private String projectName;
        private String activityType;
        private String category;
        private String categoryKey;
        private String title;
        private String description;
        private String statusFrom;
        private String statusTo;
        private String targetType;
        private String targetId;
        private String targetCode;
        private String targetName;
        private boolean targetAvailable;
        private String oldValue;
        private String newValue;
        private List<FieldChangeDto> fieldChanges;
        private String actorUserId;
        private String actorName;
        private String actorInitials;
        private String actorDepartment;
        private String actorRoleLabel;
        private String actorTeam;
        private String avatarColor;
        private String dotColor;
        private String iconType;
        private String iconBgClass;
        private boolean isImportant;
        private boolean isMention;
        private boolean mentionUnread;
        private boolean isNewSinceLastVisit;
        private boolean isRead;
        private boolean canToggleImportance;
        private long commentCount;
        private String actionLabel;
        private String actionType;
        private String actionTargetId;
        private String timeFormatted;
        private String dateFormatted;
        private String fullDate;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActivityDateGroupDto {
        private String dayNumber;
        private String monthYear;
        private String weekday;
        private String fullDate;
        private String displayHeader;
        private List<ActivityJournalItemDto> events;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LastVisitSummaryDto {
        private long count;
        private long tasksCompleted;
        private long assignmentsChanged;
        private long milestonesCompleted;
        private long unreadMentions;
        private long deadlinesUpdated;
        private long otherUpdates;
        private Instant lastViewedAt;
        private String title;
        private String description;
        private String actionLabel;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CategoryCountsDto {
        private long milestones;
        private long decisions;
        private long tasks;
        private long documents;
        private long comments;
        private long files;
        private long mentions;
        private long deadlines;
        private long team;
        private long timeTracking;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProjectActivityFeedResponseDto {
        private String projectId;
        private ProjectHeaderDto header;
        private String tab;
        private long totalElements;
        private long importantCount;
        private long allCount;
        private long mentionsCount;
        private long unreadMentionsCount;
        private long newSinceLastVisit;
        private LastVisitSummaryDto sinceLastVisit;
        private CategoryCountsDto filterCounts;
        private List<ActivityJournalItemDto> activities;
        private List<ActivityDateGroupDto> dateGroups;
        private String nextCursor;
        private boolean hasMore;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActorFilterOptionDto {
        private String userId;
        private String fullName;
        private String initials;
        private String department;
        private String roleLabel;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActivityFilterOptionsDto {
        private List<ActorFilterOptionDto> employees;
        private List<String> categories;
        private List<String> activityTypes;
        private List<String> targetTypes;
        private List<String> statuses;
        private List<String> teams;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActivityCommentDto {
        private String id;
        private String authorUserId;
        private String authorName;
        private String authorInitials;
        private String body;
        private String timeFormatted;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskHistorySummaryDto {
        private String taskId;
        private String title;
        private String status;
        private String currentAssignee;
        private String previousAssignee;
        private String dueDate;
        private Instant createdAt;
        private Instant completedAt;
        private long trackedMinutes;
        private List<Map<String, Object>> historyEntries;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActivityDetailResponseDto {
        private ActivityJournalItemDto activity;
        private List<FieldChangeDto> fieldChanges;
        private TaskHistorySummaryDto taskHistory;
        private List<ActivityCommentDto> comments;
        private boolean canComment;
        private boolean canToggleImportance;
        private String auditNotice;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateImportanceRequestDto {
        private Boolean important;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateReadCursorRequestDto {
        private String lastViewedActivityId;
        private Instant lastViewedAt;
        private Boolean markMentionsRead;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AddActivityCommentRequestDto {
        private String body;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateProjectDeadlineRequestDto {
        private String dueDate;
        private String reason;
    }
}
