package com.brick.inbox.service;

import com.brick.inbox.dto.*;
import com.brick.inbox.entity.*;
import com.brick.user.entity.User;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

@Component
public class InboxDtoMapper {

    public String formatTimeAgo(Instant time) {
        if (time == null) return "";
        long minutes = ChronoUnit.MINUTES.between(time, Instant.now());
        if (minutes < 1) return "Just now";
        if (minutes < 60) return minutes + (minutes == 1 ? " minute ago" : " minutes ago");
        long hours = ChronoUnit.HOURS.between(time, Instant.now());
        if (hours < 24) return hours + (hours == 1 ? " hour ago" : " hours ago");
        long days = ChronoUnit.DAYS.between(time, Instant.now());
        if (days == 1) return "Yesterday";
        return days + " days ago";
    }

    public String computeInitials(String name) {
        if (name == null || name.isBlank()) {
            return "BR";
        }
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase(Locale.ROOT);
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase(Locale.ROOT);
    }

    public boolean isEffectivelySnoozed(InboxItem item, Instant now) {
        if (item == null || !item.isSnoozed()) {
            return false;
        }
        return item.getSnoozedUntil() == null || item.getSnoozedUntil().isAfter(now);
    }

    public InboxActionHistoryDto mapHistory(InboxActionHistory h) {
        User actor = h.getActorUser();
        String actorName = actor != null && actor.getFullName() != null ? actor.getFullName() : "System";
        return InboxActionHistoryDto.builder()
                .id(h.getId())
                .actionName(h.getActionName())
                .previousStatus(h.getPreviousStatus())
                .newStatus(h.getNewStatus())
                .actorUserId(actor != null ? actor.getId() : null)
                .actorName(actorName)
                .actorInitials(computeInitials(actorName))
                .comment(h.getComment())
                .createdAt(h.getCreatedAt())
                .timeAgo(formatTimeAgo(h.getCreatedAt()))
                .build();
    }

    public InboxActionDto mapAction(InboxAction a, List<InboxActionHistory> history, boolean canAct) {
        if (a == null) return null;
        boolean pending = "PENDING".equalsIgnoreCase(a.getStatus()) && a.getDeletedAt() == null;
        List<String> availableActions = (pending && canAct)
                ? List.of("APPROVE", "REJECT", "REQUEST_CHANGES")
                : Collections.emptyList();

        User assigned = a.getAssignedToUser();
        User requested = a.getRequestedByUser();
        User completed = a.getCompletedByUser();
        String assignedName = assigned != null && assigned.getFullName() != null ? assigned.getFullName() : "Assigned Reviewer";
        String requestedName = requested != null && requested.getFullName() != null ? requested.getFullName() : "Workspace Member";

        return InboxActionDto.builder()
                .id(a.getId())
                .inboxItemId(a.getInboxItemId())
                .actionType(a.getActionType())
                .status(a.getStatus())
                .title(a.getTitle())
                .description(a.getDescription())
                .assignedToUserId(assigned != null ? assigned.getId() : null)
                .assignedToName(assignedName)
                .assignedToInitials(computeInitials(assignedName))
                .requestedByUserId(requested != null ? requested.getId() : null)
                .requestedByName(requestedName)
                .requestedByInitials(computeInitials(requestedName))
                .relatedEntityType(a.getRelatedEntityType())
                .relatedEntityId(a.getRelatedEntityId())
                .dueAt(a.getDueAt())
                .completedAt(a.getCompletedAt())
                .completedByName(completed != null ? completed.getFullName() : null)
                .decisionComment(a.getDecisionComment())
                .canAct(pending && canAct)
                .availableActions(availableActions)
                .history(history != null ? history.stream().map(this::mapHistory).toList() : Collections.emptyList())
                .createdAt(a.getCreatedAt())
                .updatedAt(a.getUpdatedAt())
                .timeAgo(formatTimeAgo(a.getCreatedAt()))
                .build();
    }

    public InboxItemDto mapItem(
            InboxItem item,
            boolean threadMuted,
            boolean following,
            boolean canAct,
            List<InboxActionHistory> history) {
        InboxActionDto actionDto = item.getInboxAction() != null
                ? mapAction(item.getInboxAction(), history, canAct)
                : null;
        List<String> itemAvailableActions = new ArrayList<>();
        if (actionDto != null) {
            itemAvailableActions.addAll(actionDto.getAvailableActions());
        } else if ("NEEDS_ACTION".equalsIgnoreCase(resolveInboxSection(item)) && !item.isArchived() && canAct) {
            itemAvailableActions.addAll(List.of("APPROVE", "REJECT", "REQUEST_CHANGES"));
        }

        String resolvedSection = resolveInboxSection(item);
        String actorName = item.getActorUser() != null && item.getActorUser().getFullName() != null
                ? item.getActorUser().getFullName()
                : item.getRequesterName();

        return InboxItemDto.builder()
                .id(item.getId())
                .eventId(item.getEventId())
                .notificationType(item.getNotificationType())
                .structuredCategory(item.getStructuredCategory())
                .inboxSection(resolvedSection)
                .section(item.getSection())
                .category(resolvedSection)
                .filterType(following ? "FOLLOWING" : item.getFilterType())
                .itemType(item.getItemType())
                .priority(item.getPriority())
                .entityType(item.getEntityType())
                .entityId(item.getEntityId())
                .threadId(item.getThreadId())
                .inboxActionId(item.getInboxAction() != null ? item.getInboxAction().getId() : null)
                .action(actionDto)
                .title(item.getTitle())
                .subtitle(item.getSubtitle())
                .quote(item.getQuote())
                .description(item.getDescription())
                .projectTitle(item.getProjectTitle())
                .projectId(item.getProject() != null ? item.getProject().getId() : null)
                .requesterName(item.getRequesterName())
                .requesterInitials(item.getRequesterInitials())
                .actorName(actorName)
                .supportingDocTitle(item.getSupportingDocTitle())
                .supportingDocId(item.getSupportingDocId())
                .dueDateStr(item.getDueDateStr())
                .actionLabel(item.getActionLabel())
                .actionUrl(item.getActionUrl())
                .isRead(item.isRead())
                .isArchived(item.isArchived())
                .isSnoozed(isEffectivelySnoozed(item, Instant.now()))
                .snoozedUntil(item.getSnoozedUntil())
                .isMuted(item.isMuted() || threadMuted)
                .isFollowing(following)
                .sortOrder(item.getSortOrder())
                .timeAgo(formatTimeAgo(item.getCreatedAt()))
                .readAt(item.getReadAt())
                .archivedAt(item.getArchivedAt())
                .createdAt(item.getCreatedAt())
                .availableActions(itemAvailableActions)
                .build();
    }

    public String resolveInboxSection(InboxItem item) {
        if (item.isArchived()) {
            return "ARCHIVED";
        }
        if (item.getInboxAction() != null) {
            return "PENDING".equalsIgnoreCase(item.getInboxAction().getStatus())
                    ? "NEEDS_ACTION"
                    : "UPDATES";
        }
        if ("PERSONAL".equalsIgnoreCase(item.getInboxSection()) || "PERSONAL".equalsIgnoreCase(item.getCategory())) {
            return "PERSONAL";
        }
        if (item.getInboxSection() != null && !item.getInboxSection().isBlank()) {
            return item.getInboxSection();
        }
        if ("NEEDS_ACTION".equalsIgnoreCase(item.getCategory())) {
            return "NEEDS_ACTION";
        }
        return "UPDATES";
    }

    public InboxMuteDto mapMute(InboxMute m) {
        return InboxMuteDto.builder()
                .id(m.getId())
                .threadId(m.getThreadId())
                .threadTitle(m.getThreadTitle())
                .entityType(m.getEntityType())
                .entityId(m.getEntityId())
                .mutedUntil(m.getMutedUntil())
                .createdAt(m.getCreatedAt())
                .build();
    }

    public InboxFollowDto mapFollow(InboxFollow f) {
        return InboxFollowDto.builder()
                .id(f.getId())
                .entityType(f.getEntityType())
                .entityId(f.getEntityId())
                .entityTitle(f.getEntityTitle())
                .createdAt(f.getCreatedAt())
                .build();
    }

    public NotificationPreferencesDto mapPreferences(InboxPreference pref, List<InboxMute> mutes) {
        return NotificationPreferencesDto.builder()
                .notifyMentions(pref.isNotifyMentions())
                .notifyAssignments(pref.isNotifyAssignments())
                .notifyDecisions(pref.isNotifyDecisions())
                .notifyApprovals(pref.isNotifyApprovals())
                .notifyTasks(pref.isNotifyTasks())
                .notifyProjects(pref.isNotifyProjects())
                .notifyComments(pref.isNotifyComments())
                .notifyTeams(pref.isNotifyTeams())
                .notifyDepartments(pref.isNotifyDepartments())
                .notifyEmployees(pref.isNotifyEmployees())
                .notifyDocuments(pref.isNotifyDocuments())
                .notifySystem(true)
                .notifyDeadlines(pref.isNotifyDeadlines())
                .notifyMilestones(pref.isNotifyMilestones())
                .notifyCalendar(pref.isNotifyCalendar())
                .notifyOwnerDeadlines(pref.isNotifyOwnerDeadlines())
                .notifyLeadDeadlines(pref.isNotifyLeadDeadlines())
                .inAppEnabled(pref.isInAppEnabled())
                .emailEnabled(pref.isEmailEnabled())
                .pushEnabled(pref.isPushEnabled())
                .digestFrequency(pref.getDigestFrequency())
                .dndEnabled(pref.isDndEnabled())
                .dndStart(pref.getDndStart())
                .dndEnd(pref.getDndEnd())
                .workingHoursOnly(pref.isWorkingHoursOnly())
                .workingHoursStart(pref.getWorkingHoursStart())
                .workingHoursEnd(pref.getWorkingHoursEnd())
                .timezone(pref.getTimezone())
                .soundEnabled(pref.isSoundEnabled())
                .mutedThreads(mutes != null ? mutes.stream().map(this::mapMute).toList() : Collections.emptyList())
                .lockedCategories(List.of("SYSTEM"))
                .build();
    }
}
