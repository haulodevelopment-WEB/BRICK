package com.brick.dailyupdate.dto;

import com.brick.dailyupdate.entity.BlockerCategory;
import com.brick.dailyupdate.entity.BlockerSeverity;
import com.brick.dailyupdate.entity.DailyUpdateMood;
import com.brick.dailyupdate.entity.DailyUpdateStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DailyUpdateRequestDto {

    private UUID projectId;

    private LocalDate reportDate;

    /** Legacy / combined completed work summary */
    private String workCompleted;

    /** Structured completion summary (synced with workCompleted) */
    private String completedSummary;

    /** Optional non-task work completed without silently creating or completing tasks */
    private String otherWorkCompleted;

    /** Notes on in-progress tasks */
    private String progressSummary;

    /** Legacy / combined work planned */
    private String workPlanned;

    /** Structured tomorrow plan */
    private String tomorrowPlan;

    /** Legacy plain text blockers summary */
    private String blockers;

    private String additionalNotes;

    private String workingHoursLabel;

    private Integer totalWorkMinutes;

    private Boolean hasBlockers;

    private String referenceImageUrl;

    private String referenceImageName;

    @Builder.Default
    private DailyUpdateStatus status = DailyUpdateStatus.SUBMITTED;

    @Builder.Default
    private DailyUpdateMood moodTag = DailyUpdateMood.ON_TRACK;

    private Boolean autosave;

    private List<TaskSelectionDto> completedTasks;

    private List<TaskSelectionDto> inProgressTasks;

    private List<TaskSelectionDto> plannedTasks;

    private List<BlockerInputDto> blockerItems;

    private List<AttachmentInputDto> attachments;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskSelectionDto {
        private UUID taskId;
        private Boolean markCompleted;
        private String notes;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BlockerInputDto {
        private UUID id;
        private String title;
        private String description;
        private UUID relatedTaskId;
        private BlockerCategory category;
        private BlockerSeverity severity;
        private String assistanceNeeded;
        private UUID assistanceFromUserId;
        private UUID assistanceFromTeamId;
        private LocalDate expectedResolutionDate;
        private String attachmentUrl;
        private String attachmentName;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AttachmentInputDto {
        private String fileName;
        private String fileUrl;
        private String contentType;
        private Long fileSizeBytes;
    }
}
