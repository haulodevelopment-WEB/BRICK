package com.brick.profile.repository;

import com.brick.profile.entity.UserSecurityEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface UserSecurityEventRepository extends JpaRepository<UserSecurityEvent, UUID> {
    List<UserSecurityEvent> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);
}
