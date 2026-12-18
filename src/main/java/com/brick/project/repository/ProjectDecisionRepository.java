package com.brick.project.repository;

import com.brick.project.entity.DecisionStatus;
import com.brick.project.entity.ProjectDecision;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ProjectDecisionRepository extends JpaRepository<ProjectDecision, UUID> {

    @Query("SELECT d FROM ProjectDecision d LEFT JOIN FETCH d.decider WHERE d.project.id = :projectId ORDER BY d.dueDate ASC NULLS LAST, d.createdAt DESC")
    List<ProjectDecision> findByProjectIdWithDecider(@Param("projectId") UUID projectId);

    List<ProjectDecision> findByOrganizationIdAndProjectIdOrderByDueDateAsc(UUID organizationId, UUID projectId);

    long countByProjectIdAndStatus(UUID projectId, DecisionStatus status);

    @Query("SELECT d FROM ProjectDecision d LEFT JOIN FETCH d.decider LEFT JOIN FETCH d.project WHERE d.organization.id = :organizationId ORDER BY d.createdAt DESC")
    List<ProjectDecision> findByOrganizationId(@Param("organizationId") UUID organizationId);
}
