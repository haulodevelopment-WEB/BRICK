package com.brick.inbox.repository;

import com.brick.inbox.entity.InboxItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InboxItemRepository extends JpaRepository<InboxItem, UUID> {

    @Query("SELECT i FROM InboxItem i " +
           "LEFT JOIN FETCH i.inboxAction a " +
           "LEFT JOIN FETCH i.project p " +
           "LEFT JOIN FETCH i.actorUser au " +
           "WHERE i.organization.id = :orgId AND i.user.id = :userId " +
           "ORDER BY i.createdAt DESC, i.sortOrder ASC")
    List<InboxItem> findAllForUser(@Param("orgId") UUID orgId, @Param("userId") UUID userId);

    @Query("SELECT COUNT(i) FROM InboxItem i " +
           "WHERE i.organization.id = :orgId " +
           "AND i.user.id = :userId " +
           "AND i.isRead = false " +
           "AND i.isArchived = false " +
           "AND (i.isSnoozed = false OR (i.snoozedUntil IS NOT NULL AND i.snoozedUntil <= :now))")
    long countActiveUnread(@Param("orgId") UUID orgId, @Param("userId") UUID userId, @Param("now") Instant now);

    Optional<InboxItem> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<InboxItem> findByIdAndOrganizationIdAndUserId(UUID id, UUID organizationId, UUID userId);

    boolean existsByOrganizationIdAndUserIdAndEventIdAndNotificationType(
            UUID organizationId, UUID userId, UUID eventId, String notificationType);

    List<InboxItem> findByInboxActionIdAndOrganizationId(UUID inboxActionId, UUID organizationId);

    @Query("SELECT i FROM InboxItem i " +
           "WHERE i.isSnoozed = true AND i.snoozedUntil IS NOT NULL AND i.snoozedUntil <= :now")
    List<InboxItem> findExpiredSnoozedItems(@Param("now") Instant now);

    List<InboxItem> findByOrganizationIdAndUserIdAndThreadId(UUID organizationId, UUID userId, UUID threadId);

    void deleteByOrganizationId(UUID organizationId);

    void deleteByOrganizationIdAndUserId(UUID organizationId, UUID userId);
}
