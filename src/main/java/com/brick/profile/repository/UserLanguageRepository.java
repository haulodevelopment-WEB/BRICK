package com.brick.profile.repository;

import com.brick.profile.entity.UserLanguage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserLanguageRepository extends JpaRepository<UserLanguage, UUID> {
    List<UserLanguage> findByUserIdOrderByCreatedAtAsc(UUID userId);
    Optional<UserLanguage> findByIdAndUserId(UUID id, UUID userId);
}
