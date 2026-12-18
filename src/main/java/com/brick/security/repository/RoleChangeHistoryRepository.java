package com.brick.security.repository;

import com.brick.security.entity.RoleChangeHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface RoleChangeHistoryRepository extends JpaRepository<RoleChangeHistory, UUID> {

    @Query("SELECT h FROM RoleChangeHistory h LEFT JOIN FETCH h.actor WHERE h.role.id = :roleId ORDER BY h.createdAt DESC")
    List<RoleChangeHistory> findDetailedByRoleIdOrderByCreatedAtDesc(@Param("roleId") UUID roleId);
}
