package com.brick.calendar.repository;

import com.brick.calendar.entity.ExternalCalendar;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ExternalCalendarRepository extends JpaRepository<ExternalCalendar, UUID> {
    List<ExternalCalendar> findByIntegrationIdOrderByIsPrimaryDescCalendarNameAsc(UUID integrationId);
    Optional<ExternalCalendar> findByIntegrationIdAndExternalCalendarId(UUID integrationId, String externalCalendarId);
    List<ExternalCalendar> findByIntegrationIdAndIsSelectedTrue(UUID integrationId);
    Optional<ExternalCalendar> findFirstByIntegrationIdAndIsPublishTargetTrue(UUID integrationId);
    void deleteByIntegrationId(UUID integrationId);
}
