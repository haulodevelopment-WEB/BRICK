package com.brick.inbox.repository;

import com.brick.inbox.entity.DeadlineReminder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeadlineReminderRepository extends JpaRepository<DeadlineReminder, UUID> {

    @Query("SELECT r FROM DeadlineReminder r " +
           "JOIN FETCH r.organization o " +
           "JOIN FETCH r.recipientUser u " +
           "WHERE r.status = 'PENDING' AND r.scheduledAt <= :now " +
           "ORDER BY r.scheduledAt ASC")
    List<DeadlineReminder> findDuePendingReminders(@Param("now") Instant now);

    @Query("SELECT r FROM DeadlineReminder r " +
           "JOIN FETCH r.organization o " +
           "JOIN FETCH r.recipientUser u " +
           "WHERE r.organization.id = :orgId AND r.status = 'PENDING' AND r.scheduledAt <= :now " +
           "ORDER BY r.scheduledAt ASC")
    List<DeadlineReminder> findDuePendingRemindersForOrg(@Param("orgId") UUID orgId, @Param("now") Instant now);

    @Query("SELECT r FROM DeadlineReminder r " +
           "JOIN FETCH r.organization o " +
           "JOIN FETCH r.recipientUser u " +
           "WHERE r.id = :id")
    Optional<DeadlineReminder> findByIdWithOrgAndUser(@Param("id") UUID id);

    @Modifying
    @Query("UPDATE DeadlineReminder r SET r.status = 'CLAIMED', r.updatedAt = :now " +
           "WHERE r.id = :id AND r.status = 'PENDING'")
    int claimPendingReminder(@Param("id") UUID id, @Param("now") Instant now);

    List<DeadlineReminder> findByOrganizationIdAndEntityTypeAndEntityIdAndStatus(
            UUID organizationId, String entityType, UUID entityId, String status);

    Optional<DeadlineReminder> findByOrganizationIdAndEntityTypeAndEntityIdAndRecipientUserIdAndReminderTypeAndDueDateSnapshot(
            UUID organizationId, String entityType, UUID entityId, UUID recipientUserId,
            String reminderType, LocalDate dueDateSnapshot);

    @Query("SELECT r FROM DeadlineReminder r " +
           "WHERE r.organization.id = :orgId AND r.rescheduledFromDate IS NOT NULL " +
           "ORDER BY r.updatedAt DESC, r.createdAt DESC")
    List<DeadlineReminder> findRescheduledHistoryLatestFirst(@Param("orgId") UUID orgId);

    void deleteByOrganizationId(UUID organizationId);
}
