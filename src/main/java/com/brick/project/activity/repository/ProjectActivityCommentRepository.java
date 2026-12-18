package com.brick.project.activity.repository;

import com.brick.project.activity.entity.ProjectActivityComment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ProjectActivityCommentRepository extends JpaRepository<ProjectActivityComment, UUID> {
    @Query("SELECT c FROM ProjectActivityComment c LEFT JOIN FETCH c.author WHERE c.organization.id = :orgId AND c.project.id = :projectId AND c.activityEvent.id = :activityId ORDER BY c.createdAt ASC")
    List<ProjectActivityComment> findByEventWithAuthor(
            @Param("orgId") UUID orgId,
            @Param("projectId") UUID projectId,
            @Param("activityId") UUID activityId);

    long countByActivityEventId(UUID activityEventId);
}
