package com.brick.note.repository;

import com.brick.note.entity.Note;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NoteRepository extends JpaRepository<Note, UUID> {

    @Query("""
            SELECT DISTINCT n FROM Note n
            LEFT JOIN FETCH n.project
            LEFT JOIN FETCH n.task
            WHERE n.organization.id = :orgId
              AND n.owner.id = :ownerId
              AND n.deletedAt IS NULL
            ORDER BY n.pinned DESC, n.updatedAt DESC
            """)
    List<Note> findActiveByOrgAndOwner(@Param("orgId") UUID orgId, @Param("ownerId") UUID ownerId);

    @Query("""
            SELECT DISTINCT n FROM Note n
            LEFT JOIN FETCH n.project
            LEFT JOIN FETCH n.task
            WHERE n.organization.id = :orgId
              AND n.owner.id = :ownerId
              AND n.deletedAt IS NOT NULL
            ORDER BY n.deletedAt DESC
            """)
    List<Note> findTrashedByOrgAndOwner(@Param("orgId") UUID orgId, @Param("ownerId") UUID ownerId);

    @Query("""
            SELECT n FROM Note n
            LEFT JOIN FETCH n.project
            LEFT JOIN FETCH n.task
            WHERE n.id = :id
              AND n.organization.id = :orgId
              AND n.owner.id = :ownerId
            """)
    Optional<Note> findByIdAndOrgAndOwner(
            @Param("id") UUID id,
            @Param("orgId") UUID orgId,
            @Param("ownerId") UUID ownerId
    );

    @Query("""
            SELECT DISTINCT t FROM Note n JOIN n.tags t
            WHERE n.organization.id = :orgId
              AND n.owner.id = :ownerId
              AND n.deletedAt IS NULL
            ORDER BY t ASC
            """)
    List<String> findDistinctTagsByOrgAndOwner(@Param("orgId") UUID orgId, @Param("ownerId") UUID ownerId);

    @Query("""
            SELECT COUNT(n) FROM Note n
            WHERE n.organization.id = :orgId
              AND n.owner.id = :ownerId
              AND n.deletedAt IS NULL
            """)
    long countActiveByOrgAndOwner(@Param("orgId") UUID orgId, @Param("ownerId") UUID ownerId);

    @Modifying
    @Query("DELETE FROM Note n WHERE n.deletedAt IS NOT NULL AND n.deletedAt < :cutoff")
    int deleteTrashedBefore(@Param("cutoff") Instant cutoff);
}
