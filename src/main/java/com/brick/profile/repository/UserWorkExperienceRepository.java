package com.brick.profile.repository;

import com.brick.profile.entity.UserWorkExperience;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserWorkExperienceRepository extends JpaRepository<UserWorkExperience, UUID> {
    List<UserWorkExperience> findByUserIdOrderByIsCurrentDescStartDateDescCreatedAtDesc(UUID userId);
    Optional<UserWorkExperience> findByIdAndUserId(UUID id, UUID userId);
}
