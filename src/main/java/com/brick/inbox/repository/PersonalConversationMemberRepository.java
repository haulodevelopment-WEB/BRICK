package com.brick.inbox.repository;

import com.brick.inbox.entity.PersonalConversationMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PersonalConversationMemberRepository extends JpaRepository<PersonalConversationMember, UUID> {

    @Query("SELECT m FROM PersonalConversationMember m " +
           "JOIN FETCH m.user u " +
           "WHERE m.organization.id = :orgId AND m.conversation.id = :convId " +
           "ORDER BY m.joinedAt ASC")
    List<PersonalConversationMember> findByConversationWithUsers(@Param("orgId") UUID orgId, @Param("convId") UUID convId);

    @Query("SELECT m FROM PersonalConversationMember m " +
           "JOIN FETCH m.user u " +
           "WHERE m.organization.id = :orgId AND m.conversation.id IN :convIds")
    List<PersonalConversationMember> findByConversationIdsWithUsers(
            @Param("orgId") UUID orgId,
            @Param("convIds") List<UUID> convIds);

    @Query("SELECT m FROM PersonalConversationMember m " +
           "JOIN FETCH m.conversation c " +
           "WHERE m.organization.id = :orgId AND m.conversation.id = :convId AND m.user.id = :userId AND m.deletedAt IS NULL")
    Optional<PersonalConversationMember> findActiveMembership(
            @Param("orgId") UUID orgId,
            @Param("convId") UUID convId,
            @Param("userId") UUID userId);

    @Query("SELECT m FROM PersonalConversationMember m " +
           "WHERE m.organization.id = :orgId AND m.user.id = :userId AND m.deletedAt IS NULL")
    List<PersonalConversationMember> findActiveMembershipsForUser(
            @Param("orgId") UUID orgId,
            @Param("userId") UUID userId);
}
