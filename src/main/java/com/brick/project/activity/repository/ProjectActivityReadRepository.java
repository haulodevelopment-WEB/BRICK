package com.brick.project.activity.repository;

import com.brick.project.activity.entity.ProjectActivityRead;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ProjectActivityReadRepository extends JpaRepository<ProjectActivityRead, UUID> {
    List<ProjectActivityRead> findByOrganizationIdAndProjectIdAndUserId(
            UUID organizationId, UUID projectId, UUID userId);

    boolean existsByActivityEventIdAndUserId(UUID activityEventId, UUID userId);
}
