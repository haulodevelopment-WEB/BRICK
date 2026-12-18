package com.brick.inbox.repository;

import com.brick.inbox.entity.PersonalMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PersonalMessageRepository extends JpaRepository<PersonalMessage, UUID> {

    @Query("SELECT m FROM PersonalMessage m " +
           "JOIN FETCH m.senderUser s " +
           "WHERE m.organization.id = :orgId AND m.conversation.id = :convId " +
           "ORDER BY m.createdAt ASC")
    List<PersonalMessage> findByConversationOrderByCreatedAtAsc(
            @Param("orgId") UUID orgId,
            @Param("convId") UUID convId);

    @Query("SELECT m FROM PersonalMessage m " +
           "JOIN FETCH m.senderUser s " +
           "WHERE m.organization.id = :orgId AND m.conversation.id IN :convIds " +
           "ORDER BY m.createdAt ASC")
    List<PersonalMessage> findByConversationIdsOrderByCreatedAtAsc(
            @Param("orgId") UUID orgId,
            @Param("convIds") List<UUID> convIds);

    Optional<PersonalMessage> findByIdAndOrganizationIdAndConversationId(
            UUID id, UUID organizationId, UUID conversationId);
}
