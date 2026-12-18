package com.brick.calendar.repository;

import com.brick.calendar.entity.CalendarIntegration;
import com.brick.calendar.enums.CalendarProvider;
import com.brick.calendar.enums.IntegrationConnectionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface CalendarIntegrationRepository extends JpaRepository<CalendarIntegration, UUID> {
    List<CalendarIntegration> findByOrganizationIdAndUserId(UUID organizationId, UUID userId);
    Optional<CalendarIntegration> findByOrganizationIdAndUserIdAndProvider(UUID organizationId, UUID userId, CalendarProvider provider);
    List<CalendarIntegration> findByConnectionStatus(IntegrationConnectionStatus status);
    List<CalendarIntegration> findByOrganizationIdAndConnectionStatus(UUID organizationId, IntegrationConnectionStatus status);
}
