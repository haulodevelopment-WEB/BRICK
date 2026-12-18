package com.brick.security.repository;

import com.brick.security.entity.OrgRolePermission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface OrgRolePermissionRepository extends JpaRepository<OrgRolePermission, UUID> {

    List<OrgRolePermission> findByRoleId(UUID roleId);

    List<OrgRolePermission> findByRoleIdIn(List<UUID> roleIds);

    long countByRoleId(UUID roleId);

    @Modifying
    @Query("DELETE FROM OrgRolePermission p WHERE p.role.id = :roleId")
    void deleteByRoleId(@Param("roleId") UUID roleId);
}
