package com.brick.inbox.repository;

import com.brick.inbox.entity.PersonalConversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PersonalConversationRepository extends JpaRepository<PersonalConversation, UUID> {

    @Query("SELECT DISTINCT c FROM PersonalConversation c " +
           "JOIN PersonalConversationMember m ON m.conversation.id = c.id " +
           "LEFT JOIN FETCH c.createdByUser " +
           "LEFT JOIN FETCH c.lastSenderUser " +
           "WHERE c.organization.id = :orgId " +
           "AND m.user.id = :userId " +
           "AND m.deletedAt IS NULL " +
           "ORDER BY c.lastActivityAt DESC, c.createdAt DESC")
    List<PersonalConversation> findAllForUser(@Param("orgId") UUID orgId, @Param("userId") UUID userId);

    @Query("SELECT c FROM PersonalConversation c " +
           "LEFT JOIN FETCH c.createdByUser " +
           "LEFT JOIN FETCH c.lastSenderUser " +
           "WHERE c.id = :id AND c.organization.id = :orgId")
    Optional<PersonalConversation> findByIdAndOrgWithUsers(@Param("id") UUID id, @Param("orgId") UUID orgId);

    Optional<PersonalConversation> findByIdAndOrganizationId(UUID id, UUID organizationId);

    void deleteByOrganizationId(UUID organizationId);
}
