package com.brick.security.repository;

import com.brick.security.entity.RoleScopeAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface RoleScopeAssignmentRepository extends JpaRepository<RoleScopeAssignment, UUID> {

    List<RoleScopeAssignment> findByRoleIdOrderByCreatedAtAsc(UUID roleId);

    @Modifying
    @Query("DELETE FROM RoleScopeAssignment s WHERE s.role.id = :roleId")
    void deleteByRoleId(@Param("roleId") UUID roleId);
}
