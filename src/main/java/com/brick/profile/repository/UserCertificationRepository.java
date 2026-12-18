package com.brick.profile.repository;

import com.brick.profile.entity.UserCertification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserCertificationRepository extends JpaRepository<UserCertification, UUID> {
    List<UserCertification> findByUserIdOrderByIssuedDateDescCreatedAtDesc(UUID userId);
    Optional<UserCertification> findByIdAndUserId(UUID id, UUID userId);
}
