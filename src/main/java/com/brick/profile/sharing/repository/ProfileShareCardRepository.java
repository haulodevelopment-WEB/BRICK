package com.brick.profile.sharing.repository;

import com.brick.profile.sharing.entity.ProfileShareCard;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProfileShareCardRepository extends JpaRepository<ProfileShareCard, UUID> {
    List<ProfileShareCard> findByOrganizationIdAndUserIdOrderByGeneratedAtDesc(UUID organizationId, UUID userId);
    Optional<ProfileShareCard> findByIdAndOrganizationIdAndUserId(UUID id, UUID organizationId, UUID userId);
}
