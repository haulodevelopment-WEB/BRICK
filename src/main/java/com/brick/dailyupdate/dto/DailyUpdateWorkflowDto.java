package com.brick.dailyupdate.dto;

import com.brick.dailyupdate.entity.BlockerCategory;
import com.brick.dailyupdate.entity.BlockerSeverity;
import com.brick.dailyupdate.entity.BlockerStatus;
import com.brick.dailyupdate.entity.DailyUpdateReviewAction;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public class DailyUpdateWorkflowDto {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LinkedTaskDto {
        private UUID id;
        private UUID taskId;
        private String taskCode;
        private String taskTitle;
        private String taskStatusSnapshot;
        private String currentTaskStatus;
        private String relationType;
        private boolean markCompletedRequested;
        private String notes;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BlockerDto {
        private UUID id;
        private UUID dailyUpdateId;
        private UUID projectId;
        private String projectName;
        private UUID reporterId;
        private String reporterName;
        private String reporterInitials;
        private UUID relatedTaskId;
        private String relatedTaskCode;
        private String relatedTaskTitle;
        private String title;
        private String description;
        private BlockerCategory category;
        private BlockerSeverity severity;
        private BlockerStatus status;
        private String assistanceNeeded;
        private UUID assistanceFromUserId;
        private String assistanceFromUserName;
        private UUID assistanceFromTeamId;
        private String assistanceFromTeamName;
        private LocalDate expectedResolutionDate;
        private String attachmentUrl;
        private String attachmentName;
        private boolean escalated;
        private Instant escalatedAt;
        private String escalatedByName;
        private String resolutionNotes;
        private Instant resolvedAt;
        private Instant closedAt;
        private Instant createdAt;
        private boolean canManage;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CommentDto {
        private UUID id;
        private UUID authorId;
        private String authorName;
        private String authorInitials;
        private String commentType;
        private String body;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReviewDto {
        private UUID id;
        private UUID reviewerId;
        private String reviewerName;
        private String reviewerInitials;
        private DailyUpdateReviewAction action;
        private String comment;
        private int versionNumber;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class VersionDto {
        private UUID id;
        private int versionNumber;
        private String statusAtVersion;
        private boolean late;
        private String snapshotJson;
        private UUID createdById;
        private String createdByName;
        private String changeSummary;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AttachmentDto {
        private UUID id;
        private String fileName;
        private String fileUrl;
        private String contentType;
        private long fileSizeBytes;
        private Instant createdAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProjectOptionDto {
        private UUID id;
        private String projectCode;
        private String name;
        private String teamName;
        private String leadName;
        private String status;
        private LocalDate dueDate;
        private String todayUpdateStatus;
        private UUID todayUpdateId;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskOptionDto {
        private UUID id;
        private String taskCode;
        private String title;
        private String status;
        private String priority;
        private LocalDate dueDate;
        private boolean blocked;
        private boolean canComplete;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ColleagueOptionDto {
        private UUID id;
        private String fullName;
        private String jobTitle;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TeamOptionDto {
        private UUID id;
        private String name;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DailyUpdatePolicyDto {
        private UUID id;
        private UUID projectId;
        private String reportingFrequency;
        private String workingDays;
        private String submissionDeadlineTime;
        private String reminderTime;
        private String lateThresholdTime;
        private String escalationTime;
        private Boolean allowEditAfterSubmit;
        private Boolean requireApproval;
        private Boolean requireTomorrowPlan;
        private Boolean requireCompletedOrProgress;
        private Boolean canEditPolicy;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PersonalStatsDto {
        private long totalSubmitted;
        private long onTimeSubmissions;
        private long lateSubmissions;
        private long missedUpdates;
        private long reportedTasksCompleted;
        private long actualTasksCompleted;
        private long blockersReported;
        private long blockersResolved;
        private Double avgReviewTimeHours;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MyTodayContextDto {
        private UUID userId;
        private String authorName;
        private String authorInitials;
        private LocalDate reportDate;
        private String formattedDate;
        private String workingHoursLabel;
        private int trackedWorkMinutesToday;
        private boolean workingDayToday;
        private boolean onLeaveToday;
        private UUID selectedProjectId;
        private List<ProjectOptionDto> projects;
        private List<TaskOptionDto> projectTasks;
        private List<ColleagueOptionDto> assistanceUsers;
        private List<TeamOptionDto> assistanceTeams;
        private DailyUpdateResponseDto currentUpdate;
        private List<DailyUpdateResponseDto> myTodayUpdates;
        private DailyUpdatePolicyDto policy;
        private PersonalStatsDto personalStats;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProjectDeliverySummaryDto {
        private int tasksCompletedToday;
        private int tasksInProgress;
        private int openTasksRemaining;
        private int overdueTasks;
        private int unresolvedBlockersCount;
        private int criticalBlockersCount;
        private int plannedForTomorrowCount;
        private int milestonesCompleted;
        private int milestonesTotal;
        private int weightedTaskProgress;
        private String deadlineRisk; // ON_TRACK, AT_RISK, DELAYED, COMPLETED
        private LocalDate projectDueDate;
        private Long daysRemaining;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProjectDailyUpdatesOverviewDto {
        private UUID projectId;
        private String projectName;
        private String projectCode;
        private int expectedSubmitters;
        private int submittedTodayCount;
        private int awaitingReviewCount;
        private int needsClarificationCount;
        private int lateTodayCount;
        private boolean canSubmitUpdate;
        private boolean canReviewProject;
        private List<DailyUpdateResponseDto> updates;
        private List<BlockerDto> openBlockers;
        private List<BlockerDto> allBlockers;
        private ProjectDeliverySummaryDto deliverySummary;
        private DailyUpdatePolicyDto policy;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateHistoryResponseDto {
        private UUID dailyUpdateId;
        private List<VersionDto> versions;
        private List<ReviewDto> reviews;
        private List<CommentDto> comments;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReviewActionRequestDto {
        private DailyUpdateReviewAction action;
        private String comment;
        private UUID blockerId;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ClarificationRequestDto {
        private String comment;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CommentRequestDto {
        private String body;
        private String commentType;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BlockerStatusUpdateRequestDto {
        private BlockerStatus status;
        private String resolutionNotes;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TeamOrDeptSummaryDto {
        private UUID scopeId;
        private String scopeType; // TEAM or DEPARTMENT
        private String scopeName;
        private LocalDate reportDate;
        private int expectedUpdates;
        private int submittedUpdates;
        private int pendingUpdates;
        private int lateUpdates;
        private int missedUpdates;
        private int awaitingReviewCount;
        private int needsClarificationCount;
        private int membersWithUnresolvedBlockers;
        private int unresolvedBlockersCount;
        private Double avgReviewTimeHours;
        private List<DailyUpdateResponseDto> updates;
        private List<BlockerDto> unresolvedBlockers;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PersonalHistoryResponseDto {
        private PersonalStatsDto stats;
        private List<DailyUpdateResponseDto> updates;
        private DailyUpdatePolicyDto policy;
    }
}
