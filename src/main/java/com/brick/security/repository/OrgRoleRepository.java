package com.brick.security.repository;

import com.brick.security.entity.OrgRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrgRoleRepository extends JpaRepository<OrgRole, UUID> {

    List<OrgRole> findByOrganizationIdOrderBySortOrderAscNameAsc(UUID organizationId);

    Optional<OrgRole> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<OrgRole> findByOrganizationIdAndCodeIgnoreCase(UUID organizationId, String code);

    Optional<OrgRole> findByOrganizationIdAndNameIgnoreCase(UUID organizationId, String name);

    boolean existsByOrganizationIdAndNameIgnoreCase(UUID organizationId, String name);

    boolean existsByOrganizationIdAndNameIgnoreCaseAndIdNot(UUID organizationId, String name, UUID id);

    boolean existsByOrganizationIdAndCodeIgnoreCase(UUID organizationId, String code);

    List<OrgRole> findByCustomTierId(UUID customTierId);
}
