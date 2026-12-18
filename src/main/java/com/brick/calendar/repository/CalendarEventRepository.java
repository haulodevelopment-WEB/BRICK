package com.brick.calendar.repository;

import com.brick.calendar.entity.CalendarEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CalendarEventRepository extends JpaRepository<CalendarEvent, UUID> {

    List<CalendarEvent> findByOrganizationIdOrderByEventDateAscStartTimeAsc(UUID organizationId);

    List<CalendarEvent> findByOrganizationIdAndEventDateBetweenOrderByEventDateAscStartTimeAsc(
            UUID organizationId, LocalDate startDate, LocalDate endDate);

    Optional<CalendarEvent> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<CalendarEvent> findByOrganizationIdAndExternalProviderAndExternalCalendarIdAndExternalEventId(
            UUID organizationId, String externalProvider, String externalCalendarId, String externalEventId);

    void deleteByOrganizationIdAndExternalProviderAndIsExternalEventTrue(UUID organizationId, String externalProvider);

    long countByOrganizationId(UUID organizationId);
}
