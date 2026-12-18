package com.brick.project.repository;

import com.brick.project.entity.ProjectTeamAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ProjectTeamAssignmentRepository extends JpaRepository<ProjectTeamAssignment, UUID> {

    @Query("SELECT pta FROM ProjectTeamAssignment pta " +
           "JOIN FETCH pta.project p " +
           "LEFT JOIN FETCH p.owner " +
           "JOIN FETCH pta.team t " +
           "WHERE pta.organization.id = :orgId AND pta.team.id = :teamId " +
           "ORDER BY p.createdAt DESC")
    List<ProjectTeamAssignment> findByOrganizationIdAndTeamIdWithDetails(
            @Param("orgId") UUID orgId, @Param("teamId") UUID teamId);

    @Query("SELECT pta FROM ProjectTeamAssignment pta " +
           "JOIN FETCH pta.project p " +
           "LEFT JOIN FETCH p.owner " +
           "JOIN FETCH pta.team t " +
           "WHERE pta.organization.id = :orgId AND pta.team.id IN :teamIds " +
           "ORDER BY p.createdAt DESC")
    List<ProjectTeamAssignment> findByOrganizationIdAndTeamIdInWithDetails(
            @Param("orgId") UUID orgId, @Param("teamIds") Collection<UUID> teamIds);

    @Query("SELECT pta FROM ProjectTeamAssignment pta " +
           "JOIN FETCH pta.team t " +
           "LEFT JOIN FETCH t.department " +
           "WHERE pta.project.id = :projectId")
    List<ProjectTeamAssignment> findByProjectIdWithTeam(@Param("projectId") UUID projectId);

    boolean existsByTeamId(UUID teamId);

    long countByTeamIdAndProjectStatusIn(UUID teamId, Collection<com.brick.project.entity.ProjectStatus> statuses);

    void deleteByProjectId(UUID projectId);
}
