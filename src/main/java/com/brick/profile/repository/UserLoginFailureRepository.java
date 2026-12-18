package com.brick.profile.repository;

import com.brick.profile.entity.UserLoginFailure;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface UserLoginFailureRepository extends JpaRepository<UserLoginFailure, UUID> {
    Page<UserLoginFailure> findByOrganizationIdAndUserIdOrderByAttemptedAtDesc(
            UUID organizationId, UUID userId, Pageable pageable);
}
