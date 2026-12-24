package com.brick.checklist.repository;

import com.brick.checklist.entity.Checklist;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChecklistRepository extends JpaRepository<Checklist, UUID> {

    @Query("""
            SELECT c FROM Checklist c
            LEFT JOIN FETCH c.project
            WHERE c.organization.id = :orgId
              AND c.owner.id = :ownerId
              AND c.deletedAt IS NULL
            ORDER BY c.pinned DESC, c.updatedAt DESC
            """)
    List<Checklist> findActiveByOrgAndOwner(@Param("orgId") UUID orgId, @Param("ownerId") UUID ownerId);

    @Query("""
            SELECT c FROM Checklist c
            LEFT JOIN FETCH c.project
            WHERE c.organization.id = :orgId
              AND c.owner.id = :ownerId
              AND c.deletedAt IS NOT NULL
            ORDER BY c.deletedAt DESC
            """)
    List<Checklist> findTrashedByOrgAndOwner(@Param("orgId") UUID orgId, @Param("ownerId") UUID ownerId);

    @Query("""
            SELECT c FROM Checklist c
            LEFT JOIN FETCH c.project
            WHERE c.id = :id
              AND c.organization.id = :orgId
              AND c.owner.id = :ownerId
            """)
    Optional<Checklist> findByIdAndOrgAndOwner(
            @Param("id") UUID id,
            @Param("orgId") UUID orgId,
            @Param("ownerId") UUID ownerId
    );

    @Query("""
            SELECT COUNT(c) FROM Checklist c
            WHERE c.organization.id = :orgId
              AND c.owner.id = :ownerId
              AND c.deletedAt IS NULL
              AND c.status = com.brick.checklist.entity.Checklist$Status.ACTIVE
            """)
    long countActiveListsByOrgAndOwner(@Param("orgId") UUID orgId, @Param("ownerId") UUID ownerId);

    @Query("""
            SELECT COUNT(c) FROM Checklist c
            WHERE c.project.id = :projectId
              AND c.deletedAt IS NULL
              AND c.status = com.brick.checklist.entity.Checklist$Status.ACTIVE
              AND EXISTS (
                  SELECT 1 FROM ChecklistItem i
                  WHERE i.checklist.id = c.id
                    AND i.done = false
              )
            """)
    long countActiveIncompleteByProjectId(@Param("projectId") UUID projectId);

    @Query("""
            SELECT c FROM Checklist c
            WHERE c.organization.id = :orgId
              AND c.owner.id = :ownerId
              AND c.deletedAt IS NULL
              AND c.status = com.brick.checklist.entity.Checklist$Status.ACTIVE
              AND c.recurrence <> com.brick.checklist.entity.Checklist$Recurrence.NONE
            """)
    List<Checklist> findActiveRecurringByOrgAndOwner(
            @Param("orgId") UUID orgId,
            @Param("ownerId") UUID ownerId
    );

    @Query("""
            SELECT c FROM Checklist c
            JOIN FETCH c.organization
            JOIN FETCH c.owner
            WHERE c.deletedAt IS NULL
              AND c.status = com.brick.checklist.entity.Checklist$Status.ACTIVE
              AND c.recurrence <> com.brick.checklist.entity.Checklist$Recurrence.NONE
            """)
    List<Checklist> findActiveRecurring();

    /**
     * Atomic conditional UPDATE claim: only one concurrent caller transitions
     * last_reset_date forward to :today and receives updatedRows == 1.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Checklist c
               SET c.lastResetDate = :today
             WHERE c.id = :id
               AND (c.lastResetDate IS NULL OR c.lastResetDate < :today)
            """)
    int claimResetDate(@Param("id") UUID id, @Param("today") LocalDate today);

    @Modifying
    @Query("DELETE FROM Checklist c WHERE c.deletedAt IS NOT NULL AND c.deletedAt < :cutoff")
    int deleteTrashedBefore(@Param("cutoff") Instant cutoff);
}
