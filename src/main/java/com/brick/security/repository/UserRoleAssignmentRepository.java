package com.brick.security.repository;

import com.brick.security.entity.UserRoleAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRoleAssignmentRepository extends JpaRepository<UserRoleAssignment, UUID> {

    List<UserRoleAssignment> findByOrganizationIdAndStatus(UUID organizationId, String status);

    @Query("SELECT a FROM UserRoleAssignment a JOIN FETCH a.user JOIN FETCH a.role LEFT JOIN FETCH a.assignedBy " +
            "WHERE a.role.id = :roleId AND a.status = :status ORDER BY a.assignedAt DESC")
    List<UserRoleAssignment> findDetailedByRoleIdAndStatus(@Param("roleId") UUID roleId, @Param("status") String status);

    @Query("SELECT a FROM UserRoleAssignment a JOIN FETCH a.role LEFT JOIN FETCH a.assignedBy " +
            "WHERE a.organization.id = :orgId AND a.user.id = :userId AND a.status = 'ACTIVE' ORDER BY a.assignedAt DESC")
    List<UserRoleAssignment> findActiveByOrganizationIdAndUserId(@Param("orgId") UUID orgId, @Param("userId") UUID userId);

    Optional<UserRoleAssignment> findFirstByOrganizationIdAndUserIdAndStatusOrderByAssignedAtDesc(
            UUID organizationId, UUID userId, String status);

    long countByRoleIdAndStatus(UUID roleId, String status);
}
