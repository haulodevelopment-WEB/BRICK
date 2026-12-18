package com.brick.calendar.repository;

import com.brick.calendar.entity.CalendarSyncSettings;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface CalendarSyncSettingsRepository extends JpaRepository<CalendarSyncSettings, UUID> {
    Optional<CalendarSyncSettings> findByIntegrationId(UUID integrationId);
}
