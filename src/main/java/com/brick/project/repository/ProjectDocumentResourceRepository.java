package com.brick.project.repository;

import com.brick.project.entity.ProjectDocumentResource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ProjectDocumentResourceRepository extends JpaRepository<ProjectDocumentResource, UUID> {

    @Query("SELECT r FROM ProjectDocumentResource r LEFT JOIN FETCH r.addedBy WHERE r.document.id = :docId ORDER BY r.createdAt ASC")
    List<ProjectDocumentResource> findByDocumentIdWithAddedBy(@Param("docId") UUID docId);

    Optional<ProjectDocumentResource> findByIdAndDocumentId(UUID id, UUID documentId);
}
