package com.brick.dailyupdate.service;

import com.brick.activity.entity.ActivityEventType;
import com.brick.dailyupdate.entity.BlockerSeverity;
import com.brick.dailyupdate.entity.DailyUpdate;
import com.brick.dailyupdate.entity.DailyUpdateBlocker;
import com.brick.dailyupdate.entity.DailyUpdateStatus;
import com.brick.inbox.service.InboxNotificationEvent;
import com.brick.notification.repository.NotificationRepository;
import com.brick.organization.entity.Organization;
import com.brick.project.activity.service.ProjectActivityRecorder;
import com.brick.project.activity.service.ProjectActivityRecorder.RecordRequest;
import com.brick.project.entity.Project;
import com.brick.user.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;
import java.util.*;

@Component
@RequiredArgsConstructor
@Slf4j
public class DailyUpdateNotificationHelper {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy");

    private final ApplicationEventPublisher eventPublisher;
    private final DailyUpdatePermissionService permissionService;
    private final ProjectActivityRecorder projectActivityRecorder;
    private final NotificationRepository notificationRepository;

    public void notifyAndRecordSubmission(Organization org, DailyUpdate update, User author, boolean isResubmit) {
        Project project = update.getProject();
        String projectName = project != null ? project.getName() : "Workspace";
        String dateLabel = update.getUpdateDate() != null ? update.getUpdateDate().format(DATE_FMT) : "Today";
        String projUrl = project != null
                ? "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + project.getId() + "&tab=daily-updates&updateId=" + update.getId()
                : "/pages/dashboard/dashboard.html";

        ActivityEventType evtType = isResubmit ? ActivityEventType.DAILY_UPDATE_RESUBMITTED : ActivityEventType.DAILY_UPDATE_POSTED;
        String actionText = isResubmit ? "resubmitted daily update"
                : (update.getStatus() == DailyUpdateStatus.LATE ? "submitted late daily update" : "submitted daily update");

        projectActivityRecorder.record(RecordRequest.builder()
                .organization(org)
                .project(project)
                .actor(author)
                .eventType(evtType)
                .category("DAILY_UPDATE")
                .categoryKey("daily-updates")
                .entityType("DAILY_UPDATE")
                .entityId(update.getId())
                .targetCode(project != null && project.getProjectCode() != null ? project.getProjectCode() : "DAILY")
                .title(actionText)
                .description(truncate(update.getCompletedSummary(), 260))
                .actionText(actionText)
                .targetTitle(projectName + " · " + dateLabel)
                .subMeta("Daily Update · Rev " + update.getRevisionNumber())
                .infoText(truncate(firstNonBlank(update.getCompletedSummary(), update.getProgressSummary(), "Daily report submitted"), 220))
                .badgeType(update.isLate() ? "LATE" : "UPDATE")
                .dotColor(update.isHasBlockers() ? "amber" : "green")
                .actionType("daily-update")
                .actionTargetId(update.getId().toString())
                .actionLabel("View update")
                .importantOverride(isResubmit || update.isHasBlockers())
                .build());

        List<UUID> recipients = permissionService.resolveReviewRecipients(org, project, author);
        String notifType = isResubmit ? "DAILY_UPDATE_RESUBMITTED" : "DAILY_UPDATE_SUBMITTED";
        publishDeduplicated(org, author, recipients, notifType,
                isResubmit ? "UPDATES" : "NEEDS_ACTION",
                isResubmit ? "REGISTER_TODAY" : "ATTENTION_QUEUE",
                update.isHasBlockers() ? "HIGH" : "MEDIUM",
                isResubmit ? "Daily update resubmitted" : "Daily update submitted",
                author.getFullName() + " · " + projectName + " (" + dateLabel + ")",
                truncate(firstNonBlank(update.getCompletedSummary(), update.getProgressSummary()), 180),
                projectName,
                project != null ? project.getId() : null,
                "DAILY_UPDATE",
                update.getId(),
                "Review update →",
                projUrl,
                false,
                "REVIEW_DAILY_UPDATE");
    }

    public void notifyAndRecordBlockers(Organization org, DailyUpdate update, List<DailyUpdateBlocker> blockers, User author) {
        if (blockers == null || blockers.isEmpty()) return;
        Project project = update.getProject();
        String projectName = project != null ? project.getName() : "Workspace";
        String projUrl = project != null
                ? "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + project.getId() + "&tab=daily-updates"
                : "/pages/dashboard/dashboard.html";

        boolean hasCritical = blockers.stream().anyMatch(b -> b.getSeverity() == BlockerSeverity.CRITICAL);
        List<UUID> recipients = hasCritical
                ? permissionService.resolveEscalationRecipients(org, project, author)
                : permissionService.resolveReviewRecipients(org, project, author);

        for (DailyUpdateBlocker blocker : blockers) {
            boolean critical = blocker.getSeverity() == BlockerSeverity.CRITICAL;
            projectActivityRecorder.record(RecordRequest.builder()
                    .organization(org)
                    .project(project)
                    .actor(author)
                    .eventType(ActivityEventType.DAILY_UPDATE_BLOCKER_REPORTED)
                    .category("DAILY_UPDATE")
                    .categoryKey("blockers")
                    .entityType("DAILY_UPDATE_BLOCKER")
                    .entityId(blocker.getId())
                    .targetCode(blocker.getSeverity().name())
                    .title("Reported " + blocker.getSeverity().name().toLowerCase() + " blocker")
                    .description(blocker.getTitle() + " — " + truncate(blocker.getDescription(), 220))
                    .actionText("reported blocker")
                    .targetTitle(blocker.getTitle())
                    .subMeta(projectName + " · " + blocker.getCategory().name())
                    .badgeType("BLOCKER")
                    .dotColor("red")
                    .importantOverride(critical || blocker.getSeverity() == BlockerSeverity.HIGH)
                    .build());

            publishDeduplicated(org, author, recipients,
                    critical ? "DAILY_UPDATE_CRITICAL_BLOCKER" : "DAILY_UPDATE_BLOCKER_REPORTED",
                    "NEEDS_ACTION",
                    "ATTENTION_QUEUE",
                    critical ? "URGENT" : "HIGH",
                    critical ? "Critical blocker reported" : "Blocker reported in daily update",
                    blocker.getTitle() + " · " + projectName,
                    truncate(blocker.getDescription(), 200),
                    projectName,
                    project != null ? project.getId() : null,
                    "DAILY_UPDATE_BLOCKER",
                    blocker.getId(),
                    "Inspect blocker →",
                    projUrl,
                    critical,
                    "ESCALATE_BLOCKER");
        }
    }

    public void notifyClarificationRequested(Organization org, DailyUpdate update, User reviewer, String comment) {
        Project project = update.getProject();
        String projectName = project != null ? project.getName() : "Workspace";
        String dateLabel = update.getUpdateDate() != null ? update.getUpdateDate().format(DATE_FMT) : "Today";
        String actionUrl = project != null
                ? "/pages/dashboard/dashboard.html?dailyUpdateProjectId=" + project.getId()
                : "/pages/dashboard/dashboard.html";

        projectActivityRecorder.record(RecordRequest.builder()
                .organization(org)
                .project(project)
                .actor(reviewer)
                .eventType(ActivityEventType.DAILY_UPDATE_CLARIFICATION_REQUESTED)
                .category("DAILY_UPDATE")
                .categoryKey("daily-updates")
                .entityType("DAILY_UPDATE")
                .entityId(update.getId())
                .title("Requested clarification on daily update")
                .description(truncate(comment, 260))
                .actionText("requested clarification")
                .targetTitle(update.getUser().getFullName() + " · " + dateLabel)
                .subMeta(projectName)
                .badgeType("CLARIFICATION")
                .dotColor("amber")
                .importantOverride(true)
                .build());

        publishDeduplicated(org, reviewer, List.of(update.getUser().getId()),
                "DAILY_UPDATE_CLARIFICATION_REQUESTED",
                "NEEDS_ACTION",
                "ATTENTION_QUEUE",
                "HIGH",
                "Clarification requested on daily update",
                projectName + " · " + dateLabel,
                truncate(comment, 200),
                projectName,
                project != null ? project.getId() : null,
                "DAILY_UPDATE",
                update.getId(),
                "Edit & Resubmit →",
                actionUrl,
                true,
                "RESUBMIT_DAILY_UPDATE");
    }

    public void notifyReviewed(Organization org, DailyUpdate update, User reviewer, String comment) {
        Project project = update.getProject();
        String projectName = project != null ? project.getName() : "Workspace";
        String dateLabel = update.getUpdateDate() != null ? update.getUpdateDate().format(DATE_FMT) : "Today";
        String projUrl = project != null
                ? "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + project.getId() + "&tab=daily-updates"
                : "/pages/dashboard/dashboard.html";

        projectActivityRecorder.record(RecordRequest.builder()
                .organization(org)
                .project(project)
                .actor(reviewer)
                .eventType(ActivityEventType.DAILY_UPDATE_REVIEWED)
                .category("DAILY_UPDATE")
                .categoryKey("daily-updates")
                .entityType("DAILY_UPDATE")
                .entityId(update.getId())
                .title("Reviewed daily update")
                .description(truncate(firstNonBlank(comment, "Daily update marked reviewed"), 250))
                .actionText("reviewed daily update")
                .targetTitle(update.getUser().getFullName() + " · " + dateLabel)
                .subMeta(projectName)
                .badgeType("REVIEWED")
                .dotColor("green")
                .importantOverride(false)
                .build());

        if (!Objects.equals(reviewer.getId(), update.getUser().getId())) {
            publishDeduplicated(org, reviewer, List.of(update.getUser().getId()),
                    "DAILY_UPDATE_REVIEWED",
                    "UPDATES",
                    "REGISTER_TODAY",
                    "NORMAL",
                    "Your daily update was reviewed",
                    reviewer.getFullName() + " reviewed " + projectName + " (" + dateLabel + ")",
                    truncate(firstNonBlank(comment, "Marked as reviewed."), 180),
                    projectName,
                    project != null ? project.getId() : null,
                    "DAILY_UPDATE",
                    update.getId(),
                    "View feedback →",
                    projUrl,
                    false,
                    null);
        }
    }

    public void notifyBlockerResolved(Organization org, DailyUpdateBlocker blocker, User actor) {
        Project project = blocker.getProject();
        String projectName = project != null ? project.getName() : "Workspace";
        String projUrl = project != null
                ? "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + project.getId() + "&tab=daily-updates"
                : "/pages/dashboard/dashboard.html";

        projectActivityRecorder.record(RecordRequest.builder()
                .organization(org)
                .project(project)
                .actor(actor)
                .eventType(ActivityEventType.DAILY_UPDATE_BLOCKER_RESOLVED)
                .category("DAILY_UPDATE")
                .categoryKey("blockers")
                .entityType("DAILY_UPDATE_BLOCKER")
                .entityId(blocker.getId())
                .title("Resolved blocker: " + blocker.getTitle())
                .description(truncate(firstNonBlank(blocker.getResolutionNotes(), blocker.getDescription()), 240))
                .actionText("resolved blocker")
                .targetTitle(blocker.getTitle())
                .subMeta(projectName)
                .badgeType("RESOLVED")
                .dotColor("green")
                .importantOverride(false)
                .build());

        LinkedHashSet<UUID> recipients = new LinkedHashSet<>(permissionService.resolveReviewRecipients(org, project, blocker.getReporter()));
        if (blocker.getReporter() != null) recipients.add(blocker.getReporter().getId());
        recipients.remove(actor.getId());

        publishDeduplicated(org, actor, new ArrayList<>(recipients),
                "DAILY_UPDATE_BLOCKER_RESOLVED",
                "UPDATES",
                "REGISTER_TODAY",
                "NORMAL",
                "Blocker resolved",
                blocker.getTitle() + " · " + projectName,
                truncate(firstNonBlank(blocker.getResolutionNotes(), "Marked as " + blocker.getStatus().name()), 180),
                projectName,
                project != null ? project.getId() : null,
                "DAILY_UPDATE_BLOCKER",
                blocker.getId(),
                "View blockers →",
                projUrl,
                false,
                null);
    }

    public void notifyBlockerEscalated(Organization org, DailyUpdateBlocker blocker, User actor, String note) {
        Project project = blocker.getProject();
        String projectName = project != null ? project.getName() : "Workspace";
        String projUrl = project != null
                ? "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + project.getId() + "&tab=daily-updates"
                : "/pages/dashboard/dashboard.html";

        projectActivityRecorder.record(RecordRequest.builder()
                .organization(org)
                .project(project)
                .actor(actor)
                .eventType(ActivityEventType.DAILY_UPDATE_BLOCKER_ESCALATED)
                .category("DAILY_UPDATE")
                .categoryKey("blockers")
                .entityType("DAILY_UPDATE_BLOCKER")
                .entityId(blocker.getId())
                .title("Escalated blocker: " + blocker.getTitle())
                .description(truncate(firstNonBlank(note, blocker.getDescription()), 240))
                .actionText("escalated blocker")
                .targetTitle(blocker.getTitle())
                .subMeta(projectName)
                .badgeType("ESCALATED")
                .dotColor("red")
                .importantOverride(true)
                .build());

        List<UUID> recipients = permissionService.resolveEscalationRecipients(org, project, blocker.getReporter());
        recipients.remove(actor.getId());

        publishDeduplicated(org, actor, recipients,
                "DAILY_UPDATE_BLOCKER_ESCALATED",
                "NEEDS_ACTION",
                "ATTENTION_QUEUE",
                "URGENT",
                "Blocker escalated for immediate attention",
                blocker.getTitle() + " · " + projectName,
                truncate(firstNonBlank(note, blocker.getDescription()), 200),
                projectName,
                project != null ? project.getId() : null,
                "DAILY_UPDATE_BLOCKER",
                blocker.getId(),
                "View escalated blocker →",
                projUrl,
                true,
                "RESOLVE_BLOCKER");
    }

    private void publishDeduplicated(
            Organization org,
            User actor,
            List<UUID> recipientUserIds,
            String notificationType,
            String category,
            String section,
            String priority,
            String title,
            String subtitle,
            String description,
            String projectTitle,
            UUID projectId,
            String entityType,
            UUID entityId,
            String actionLabel,
            String actionUrl,
            boolean createAction,
            String actionType) {
        if (recipientUserIds == null || recipientUserIds.isEmpty()) return;

        // Avoid emitting repeated unread notifications for the exact same entity/actionUrl and type
        Set<UUID> alreadyUnreadRecipientIds = new HashSet<>(notificationRepository.findUnreadRecipientIds(
                org.getId(), recipientUserIds, notificationType, actionUrl));
        List<UUID> filteredRecipients = new ArrayList<>();
        for (UUID recipientId : recipientUserIds) {
            if (!alreadyUnreadRecipientIds.contains(recipientId)) {
                filteredRecipients.add(recipientId);
            }
        }
        if (filteredRecipients.isEmpty()) return;

        eventPublisher.publishEvent(new InboxNotificationEvent(
                UUID.randomUUID(),
                org.getId(),
                filteredRecipients,
                actor != null ? actor.getId() : null,
                actor != null ? actor.getFullName() : "BRICK",
                notificationType,
                category,
                section,
                notificationType,
                priority,
                title,
                subtitle,
                null,
                description,
                projectTitle,
                projectId,
                entityType,
                entityId,
                null,
                null,
                null,
                null,
                actionLabel,
                actionUrl,
                createAction,
                actionType,
                null
        ));
    }

    private String firstNonBlank(String... values) {
        if (values == null) return "";
        for (String v : values) {
            if (v != null && !v.isBlank()) return v.trim();
        }
        return "";
    }

    private String truncate(String text, int max) {
        if (text == null) return "";
        String trimmed = text.trim();
        if (trimmed.length() <= max) return trimmed;
        return trimmed.substring(0, Math.max(0, max - 3)) + "...";
    }
}
