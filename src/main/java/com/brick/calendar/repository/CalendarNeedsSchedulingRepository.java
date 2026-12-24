package com.brick.calendar.repository;

import com.brick.calendar.entity.CalendarNeedsScheduling;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CalendarNeedsSchedulingRepository extends JpaRepository<CalendarNeedsScheduling, UUID> {
    List<CalendarNeedsScheduling> findByOrganizationIdOrderByCreatedAtAsc(UUID organizationId);
    long countByOrganizationId(UUID organizationId);
}
