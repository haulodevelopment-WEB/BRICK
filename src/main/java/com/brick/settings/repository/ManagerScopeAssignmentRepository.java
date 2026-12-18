package com.brick.settings.repository;

import com.brick.settings.entity.ManagerScopeAssignment;
import com.brick.settings.entity.ManagerScopeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ManagerScopeAssignmentRepository extends JpaRepository<ManagerScopeAssignment, UUID> {

    @Query("SELECT m FROM ManagerScopeAssignment m " +
           "JOIN FETCH m.user " +
           "LEFT JOIN FETCH m.employee " +
           "LEFT JOIN FETCH m.department " +
           "LEFT JOIN FETCH m.team " +
           "LEFT JOIN FETCH m.project " +
           "WHERE m.organization.id = :orgId AND m.active = true " +
           "ORDER BY m.createdAt DESC")
    List<ManagerScopeAssignment> findActiveByOrganizationIdWithDetails(@Param("orgId") UUID orgId);

    @Query("SELECT m FROM ManagerScopeAssignment m " +
           "LEFT JOIN FETCH m.department " +
           "LEFT JOIN FETCH m.team " +
           "LEFT JOIN FETCH m.project " +
           "WHERE m.organization.id = :orgId AND m.user.id = :userId AND m.active = true")
    List<ManagerScopeAssignment> findActiveByOrganizationIdAndUserIdWithDetails(
            @Param("orgId") UUID orgId,
            @Param("userId") UUID userId);

    boolean existsByOrganizationIdAndUserIdAndScopeTypeAndActiveTrue(
            UUID orgId, UUID userId, ManagerScopeType scopeType);

    boolean existsByOrganizationIdAndUserIdAndDepartmentIdAndActiveTrue(
            UUID orgId, UUID userId, UUID departmentId);

    boolean existsByOrganizationIdAndUserIdAndTeamIdAndActiveTrue(
            UUID orgId, UUID userId, UUID teamId);

    boolean existsByOrganizationIdAndUserIdAndProjectIdAndActiveTrue(
            UUID orgId, UUID userId, UUID projectId);
}
