package com.brick.calendar.repository;

import com.brick.calendar.entity.CalendarEventSync;
import com.brick.calendar.enums.SyncEntityType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface CalendarEventSyncRepository extends JpaRepository<CalendarEventSync, UUID> {
    Optional<CalendarEventSync> findByIntegrationIdAndBrickEntityTypeAndBrickEntityIdAndExternalCalendarId(
            UUID integrationId, SyncEntityType brickEntityType, UUID brickEntityId, String externalCalendarId);
    List<CalendarEventSync> findByIntegrationIdAndBrickEntityTypeAndBrickEntityId(
            UUID integrationId, SyncEntityType brickEntityType, UUID brickEntityId);
    Optional<CalendarEventSync> findByIntegrationIdAndExternalCalendarIdAndExternalEventId(
            UUID integrationId, String externalCalendarId, String externalEventId);
    List<CalendarEventSync> findByOrganizationIdAndBrickEntityTypeAndBrickEntityId(
            UUID organizationId, SyncEntityType brickEntityType, UUID brickEntityId);
    long countByIntegrationId(UUID integrationId);
}
