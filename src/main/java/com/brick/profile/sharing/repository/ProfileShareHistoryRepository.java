package com.brick.profile.sharing.repository;

import com.brick.profile.sharing.entity.ProfileShareHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ProfileShareHistoryRepository extends JpaRepository<ProfileShareHistory, UUID> {
    List<ProfileShareHistory> findByOrganizationIdAndUserIdOrderByCreatedAtDesc(UUID organizationId, UUID userId);
}
