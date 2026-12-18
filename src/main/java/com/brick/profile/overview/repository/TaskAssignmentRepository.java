package com.brick.profile.overview.repository;

import com.brick.profile.overview.entity.TaskAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface TaskAssignmentRepository extends JpaRepository<TaskAssignment, UUID> {

    @Query("SELECT DISTINCT ta.task.id FROM TaskAssignment ta WHERE ta.organization.id = :orgId AND ta.user.id = :userId")
    List<UUID> findDistinctTaskIdsByOrganizationIdAndUserId(@Param("orgId") UUID orgId, @Param("userId") UUID userId);

    List<TaskAssignment> findByTaskIdAndIsActiveTrue(UUID taskId);
}
