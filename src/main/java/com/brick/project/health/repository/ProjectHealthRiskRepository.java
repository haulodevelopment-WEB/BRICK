package com.brick.project.health.repository;

import com.brick.project.health.entity.ProjectHealthRisk;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ProjectHealthRiskRepository extends JpaRepository<ProjectHealthRisk, UUID> {
    List<ProjectHealthRisk> findByProjectIdAndStatusOrderByDetectedAtDesc(UUID projectId, String status);
    List<ProjectHealthRisk> findByProjectIdOrderByDetectedAtDesc(UUID projectId);
}
