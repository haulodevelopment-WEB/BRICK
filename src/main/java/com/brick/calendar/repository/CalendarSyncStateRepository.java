package com.brick.calendar.repository;

import com.brick.calendar.entity.CalendarSyncState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface CalendarSyncStateRepository extends JpaRepository<CalendarSyncState, UUID> {
    Optional<CalendarSyncState> findByIntegrationIdAndExternalCalendarId(UUID integrationId, String externalCalendarId);
    Optional<CalendarSyncState> findByChannelId(String channelId);
}
