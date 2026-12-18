package com.brick.project.repository;

import com.brick.project.entity.ProjectTaskAccess;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ProjectTaskAccessRepository extends JpaRepository<ProjectTaskAccess, UUID> {

    List<ProjectTaskAccess> findByOrganizationIdAndProjectIdAndStatus(
            UUID organizationId, UUID projectId, String status);

    List<ProjectTaskAccess> findByGrantIdAndStatus(UUID grantId, String status);

    @Query("SELECT pta FROM ProjectTaskAccess pta " +
           "JOIN FETCH pta.task t " +
           "LEFT JOIN FETCH pta.grant g " +
           "WHERE pta.organization.id = :orgId AND pta.project.id = :projectId AND pta.status = 'ACTIVE'")
    List<ProjectTaskAccess> findActiveByOrganizationIdAndProjectIdWithTask(
            @Param("orgId") UUID orgId, @Param("projectId") UUID projectId);

    @Query("SELECT pta FROM ProjectTaskAccess pta " +
           "LEFT JOIN FETCH pta.grant g " +
           "WHERE pta.organization.id = :orgId AND pta.task.id = :taskId AND pta.status = 'ACTIVE'")
    List<ProjectTaskAccess> findActiveByOrganizationIdAndTaskId(
            @Param("orgId") UUID orgId, @Param("taskId") UUID taskId);

    @Query("SELECT pta FROM ProjectTaskAccess pta " +
           "JOIN FETCH pta.task t " +
           "JOIN FETCH pta.project p " +
           "LEFT JOIN FETCH pta.grant g " +
           "WHERE pta.organization.id = :orgId AND pta.status = 'ACTIVE' " +
           "AND ((pta.granteeType = 'USER' AND pta.granteeId = :userId) " +
           "OR (pta.granteeType = 'TEAM' AND pta.granteeId IN :teamIds))")
    List<ProjectTaskAccess> findActiveForUserOrTeams(
            @Param("orgId") UUID orgId,
            @Param("userId") UUID userId,
            @Param("teamIds") Collection<UUID> teamIds);
}
