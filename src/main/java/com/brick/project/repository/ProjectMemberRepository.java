package com.brick.project.repository;

import com.brick.project.entity.ProjectMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, UUID> {

    @Query("SELECT m FROM ProjectMember m JOIN FETCH m.user WHERE m.project.id = :projectId ORDER BY m.createdAt ASC")
    List<ProjectMember> findByProjectIdWithUser(@Param("projectId") UUID projectId);

    List<ProjectMember> findByOrganizationIdAndProjectId(UUID organizationId, UUID projectId);

    List<ProjectMember> findByOrganizationIdAndProjectIdAndStatus(UUID organizationId, UUID projectId, String status);

    List<ProjectMember> findByOrganizationIdAndUserIdAndStatus(UUID organizationId, UUID userId, String status);

    boolean existsByProjectIdAndUserId(UUID projectId, UUID userId);

    boolean existsByProjectIdAndUserIdAndStatus(UUID projectId, UUID userId, String status);

    long countByProjectId(UUID projectId);
}
