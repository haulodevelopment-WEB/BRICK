package com.brick.profile.sharing.repository;

import com.brick.profile.sharing.entity.ProfileShareDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProfileShareDocumentRepository extends JpaRepository<ProfileShareDocument, UUID> {
    List<ProfileShareDocument> findByOrganizationIdAndUserIdOrderByGeneratedAtDesc(UUID organizationId, UUID userId);
    Optional<ProfileShareDocument> findByIdAndOrganizationIdAndUserId(UUID id, UUID organizationId, UUID userId);
}
