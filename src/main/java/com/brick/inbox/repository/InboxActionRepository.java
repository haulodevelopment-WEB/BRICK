package com.brick.inbox.repository;

import com.brick.inbox.entity.InboxAction;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InboxActionRepository extends JpaRepository<InboxAction, UUID> {

    @Query("SELECT a FROM InboxAction a " +
           "LEFT JOIN FETCH a.assignedToUser " +
           "LEFT JOIN FETCH a.requestedByUser " +
           "LEFT JOIN FETCH a.completedByUser " +
           "WHERE a.organization.id = :orgId AND a.deletedAt IS NULL " +
           "ORDER BY a.dueAt ASC NULLS LAST, a.createdAt DESC")
    List<InboxAction> findAllActiveByOrganization(@Param("orgId") UUID orgId);

    @Query("SELECT a FROM InboxAction a " +
           "LEFT JOIN FETCH a.assignedToUser " +
           "LEFT JOIN FETCH a.requestedByUser " +
           "LEFT JOIN FETCH a.completedByUser " +
           "WHERE a.id = :id AND a.organization.id = :orgId AND a.deletedAt IS NULL")
    Optional<InboxAction> findActiveByIdAndOrg(@Param("id") UUID id, @Param("orgId") UUID orgId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM InboxAction a WHERE a.id = :id AND a.organization.id = :orgId AND a.deletedAt IS NULL")
    Optional<InboxAction> findByIdAndOrgForUpdate(@Param("id") UUID id, @Param("orgId") UUID orgId);

    List<InboxAction> findByOrganizationIdAndRelatedEntityTypeAndRelatedEntityIdAndStatusAndDeletedAtIsNull(
            UUID organizationId, String relatedEntityType, UUID relatedEntityId, String status);

    Optional<InboxAction> findFirstByOrganizationIdAndInboxItemIdAndDeletedAtIsNull(UUID organizationId, UUID inboxItemId);

    void deleteByOrganizationId(UUID organizationId);
}
