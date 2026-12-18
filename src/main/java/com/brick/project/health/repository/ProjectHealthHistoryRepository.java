package com.brick.project.health.repository;

import com.brick.project.health.entity.ProjectHealthHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ProjectHealthHistoryRepository extends JpaRepository<ProjectHealthHistory, UUID> {
    List<ProjectHealthHistory> findTop50ByProjectIdOrderByCalculatedAtDesc(UUID projectId);
}
