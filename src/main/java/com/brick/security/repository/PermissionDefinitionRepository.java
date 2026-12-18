package com.brick.security.repository;

import com.brick.security.entity.PermissionDefinition;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PermissionDefinitionRepository extends JpaRepository<PermissionDefinition, UUID> {

    List<PermissionDefinition> findAllByOrderBySortOrderAscCodeAsc();

    Optional<PermissionDefinition> findByCodeIgnoreCase(String code);

    boolean existsByCode(String code);
}
