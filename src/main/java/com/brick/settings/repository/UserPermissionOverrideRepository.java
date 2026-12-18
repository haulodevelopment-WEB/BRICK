package com.brick.settings.repository;

import com.brick.settings.entity.UserPermissionOverride;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface UserPermissionOverrideRepository extends JpaRepository<UserPermissionOverride, UUID> {

    @Query("SELECT o FROM UserPermissionOverride o " +
           "JOIN FETCH o.user " +
           "LEFT JOIN FETCH o.grantedBy " +
           "WHERE o.organization.id = :orgId AND o.active = true " +
           "ORDER BY o.createdAt DESC")
    List<UserPermissionOverride> findActiveByOrganizationIdWithUsers(@Param("orgId") UUID orgId);

    List<UserPermissionOverride> findByOrganizationIdAndUserIdAndActiveTrue(UUID orgId, UUID userId);

    List<UserPermissionOverride> findByOrganizationIdAndUserIdAndModuleNameIgnoreCaseAndActiveTrue(
            UUID orgId, UUID userId, String moduleName);
}
