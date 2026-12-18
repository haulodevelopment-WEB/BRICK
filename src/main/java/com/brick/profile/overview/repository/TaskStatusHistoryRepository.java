package com.brick.profile.overview.repository;

import com.brick.profile.overview.entity.TaskStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface TaskStatusHistoryRepository extends JpaRepository<TaskStatusHistory, UUID> {

    List<TaskStatusHistory> findByTaskIdOrderByChangedAtAsc(UUID taskId);

    @Query("""
            SELECT COUNT(DISTINCT h.task.id) FROM TaskStatusHistory h
            WHERE h.organization.id = :orgId
              AND h.task.id IN :taskIds
              AND h.isReopen = true
              AND h.changedAt >= :fromTs AND h.changedAt <= :toTs
            """)
    long countDistinctReopenedTasksInRange(
            @Param("orgId") UUID orgId,
            @Param("taskIds") Collection<UUID> taskIds,
            @Param("fromTs") Instant fromTs,
            @Param("toTs") Instant toTs);
}
