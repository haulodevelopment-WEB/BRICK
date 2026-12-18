package com.brick.profile.overview.repository;

import com.brick.profile.overview.entity.Timesheet;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TimesheetRepository extends JpaRepository<Timesheet, UUID> {
    List<Timesheet> findByOrganizationIdAndUserIdOrderByPeriodStartDesc(UUID organizationId, UUID userId);
    Optional<Timesheet> findByIdAndOrganizationIdAndUserId(UUID id, UUID organizationId, UUID userId);
    Optional<Timesheet> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<Timesheet> findFirstByOrganizationIdAndUserIdAndPeriodStartLessThanEqualAndPeriodEndGreaterThanEqualOrderByCreatedAtDesc(
            UUID organizationId, UUID userId, LocalDate targetDate1, LocalDate targetDate2);
    long countByOrganizationIdAndStatusIgnoreCase(UUID organizationId, String status);
    long countByOrganizationIdAndUserIdAndStatusIgnoreCase(UUID organizationId, UUID userId, String status);
}
