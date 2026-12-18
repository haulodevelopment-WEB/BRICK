package com.brick.project.activity.repository;

import com.brick.project.activity.entity.UserProjectActivityCursor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserProjectActivityCursorRepository extends JpaRepository<UserProjectActivityCursor, UUID> {
    Optional<UserProjectActivityCursor> findByOrganizationIdAndProjectIdAndUserId(
            UUID organizationId, UUID projectId, UUID userId);
}
