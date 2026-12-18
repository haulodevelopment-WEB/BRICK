package com.brick.profile.repository;

import com.brick.profile.entity.UserSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserSessionRepository extends JpaRepository<UserSession, UUID> {
    Optional<UserSession> findBySessionTokenHash(String sessionTokenHash);
    Optional<UserSession> findByIdAndUserId(UUID id, UUID userId);
    List<UserSession> findByUserIdAndIsRevokedFalseOrderByLastActiveAtDesc(UUID userId);
}
