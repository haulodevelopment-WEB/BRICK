package com.brick.profile.overview.service;

import com.brick.profile.overview.entity.TaskAssignment;
import com.brick.profile.overview.entity.TaskStatusHistory;
import com.brick.profile.overview.repository.TaskAssignmentRepository;
import com.brick.profile.overview.repository.TaskStatusHistoryRepository;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskStatus;
import com.brick.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class TaskHistoryService {

    private final TaskAssignmentRepository taskAssignmentRepository;
    private final TaskStatusHistoryRepository taskStatusHistoryRepository;

    @Transactional
    public void recordTaskCreated(Task task, User actor) {
        if (task == null || task.getOrganization() == null) return;

        if (task.getAssignee() != null) {
            taskAssignmentRepository.save(TaskAssignment.builder()
                    .organization(task.getOrganization())
                    .task(task)
                    .user(task.getAssignee())
                    .assignedBy(actor)
                    .assignedAt(task.getCreatedAt() != null ? task.getCreatedAt() : Instant.now())
                    .isActive(true)
                    .build());
        }

        taskStatusHistoryRepository.save(TaskStatusHistory.builder()
                .organization(task.getOrganization())
                .task(task)
                .changedByUser(actor)
                .fromStatus(null)
                .toStatus(task.getStatus().name())
                .isReopen(false)
                .note("Task created")
                .changedAt(Instant.now())
                .build());
    }

    @Transactional
    public void recordStatusTransition(Task task, TaskStatus fromStatus, TaskStatus toStatus, User actor, String note) {
        if (task == null || task.getOrganization() == null || toStatus == null) return;
        if (fromStatus == toStatus) return;

        boolean isReopen = fromStatus == TaskStatus.COMPLETED && toStatus != TaskStatus.COMPLETED && toStatus != TaskStatus.CANCELLED;
        taskStatusHistoryRepository.save(TaskStatusHistory.builder()
                .organization(task.getOrganization())
                .task(task)
                .changedByUser(actor)
                .fromStatus(fromStatus != null ? fromStatus.name() : null)
                .toStatus(toStatus.name())
                .isReopen(isReopen)
                .note(note)
                .changedAt(Instant.now())
                .build());
    }

    @Transactional
    public void recordAssigneeChange(Task task, User newAssignee, User actor) {
        if (task == null || task.getOrganization() == null) return;
        Instant now = Instant.now();

        for (TaskAssignment active : taskAssignmentRepository.findByTaskIdAndIsActiveTrue(task.getId())) {
            if (newAssignee != null && Objects.equals(active.getUser().getId(), newAssignee.getId())) {
                return;
            }
            active.setIsActive(false);
            active.setUnassignedAt(now);
            taskAssignmentRepository.save(active);
        }

        if (newAssignee != null) {
            taskAssignmentRepository.save(TaskAssignment.builder()
                    .organization(task.getOrganization())
                    .task(task)
                    .user(newAssignee)
                    .assignedBy(actor)
                    .assignedAt(now)
                    .isActive(true)
                    .build());
        }
    }
}
