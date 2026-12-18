package com.brick.inbox.repository;

import com.brick.inbox.entity.InboxMute;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InboxMuteRepository extends JpaRepository<InboxMute, UUID> {

    List<InboxMute> findByOrganizationIdAndUserIdOrderByCreatedAtDesc(UUID organizationId, UUID userId);

    Optional<InboxMute> findByOrganizationIdAndUserIdAndThreadId(UUID organizationId, UUID userId, UUID threadId);

    void deleteByOrganizationIdAndUserIdAndThreadId(UUID organizationId, UUID userId, UUID threadId);

    void deleteByOrganizationId(UUID organizationId);
}
