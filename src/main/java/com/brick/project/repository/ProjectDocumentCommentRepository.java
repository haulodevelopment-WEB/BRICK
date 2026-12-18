package com.brick.project.repository;

import com.brick.project.entity.ProjectDocumentComment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ProjectDocumentCommentRepository extends JpaRepository<ProjectDocumentComment, UUID> {

    @Query("SELECT c FROM ProjectDocumentComment c LEFT JOIN FETCH c.author WHERE c.document.id = :docId ORDER BY c.createdAt ASC")
    List<ProjectDocumentComment> findByDocumentIdWithAuthor(@Param("docId") UUID docId);

    Optional<ProjectDocumentComment> findByIdAndDocumentId(UUID id, UUID documentId);
}
