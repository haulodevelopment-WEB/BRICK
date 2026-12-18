package com.brick.project.repository;

import com.brick.project.entity.ProjectDocumentHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ProjectDocumentHistoryRepository extends JpaRepository<ProjectDocumentHistory, UUID> {

    @Query("SELECT h FROM ProjectDocumentHistory h LEFT JOIN FETCH h.editor WHERE h.document.id = :docId ORDER BY h.editedAt DESC")
    List<ProjectDocumentHistory> findByDocumentIdWithEditorOrderByEditedAtDesc(@Param("docId") UUID docId);
}
