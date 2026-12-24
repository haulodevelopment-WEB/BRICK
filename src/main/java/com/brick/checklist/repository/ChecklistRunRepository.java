package com.brick.checklist.repository;

import com.brick.checklist.entity.ChecklistRun;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface ChecklistRunRepository extends JpaRepository<ChecklistRun, UUID> {

    List<ChecklistRun> findTop30ByChecklistIdOrderByRunDateDesc(UUID checklistId);

    boolean existsByChecklistIdAndRunDate(UUID checklistId, LocalDate runDate);

    @Query("""
            SELECT r FROM ChecklistRun r
            WHERE r.organization.id = :orgId
              AND r.owner.id = :ownerId
              AND r.runDate >= :fromDate
              AND r.runDate <= :toDate
            ORDER BY r.runDate DESC
            """)
    List<ChecklistRun> findByOrgOwnerAndDateRange(
            @Param("orgId") UUID orgId,
            @Param("ownerId") UUID ownerId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate
    );
}
