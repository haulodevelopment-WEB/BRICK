package com.brick.dailyupdate.service;

import com.brick.dailyupdate.dto.DailyUpdateResponseDto;
import com.brick.dailyupdate.dto.DailyUpdateWorkflowDto.*;
import com.brick.dailyupdate.entity.*;
import com.brick.employee.entity.Employee;
import com.brick.project.entity.Project;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.user.entity.User;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Component
@RequiredArgsConstructor
public class DailyUpdateMapper {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("EEE, d MMM yyyy");
    private static final ObjectMapper MAPPER = new ObjectMapper();

    public DailyUpdateResponseDto toResponseDto(
            DailyUpdate update,
            AccessContext viewerCtx,
            Employee authorEmployee,
            DailyUpdatePolicy policy,
            List<DailyUpdateTask> linkedTasks,
            List<DailyUpdateBlocker> blockers,
            List<DailyUpdateComment> comments,
            List<DailyUpdateReview> reviews,
            List<DailyUpdateAttachment> attachments,
            DailyUpdatePermissionService permissionService) {

        LocalDate reportDate = update.getUpdateDate() != null ? update.getUpdateDate() : LocalDate.now();
        Instant updated = update.getUpdatedAt() != null
                ? update.getUpdatedAt()
                : (update.getCreatedAt() != null ? update.getCreatedAt() : Instant.now());
        String timeStr = updated.atZone(ZoneId.systemDefault()).format(TIME_FMT);

        User author = update.getUser();
        String authorName = author != null ? author.getFullName() : "Team Member";
        Project project = update.getProject();

        boolean isAuthor = viewerCtx != null && author != null && Objects.equals(viewerCtx.user().getId(), author.getId());
        DailyUpdateStatus st = update.getStatus() != null ? update.getStatus() : DailyUpdateStatus.DRAFT;

        boolean canEdit = isAuthor && (
                st == DailyUpdateStatus.DRAFT
                || st == DailyUpdateStatus.NOT_STARTED
                || st == DailyUpdateStatus.PENDING_SUBMISSION
                || st == DailyUpdateStatus.NEEDS_CLARIFICATION
                || ((st == DailyUpdateStatus.SUBMITTED || st == DailyUpdateStatus.LATE || st == DailyUpdateStatus.RESUBMITTED)
                    && policy != null && policy.isAllowEditAfterSubmit())
        );
        boolean canResubmit = isAuthor && st == DailyUpdateStatus.NEEDS_CLARIFICATION;
        boolean canReview = viewerCtx != null
                && isSubmittedStatus(st)
                && permissionService.canReviewDailyUpdate(viewerCtx, update);

        List<LinkedTaskDto> taskDtos = linkedTasks == null ? List.of() : linkedTasks.stream()
                .map(t -> LinkedTaskDto.builder()
                        .id(t.getId())
                        .taskId(t.getTask().getId())
                        .taskCode(t.getTaskCode())
                        .taskTitle(t.getTaskTitle())
                        .taskStatusSnapshot(t.getTaskStatusSnapshot())
                        .currentTaskStatus(t.getTask().getStatus() != null ? t.getTask().getStatus().name() : null)
                        .relationType(t.getRelationType().name())
                        .markCompletedRequested(t.isMarkCompletedRequested())
                        .notes(t.getNotes())
                        .build())
                .toList();

        List<BlockerDto> blockerDtos = blockers == null ? List.of() : blockers.stream()
                .map(b -> toBlockerDto(b, viewerCtx, permissionService))
                .toList();

        List<CommentDto> commentDtos = comments == null ? List.of() : comments.stream()
                .map(c -> CommentDto.builder()
                        .id(c.getId())
                        .authorId(c.getAuthor().getId())
                        .authorName(c.getAuthor().getFullName())
                        .authorInitials(computeInitials(c.getAuthor().getFullName()))
                        .commentType(c.getCommentType())
                        .body(c.getBody())
                        .createdAt(c.getCreatedAt())
                        .build())
                .toList();

        List<ReviewDto> reviewDtos = reviews == null ? List.of() : reviews.stream()
                .map(r -> ReviewDto.builder()
                        .id(r.getId())
                        .reviewerId(r.getReviewer().getId())
                        .reviewerName(r.getReviewer().getFullName())
                        .reviewerInitials(computeInitials(r.getReviewer().getFullName()))
                        .action(r.getAction())
                        .comment(r.getComment())
                        .versionNumber(r.getVersionNumber())
                        .createdAt(r.getCreatedAt())
                        .build())
                .toList();

        List<AttachmentDto> attachmentDtos = attachments == null ? List.of() : attachments.stream()
                .map(a -> AttachmentDto.builder()
                        .id(a.getId())
                        .fileName(a.getFileName())
                        .fileUrl(a.getFileUrl())
                        .contentType(a.getContentType())
                        .fileSizeBytes(a.getFileSizeBytes())
                        .createdAt(a.getCreatedAt())
                        .build())
                .toList();

        String leadName = project != null
                ? (project.getTeamLead() != null ? project.getTeamLead().getFullName()
                    : (project.getOwner() != null ? project.getOwner().getFullName() : null))
                : null;

        return DailyUpdateResponseDto.builder()
                .id(update.getId())
                .projectId(project != null ? project.getId() : null)
                .projectName(project != null ? project.getName() : null)
                .projectCode(project != null ? project.getProjectCode() : null)
                .teamName(project != null ? project.getTeamName() : null)
                .projectLeadName(leadName)
                .userId(author != null ? author.getId() : null)
                .authorName(authorName)
                .authorInitials(computeInitials(authorName))
                .authorJobTitle(authorEmployee != null ? authorEmployee.getJobTitle() : null)
                .authorDepartment(authorEmployee != null ? authorEmployee.getDepartmentName() : null)
                .updateDate(reportDate)
                .workCompleted(firstNonNull(update.getCompletedSummary(), update.getWorkCompleted()))
                .completedSummary(firstNonNull(update.getCompletedSummary(), update.getWorkCompleted()))
                .otherWorkCompleted(update.getOtherWorkCompleted())
                .progressSummary(update.getProgressSummary())
                .workPlanned(firstNonNull(update.getTomorrowPlan(), update.getWorkPlanned()))
                .tomorrowPlan(firstNonNull(update.getTomorrowPlan(), update.getWorkPlanned()))
                .blockers(update.getBlockers())
                .additionalNotes(update.getAdditionalNotes())
                .workingHoursLabel(update.getWorkingHoursLabel())
                .totalWorkMinutes(update.getTotalWorkMinutes())
                .hasBlockers(update.isHasBlockers())
                .late(update.isLate())
                .referenceImageUrl(update.getReferenceImageUrl())
                .referenceImageName(update.getReferenceImageName())
                .status(st)
                .moodTag(update.getMoodTag())
                .submittedAt(update.getSubmittedAt())
                .resubmittedAt(update.getResubmittedAt())
                .acknowledgedAt(update.getAcknowledgedAt())
                .reviewedAt(update.getReviewedAt())
                .reviewerId(update.getReviewer() != null ? update.getReviewer().getId() : null)
                .reviewerName(update.getReviewer() != null ? update.getReviewer().getFullName() : null)
                .revisionNumber(update.getRevisionNumber())
                .createdAt(update.getCreatedAt())
                .updatedAt(update.getUpdatedAt())
                .formattedTime(timeStr)
                .formattedDate(reportDate.format(DATE_FMT))
                .submitted(isSubmittedStatus(st))
                .canEdit(canEdit)
                .canResubmit(canResubmit)
                .canReview(canReview)
                .linkedTasks(taskDtos)
                .blockerItems(blockerDtos)
                .comments(commentDtos)
                .reviews(reviewDtos)
                .attachments(attachmentDtos)
                .build();
    }

    public BlockerDto toBlockerDto(
            DailyUpdateBlocker b,
            AccessContext viewerCtx,
            DailyUpdatePermissionService permissionService) {
        String reporterName = b.getReporter() != null ? b.getReporter().getFullName() : "Member";
        return BlockerDto.builder()
                .id(b.getId())
                .dailyUpdateId(b.getDailyUpdate() != null ? b.getDailyUpdate().getId() : null)
                .projectId(b.getProject() != null ? b.getProject().getId() : null)
                .projectName(b.getProject() != null ? b.getProject().getName() : null)
                .reporterId(b.getReporter() != null ? b.getReporter().getId() : null)
                .reporterName(reporterName)
                .reporterInitials(computeInitials(reporterName))
                .relatedTaskId(b.getRelatedTask() != null ? b.getRelatedTask().getId() : null)
                .relatedTaskCode(b.getRelatedTask() != null ? b.getRelatedTask().getTaskCode() : null)
                .relatedTaskTitle(b.getRelatedTask() != null ? b.getRelatedTask().getTitle() : null)
                .title(b.getTitle())
                .description(b.getDescription())
                .category(b.getCategory())
                .severity(b.getSeverity())
                .status(b.getStatus())
                .assistanceNeeded(b.getAssistanceNeeded())
                .assistanceFromUserId(b.getAssistanceFromUser() != null ? b.getAssistanceFromUser().getId() : null)
                .assistanceFromUserName(b.getAssistanceFromUser() != null ? b.getAssistanceFromUser().getFullName() : null)
                .assistanceFromTeamId(b.getAssistanceFromTeam() != null ? b.getAssistanceFromTeam().getId() : null)
                .assistanceFromTeamName(b.getAssistanceFromTeam() != null ? b.getAssistanceFromTeam().getName() : null)
                .expectedResolutionDate(b.getExpectedResolutionDate())
                .attachmentUrl(b.getAttachmentUrl())
                .attachmentName(b.getAttachmentName())
                .escalated(b.isEscalated())
                .escalatedAt(b.getEscalatedAt())
                .escalatedByName(b.getEscalatedBy() != null ? b.getEscalatedBy().getFullName() : null)
                .resolutionNotes(b.getResolutionNotes())
                .resolvedAt(b.getResolvedAt())
                .closedAt(b.getClosedAt())
                .createdAt(b.getCreatedAt())
                .canManage(viewerCtx != null && permissionService.canManageBlocker(viewerCtx, b))
                .build();
    }

    public String serializeSnapshot(
            DailyUpdate update,
            List<DailyUpdateTask> tasks,
            List<DailyUpdateBlocker> blockers) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("revisionNumber", update.getRevisionNumber());
        payload.put("status", update.getStatus().name());
        payload.put("isLate", update.isLate());
        payload.put("updateDate", update.getUpdateDate() != null ? update.getUpdateDate().toString() : null);
        payload.put("projectId", update.getProject() != null ? update.getProject().getId().toString() : null);
        payload.put("completedSummary", update.getCompletedSummary());
        payload.put("otherWorkCompleted", update.getOtherWorkCompleted());
        payload.put("progressSummary", update.getProgressSummary());
        payload.put("tomorrowPlan", update.getTomorrowPlan());
        payload.put("additionalNotes", update.getAdditionalNotes());
        payload.put("workingHoursLabel", update.getWorkingHoursLabel());
        payload.put("totalWorkMinutes", update.getTotalWorkMinutes());
        payload.put("hasBlockers", update.isHasBlockers());
        payload.put("moodTag", update.getMoodTag() != null ? update.getMoodTag().name() : null);
        payload.put("tasks", tasks == null ? List.of() : tasks.stream().map(t -> Map.of(
                "taskId", t.getTask().getId().toString(),
                "taskCode", t.getTaskCode() != null ? t.getTaskCode() : "",
                "taskTitle", t.getTaskTitle(),
                "relationType", t.getRelationType().name(),
                "markCompletedRequested", t.isMarkCompletedRequested()
        )).toList());
        payload.put("blockers", blockers == null ? List.of() : blockers.stream().map(b -> Map.of(
                "id", b.getId().toString(),
                "title", b.getTitle(),
                "category", b.getCategory().name(),
                "severity", b.getSeverity().name(),
                "status", b.getStatus().name()
        )).toList());
        try {
            return MAPPER.writeValueAsString(payload);
        } catch (Exception ex) {
            return "{}";
        }
    }

    public boolean isSubmittedStatus(DailyUpdateStatus st) {
        return st == DailyUpdateStatus.SUBMITTED
                || st == DailyUpdateStatus.REVIEWED
                || st == DailyUpdateStatus.RESUBMITTED
                || st == DailyUpdateStatus.LATE
                || st == DailyUpdateStatus.NEEDS_CLARIFICATION;
    }

    public String computeInitials(String name) {
        if (name == null || name.isBlank()) return "BR";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase(Locale.ROOT);
        return ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase(Locale.ROOT);
    }

    private String firstNonNull(String a, String b) {
        if (a != null && !a.isBlank()) return a;
        return b;
    }
}
