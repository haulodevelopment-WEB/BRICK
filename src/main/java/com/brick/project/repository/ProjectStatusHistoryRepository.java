package com.brick.project.repository;

import com.brick.project.entity.ProjectStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ProjectStatusHistoryRepository extends JpaRepository<ProjectStatusHistory, UUID> {

    @Query("""
            SELECT h FROM ProjectStatusHistory h
            LEFT JOIN FETCH h.changedBy u
            WHERE h.organization.id = :orgId AND h.project.id = :projectId
            ORDER BY h.changedAt DESC
            """)
    List<ProjectStatusHistory> findByOrganizationIdAndProjectIdWithActor(
            @Param("orgId") UUID orgId,
            @Param("projectId") UUID projectId
    );
}
