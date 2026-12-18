package com.brick.project.repository;

import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectRepository extends JpaRepository<Project, UUID> {

    @Query("SELECT p FROM Project p LEFT JOIN FETCH p.owner WHERE p.organization.id = :orgId ORDER BY p.createdAt DESC")
    List<Project> findByOrganizationIdWithDetails(@Param("orgId") UUID orgId);

    @Query("SELECT p FROM Project p LEFT JOIN FETCH p.owner WHERE p.organization.id = :orgId AND p.id = :projectId")
    Optional<Project> findByOrganizationIdAndId(@Param("orgId") UUID orgId, @Param("projectId") UUID projectId);

    Optional<Project> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<Project> findByOrganizationId(UUID organizationId, org.springframework.data.domain.Pageable pageable);

    List<Project> findByOrganizationId(UUID organizationId);

    long countByOrganizationId(UUID orgId);

    long countByOrganizationIdAndOwnerIsNull(UUID orgId);

    @Query("SELECT p FROM Project p LEFT JOIN FETCH p.owner WHERE p.organization.id = :orgId AND p.owner IS NULL ORDER BY p.createdAt DESC")
    List<Project> findUnassignedByOrganizationId(@Param("orgId") UUID orgId);

    long countByOrganizationIdAndStatus(UUID orgId, ProjectStatus status);

    long countByOrganizationIdAndStatusIn(UUID orgId, Collection<ProjectStatus> statuses);

    long countByOrganizationIdAndCreatedAtBetween(UUID orgId, Instant fromTs, Instant toTs);
}
