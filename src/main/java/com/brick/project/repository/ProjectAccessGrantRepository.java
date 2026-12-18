package com.brick.project.repository;

import com.brick.project.entity.ProjectAccessGrant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ProjectAccessGrantRepository extends JpaRepository<ProjectAccessGrant, UUID> {

    @Query("SELECT g FROM ProjectAccessGrant g " +
           "LEFT JOIN FETCH g.grantedBy " +
           "LEFT JOIN FETCH g.permissionSet " +
           "WHERE g.organization.id = :orgId AND g.project.id = :projectId " +
           "ORDER BY g.createdAt DESC")
    List<ProjectAccessGrant> findByOrganizationIdAndProjectIdWithDetails(
            @Param("orgId") UUID orgId, @Param("projectId") UUID projectId);

    List<ProjectAccessGrant> findByOrganizationIdAndProjectIdAndStatus(
            UUID organizationId, UUID projectId, String status);

    List<ProjectAccessGrant> findByOrganizationIdAndGranteeTypeAndGranteeIdAndStatus(
            UUID organizationId, String granteeType, UUID granteeId, String status);

    @Query("SELECT g FROM ProjectAccessGrant g " +
           "JOIN FETCH g.project p " +
           "WHERE g.organization.id = :orgId AND g.status = 'ACTIVE' " +
           "AND ((g.granteeType = 'USER' AND g.granteeId = :userId) " +
           "OR (g.granteeType = 'TEAM' AND g.granteeId IN :teamIds))")
    List<ProjectAccessGrant> findActiveForUserOrTeams(
            @Param("orgId") UUID orgId,
            @Param("userId") UUID userId,
            @Param("teamIds") Collection<UUID> teamIds);
}
