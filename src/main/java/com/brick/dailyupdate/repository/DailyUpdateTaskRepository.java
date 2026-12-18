package com.brick.dailyupdate.repository;

import com.brick.dailyupdate.entity.DailyUpdateTask;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface DailyUpdateTaskRepository extends JpaRepository<DailyUpdateTask, UUID> {

    List<DailyUpdateTask> findByDailyUpdateIdOrderByCreatedAtAsc(UUID dailyUpdateId);

    @Query("SELECT t FROM DailyUpdateTask t WHERE t.dailyUpdate.id IN :updateIds ORDER BY t.createdAt ASC")
    List<DailyUpdateTask> findByDailyUpdateIdIn(@Param("updateIds") Collection<UUID> updateIds);

    void deleteByDailyUpdateId(UUID dailyUpdateId);
}
