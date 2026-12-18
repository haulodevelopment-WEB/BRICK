package com.brick.dailyupdate.dto;

import com.brick.dailyupdate.entity.DailyUpdateMood;
import com.brick.dailyupdate.entity.DailyUpdateStatus;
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
public class DailyUpdateResponseDto {
    private UUID id;
    private UUID projectId;
    private String projectName;
    private String projectCode;
    private String teamName;
    private String projectLeadName;
    private UUID userId;
    private String authorName;
    private String authorInitials;
    private String authorJobTitle;
    private String authorDepartment;
    private LocalDate updateDate;
    private String workCompleted;
    private String completedSummary;
    private String otherWorkCompleted;
    private String progressSummary;
    private String workPlanned;
    private String tomorrowPlan;
    private String blockers;
    private String additionalNotes;
    private String workingHoursLabel;
    private int totalWorkMinutes;
    private boolean hasBlockers;
    private boolean late;
    private String referenceImageUrl;
    private String referenceImageName;
    private DailyUpdateStatus status;
    private DailyUpdateMood moodTag;
    private Instant submittedAt;
    private Instant resubmittedAt;
    private Instant acknowledgedAt;
    private Instant reviewedAt;
    private UUID reviewerId;
    private String reviewerName;
    private int revisionNumber;
    private Instant createdAt;
    private Instant updatedAt;
    private String formattedTime;
    private String formattedDate;
    private boolean submitted;
    private boolean canEdit;
    private boolean canResubmit;
    private boolean canReview;
    private List<DailyUpdateWorkflowDto.LinkedTaskDto> linkedTasks;
    private List<DailyUpdateWorkflowDto.BlockerDto> blockerItems;
    private List<DailyUpdateWorkflowDto.CommentDto> comments;
    private List<DailyUpdateWorkflowDto.ReviewDto> reviews;
    private List<DailyUpdateWorkflowDto.AttachmentDto> attachments;
}
