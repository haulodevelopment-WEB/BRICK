package com.brick.inbox.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record InboxNotificationEvent(
        UUID eventId,
        UUID organizationId,
        List<UUID> recipientUserIds,
        UUID actorUserId,
        String actorName,
        String notificationType,
        String structuredCategory,
        String inboxSection,
        String itemType,
        String priority,
        String title,
        String subtitle,
        String quote,
        String description,
        String projectTitle,
        UUID projectId,
        String entityType,
        UUID entityId,
        UUID threadId,
        String supportingDocTitle,
        UUID supportingDocId,
        String dueDateStr,
        String actionLabel,
        String actionUrl,
        boolean createAction,
        String actionType,
        Instant dueAt
) {}
