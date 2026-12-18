package com.brick.task.repository;

import com.brick.task.entity.TaskLinkedDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface TaskLinkedDocumentRepository extends JpaRepository<TaskLinkedDocument, UUID> {

    @Query("SELECT tld FROM TaskLinkedDocument tld JOIN FETCH tld.document WHERE tld.task.id = :taskId")
    List<TaskLinkedDocument> findByTaskIdWithDocument(@Param("taskId") UUID taskId);

    @Query("SELECT tld FROM TaskLinkedDocument tld JOIN FETCH tld.task t LEFT JOIN FETCH t.project WHERE tld.document.id = :docId")
    List<TaskLinkedDocument> findByDocumentIdWithTask(@Param("docId") UUID docId);

    long countByTaskId(UUID taskId);
}
