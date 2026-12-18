package com.brick.project.health.repository;

import com.brick.project.health.entity.ProjectHealthConfig;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ProjectHealthConfigRepository extends JpaRepository<ProjectHealthConfig, UUID> {
    Optional<ProjectHealthConfig> findByOrganizationId(UUID organizationId);
}
