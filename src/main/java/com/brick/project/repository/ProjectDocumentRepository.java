package com.brick.project.repository;

import com.brick.project.entity.ProjectDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ProjectDocumentRepository extends JpaRepository<ProjectDocument, UUID> {

    @Query("SELECT d FROM ProjectDocument d LEFT JOIN FETCH d.author WHERE d.project.id = :projectId ORDER BY d.isPinned DESC, d.createdAt DESC")
    List<ProjectDocument> findByProjectIdWithAuthor(@Param("projectId") UUID projectId);

    List<ProjectDocument> findByProjectIdAndCategoryKey(UUID projectId, String categoryKey);

    List<ProjectDocument> findByOrganizationIdAndProjectId(UUID organizationId, UUID projectId);

    @Query("SELECT d FROM ProjectDocument d LEFT JOIN FETCH d.author LEFT JOIN FETCH d.project WHERE d.organization.id = :organizationId ORDER BY d.createdAt DESC")
    List<ProjectDocument> findByOrganizationId(@Param("organizationId") UUID organizationId);

    long countByOrganizationId(UUID organizationId);
}
