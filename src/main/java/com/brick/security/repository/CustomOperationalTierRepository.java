package com.brick.security.repository;

import com.brick.security.entity.CustomOperationalTier;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomOperationalTierRepository extends JpaRepository<CustomOperationalTier, UUID> {

    List<CustomOperationalTier> findByOrganizationIdOrderByNameAsc(UUID organizationId);

    Optional<CustomOperationalTier> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<CustomOperationalTier> findByOrganizationIdAndNameIgnoreCase(UUID organizationId, String name);

    boolean existsByOrganizationIdAndNameIgnoreCaseAndIdNot(UUID organizationId, String name, UUID id);
}
