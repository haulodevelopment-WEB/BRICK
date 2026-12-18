package com.brick.security.repository;

import com.brick.security.entity.PlatformSupportGrant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface PlatformSupportGrantRepository extends JpaRepository<PlatformSupportGrant, UUID> {

    @Query("SELECT g FROM PlatformSupportGrant g " +
           "JOIN FETCH g.platformUser " +
           "JOIN FETCH g.organization " +
           "JOIN FETCH g.grantedByUser " +
           "WHERE g.organization.id = :orgId " +
           "ORDER BY g.createdAt DESC")
    List<PlatformSupportGrant> findByOrganizationIdWithDetails(@Param("orgId") UUID orgId);

    @Query("SELECT g FROM PlatformSupportGrant g " +
           "JOIN FETCH g.platformUser " +
           "JOIN FETCH g.organization " +
           "JOIN FETCH g.grantedByUser " +
           "WHERE g.platformUser.id = :userId AND g.active = true " +
           "ORDER BY g.createdAt DESC")
    List<PlatformSupportGrant> findActiveByPlatformUserIdWithDetails(@Param("userId") UUID userId);
}
