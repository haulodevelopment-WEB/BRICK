package com.brick.settings.repository;

import com.brick.settings.entity.RolePermission;
import com.brick.settings.entity.RolePermissionCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RolePermissionRepository extends JpaRepository<RolePermission, UUID> {

    List<RolePermission> findByOrganizationIdOrderBySortOrderAscRoleCodeAscModuleNameAsc(UUID organizationId);

    List<RolePermission> findByOrganizationIdAndRoleCategoryOrderBySortOrderAscModuleNameAsc(
            UUID organizationId, RolePermissionCategory roleCategory);

    List<RolePermission> findByOrganizationIdAndRoleCode(UUID organizationId, String roleCode);

    Optional<RolePermission> findByOrganizationIdAndRoleCodeAndModuleName(
            UUID organizationId, String roleCode, String moduleName);

    long countByOrganizationId(UUID organizationId);
}
