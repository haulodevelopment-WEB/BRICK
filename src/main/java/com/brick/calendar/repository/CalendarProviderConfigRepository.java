package com.brick.calendar.repository;

import com.brick.calendar.entity.CalendarProviderConfig;
import com.brick.calendar.enums.CalendarProvider;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface CalendarProviderConfigRepository extends JpaRepository<CalendarProviderConfig, UUID> {
    Optional<CalendarProviderConfig> findByOrganizationIdAndProvider(UUID organizationId, CalendarProvider provider);
}
