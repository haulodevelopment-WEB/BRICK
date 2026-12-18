package com.brick.task.repository;

import com.brick.task.entity.TaskSubtask;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface TaskSubtaskRepository extends JpaRepository<TaskSubtask, UUID> {

    List<TaskSubtask> findByTaskIdOrderBySeqNumAsc(UUID taskId);

    List<TaskSubtask> findByTaskIdInOrderBySeqNumAsc(Collection<UUID> taskIds);

    long countByTaskId(UUID taskId);

    long countByTaskIdAndIsCompletedTrue(UUID taskId);
}
