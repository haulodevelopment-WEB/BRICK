package com.brick.search.repository;

import com.brick.search.entity.SavedSearch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SavedSearchRepository extends JpaRepository<SavedSearch, UUID> {

    List<SavedSearch> findByOrganizationIdAndUserIdOrderByUpdatedAtDesc(UUID organizationId, UUID userId);

    Optional<SavedSearch> findByIdAndOrganizationIdAndUserId(UUID id, UUID organizationId, UUID userId);
}
