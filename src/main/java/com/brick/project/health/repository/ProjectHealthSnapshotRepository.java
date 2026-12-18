package com.brick.project.health.repository;

import com.brick.project.health.entity.ProjectHealthSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectHealthSnapshotRepository extends JpaRepository<ProjectHealthSnapshot, UUID> {
    Optional<ProjectHealthSnapshot> findTopByProjectIdOrderByCalculatedAtDesc(UUID projectId);
    List<ProjectHealthSnapshot> findTop30ByProjectIdOrderByCalculatedAtDesc(UUID projectId);
}
