package com.brick.profile.sharing.repository;

import com.brick.profile.sharing.entity.ProfileSharePreference;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ProfileSharePreferenceRepository extends JpaRepository<ProfileSharePreference, UUID> {
    Optional<ProfileSharePreference> findByOrganizationIdAndUserId(UUID organizationId, UUID userId);
}
