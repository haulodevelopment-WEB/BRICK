package com.brick.inbox.repository;

import com.brick.inbox.entity.InboxFollow;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InboxFollowRepository extends JpaRepository<InboxFollow, UUID> {

    List<InboxFollow> findByOrganizationIdAndUserIdOrderByCreatedAtDesc(UUID organizationId, UUID userId);

    Optional<InboxFollow> findByOrganizationIdAndUserIdAndEntityTypeAndEntityId(
            UUID organizationId, UUID userId, String entityType, UUID entityId);

    List<InboxFollow> findByOrganizationIdAndEntityTypeAndEntityId(
            UUID organizationId, String entityType, UUID entityId);

    void deleteByOrganizationIdAndUserIdAndEntityTypeAndEntityId(
            UUID organizationId, UUID userId, String entityType, UUID entityId);

    void deleteByOrganizationId(UUID organizationId);
}
