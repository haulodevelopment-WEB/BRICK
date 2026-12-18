package com.brick.inbox.repository;

import com.brick.inbox.entity.PersonalMessageAttachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PersonalMessageAttachmentRepository extends JpaRepository<PersonalMessageAttachment, UUID> {

    @Query("SELECT a FROM PersonalMessageAttachment a " +
           "JOIN FETCH a.uploadedByUser u " +
           "WHERE a.organization.id = :orgId AND a.conversation.id = :convId " +
           "ORDER BY a.createdAt ASC")
    List<PersonalMessageAttachment> findByConversation(@Param("orgId") UUID orgId, @Param("convId") UUID convId);

    @Query("SELECT a.conversation.id, COUNT(a) FROM PersonalMessageAttachment a " +
           "WHERE a.organization.id = :orgId AND a.conversation.id IN :convIds " +
           "GROUP BY a.conversation.id")
    List<Object[]> countAttachmentsByConversationIds(@Param("orgId") UUID orgId, @Param("convIds") List<UUID> convIds);

    Optional<PersonalMessageAttachment> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
