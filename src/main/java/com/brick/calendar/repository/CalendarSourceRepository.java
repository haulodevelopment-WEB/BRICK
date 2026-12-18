package com.brick.calendar.repository;

import com.brick.calendar.entity.CalendarSource;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CalendarSourceRepository extends JpaRepository<CalendarSource, UUID> {
    List<CalendarSource> findByOrganizationId(UUID organizationId);
    Optional<CalendarSource> findByOrganizationIdAndCode(UUID organizationId, String code);
    long countByOrganizationId(UUID organizationId);
}
