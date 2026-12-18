package com.brick.project.activity.repository;

import com.brick.project.activity.entity.ProjectActivityMention;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectActivityMentionRepository extends JpaRepository<ProjectActivityMention, UUID> {
    List<ProjectActivityMention> findByOrganizationIdAndProjectIdAndMentionedUserId(
            UUID organizationId, UUID projectId, UUID mentionedUserId);

    Optional<ProjectActivityMention> findByActivityEventIdAndMentionedUserId(UUID activityEventId, UUID mentionedUserId);

    long countByOrganizationIdAndProjectIdAndMentionedUserIdAndIsReadFalse(
            UUID organizationId, UUID projectId, UUID mentionedUserId);
}
