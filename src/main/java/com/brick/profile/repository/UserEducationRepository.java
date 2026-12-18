package com.brick.profile.repository;

import com.brick.profile.entity.UserEducation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserEducationRepository extends JpaRepository<UserEducation, UUID> {
    List<UserEducation> findByUserIdOrderByEndYearDescStartYearDescCreatedAtDesc(UUID userId);
    Optional<UserEducation> findByIdAndUserId(UUID id, UUID userId);
}
