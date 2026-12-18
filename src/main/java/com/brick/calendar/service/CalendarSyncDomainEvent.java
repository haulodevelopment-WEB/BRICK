package com.brick.calendar.service;

import com.brick.calendar.enums.SyncEntityType;

import java.util.UUID;

public record CalendarSyncDomainEvent(
        UUID organizationId,
        SyncEntityType entityType,
        UUID entityId,
        boolean deleted
) {}
