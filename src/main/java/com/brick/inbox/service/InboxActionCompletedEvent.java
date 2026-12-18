package com.brick.inbox.service;

import java.util.UUID;

public record InboxActionCompletedEvent(
        UUID eventId,
        UUID organizationId,
        UUID actionId,
        UUID actorUserId,
        String actorName,
        UUID requesterUserId,
        String decision,
        String actionTitle,
        String comment,
        String entityType,
        UUID entityId
) {}
