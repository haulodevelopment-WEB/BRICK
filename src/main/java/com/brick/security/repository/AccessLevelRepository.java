package com.brick.security.repository;

import com.brick.security.entity.AccessLevel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccessLevelRepository extends JpaRepository<AccessLevel, UUID> {
    List<AccessLevel> findAllByOrderByHierarchyOrderAsc();
    Optional<AccessLevel> findByCodeIgnoreCase(String code);
}
