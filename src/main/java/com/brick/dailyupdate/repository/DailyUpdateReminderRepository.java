package com.brick.dailyupdate.repository;

import com.brick.dailyupdate.entity.DailyUpdateReminder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DailyUpdateReminderRepository extends JpaRepository<DailyUpdateReminder, UUID> {
    Optional<DailyUpdateReminder> findByOrganizationIdAndUserIdAndProjectIdAndReminderDateAndReminderType(
            UUID orgId, UUID userId, UUID projectId, LocalDate reminderDate, String reminderType);

    Optional<DailyUpdateReminder> findByOrganizationIdAndUserIdAndProjectIdIsNullAndReminderDateAndReminderType(
            UUID orgId, UUID userId, LocalDate reminderDate, String reminderType);

    List<DailyUpdateReminder> findByOrganizationIdAndUserIdAndReminderDate(
            UUID orgId, UUID userId, LocalDate reminderDate);
}
