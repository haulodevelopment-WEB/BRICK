package com.brick.profile.repository;

import com.brick.profile.entity.UserSkill;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserSkillRepository extends JpaRepository<UserSkill, UUID> {
    List<UserSkill> findByUserIdOrderByCreatedAtAsc(UUID userId);
    Optional<UserSkill> findByIdAndUserId(UUID id, UUID userId);
}
