package com.brick.notification.repository;

import com.brick.notification.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    @Query("SELECT DISTINCT n.recipient.id FROM Notification n WHERE n.organization.id = :orgId AND n.recipient.id IN :recipientIds AND n.isRead = false AND n.isArchived = false AND n.itemType = :itemType AND n.actionUrl = :actionUrl")
    List<UUID> findUnreadRecipientIds(
            @Param("orgId") UUID orgId,
            @Param("recipientIds") List<UUID> recipientIds,
            @Param("itemType") String itemType,
            @Param("actionUrl") String actionUrl);

    List<Notification> findByOrganizationIdOrderBySortOrderAscCreatedAtDesc(UUID organizationId);

    List<Notification> findByOrganizationIdAndIsArchivedFalseOrderBySortOrderAscCreatedAtDesc(UUID organizationId);

    List<Notification> findByOrganizationIdAndIsArchivedTrueOrderBySortOrderAscCreatedAtDesc(UUID organizationId);

    Optional<Notification> findByIdAndOrganizationId(UUID id, UUID organizationId);

    long countByOrganizationId(UUID organizationId);

    long countByOrganizationIdAndIsReadFalseAndIsArchivedFalse(UUID organizationId);

    long countByOrganizationIdAndCategoryAndIsArchivedFalse(UUID organizationId, String category);

    long countByOrganizationIdAndIsArchivedTrue(UUID organizationId);
}
