package com.brick.dailyupdate.repository;

import com.brick.dailyupdate.entity.BlockerStatus;
import com.brick.dailyupdate.entity.DailyUpdateBlocker;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface DailyUpdateBlockerRepository extends JpaRepository<DailyUpdateBlocker, UUID> {

    @Query("SELECT b FROM DailyUpdateBlocker b " +
           "JOIN FETCH b.reporter r " +
           "LEFT JOIN FETCH b.relatedTask rt " +
           "LEFT JOIN FETCH b.assistanceFromUser afu " +
           "LEFT JOIN FETCH b.assistanceFromTeam aft " +
           "WHERE b.dailyUpdate.id = :updateId " +
           "ORDER BY b.createdAt ASC")
    List<DailyUpdateBlocker> findByDailyUpdateIdWithDetails(@Param("updateId") UUID updateId);

    @Query("SELECT b FROM DailyUpdateBlocker b " +
           "JOIN FETCH b.reporter r " +
           "LEFT JOIN FETCH b.relatedTask rt " +
           "LEFT JOIN FETCH b.assistanceFromUser afu " +
           "LEFT JOIN FETCH b.assistanceFromTeam aft " +
           "WHERE b.dailyUpdate.id IN :updateIds " +
           "ORDER BY b.createdAt ASC")
    List<DailyUpdateBlocker> findByDailyUpdateIdInWithDetails(@Param("updateIds") Collection<UUID> updateIds);

    @Query("SELECT b FROM DailyUpdateBlocker b " +
           "JOIN FETCH b.reporter r " +
           "LEFT JOIN FETCH b.project p " +
           "LEFT JOIN FETCH b.relatedTask rt " +
           "LEFT JOIN FETCH b.assistanceFromUser afu " +
           "LEFT JOIN FETCH b.assistanceFromTeam aft " +
           "WHERE b.organization.id = :orgId " +
           "AND b.project.id = :projectId " +
           "ORDER BY b.createdAt DESC")
    List<DailyUpdateBlocker> findByOrganizationIdAndProjectIdOrderByCreatedAtDesc(
            @Param("orgId") UUID orgId,
            @Param("projectId") UUID projectId);

    long countByOrganizationIdAndProjectIdAndStatusIn(
            UUID orgId, UUID projectId, Collection<BlockerStatus> statuses);

    @Query("SELECT b FROM DailyUpdateBlocker b " +
           "JOIN FETCH b.reporter r " +
           "LEFT JOIN FETCH b.project p " +
           "WHERE b.organization.id = :orgId " +
           "AND b.reporter.id = :userId " +
           "ORDER BY b.createdAt DESC")
    List<DailyUpdateBlocker> findByOrganizationIdAndReporterId(
            @Param("orgId") UUID orgId,
            @Param("userId") UUID userId);

    void deleteByDailyUpdateId(UUID dailyUpdateId);
}
