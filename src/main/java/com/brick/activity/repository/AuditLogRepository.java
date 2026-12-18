package com.brick.activity.repository;

import com.brick.activity.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {
    Page<AuditLog> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId, Pageable pageable);
    Page<AuditLog> findByOrganizationIdAndEntityTypeAndEntityIdOrderByCreatedAtDesc(
            UUID organizationId, String entityType, UUID entityId, Pageable pageable);

    @Query("SELECT a FROM AuditLog a LEFT JOIN FETCH a.actorUser " +
           "WHERE a.organization.id = :orgId " +
           "ORDER BY a.createdAt DESC")
    List<AuditLog> findRecentWithActor(
            @Param("orgId") UUID orgId,
            Pageable pageable);

    @Query("SELECT a FROM AuditLog a LEFT JOIN FETCH a.actorUser " +
           "WHERE a.organization.id = :orgId " +
           "AND a.createdAt >= :fromTs " +
           "AND a.createdAt <= :toTs " +
           "ORDER BY a.createdAt DESC")
    List<AuditLog> findRecentWithActorBetween(
            @Param("orgId") UUID orgId,
            @Param("fromTs") Instant fromTs,
            @Param("toTs") Instant toTs,
            Pageable pageable);

    long countByOrganizationIdAndCreatedAtBetween(UUID organizationId, Instant fromTs, Instant toTs);
}
