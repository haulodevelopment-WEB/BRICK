package com.brick.inbox.repository;

import com.brick.inbox.entity.PersonalMessageRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PersonalMessageRequestRepository extends JpaRepository<PersonalMessageRequest, UUID> {

    @Query("SELECT r FROM PersonalMessageRequest r " +
           "JOIN FETCH r.assignedToUser a " +
           "JOIN FETCH r.requestedByUser req " +
           "JOIN FETCH r.conversation c " +
           "WHERE r.organization.id = :orgId AND r.conversation.id = :convId " +
           "ORDER BY r.createdAt ASC")
    List<PersonalMessageRequest> findByConversationWithUsers(@Param("orgId") UUID orgId, @Param("convId") UUID convId);

    @Query("SELECT r FROM PersonalMessageRequest r " +
           "JOIN FETCH r.assignedToUser a " +
           "JOIN FETCH r.requestedByUser req " +
           "JOIN FETCH r.conversation c " +
           "WHERE r.organization.id = :orgId AND r.conversation.id IN :convIds " +
           "ORDER BY r.createdAt DESC")
    List<PersonalMessageRequest> findByConversationIdsWithUsers(@Param("orgId") UUID orgId, @Param("convIds") List<UUID> convIds);

    @Query("SELECT r FROM PersonalMessageRequest r " +
           "JOIN FETCH r.assignedToUser a " +
           "JOIN FETCH r.requestedByUser req " +
           "JOIN FETCH r.conversation c " +
           "WHERE r.organization.id = :orgId " +
           "AND (r.assignedToUser.id = :userId OR r.requestedByUser.id = :userId) " +
           "ORDER BY r.createdAt DESC")
    List<PersonalMessageRequest> findAllForUser(@Param("orgId") UUID orgId, @Param("userId") UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM PersonalMessageRequest r WHERE r.id = :id AND r.organization.id = :orgId")
    Optional<PersonalMessageRequest> findByIdAndOrgForUpdate(@Param("id") UUID id, @Param("orgId") UUID orgId);

    Optional<PersonalMessageRequest> findByInboxActionIdAndOrganizationId(UUID inboxActionId, UUID organizationId);

    @Query("SELECT r FROM PersonalMessageRequest r " +
           "WHERE r.dueAt IS NOT NULL AND r.dueAt < :now AND r.status IN :activeStatuses")
    List<PersonalMessageRequest> findOverdueCandidates(
            @Param("now") Instant now,
            @Param("activeStatuses") Collection<String> activeStatuses);
}
