package com.brick.task.entity;

import com.brick.organization.entity.Organization;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectMilestone;
import com.brick.user.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "tasks")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Task {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id")
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "milestone_id")
    private ProjectMilestone milestone;

    @Column(name = "task_code", length = 50)
    private String taskCode;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "is_blocked", nullable = false)
    @Builder.Default
    private boolean isBlocked = false;

    @Column(name = "blocker_reason", length = 255)
    private String blockerReason;

    @Column(name = "subtasks_count", nullable = false)
    @Builder.Default
    private int subtasksCount = 0;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignee_id")
    private User assignee;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "creator_id", nullable = false)
    private User creator;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false, length = 30)
    @Builder.Default
    private TaskPriority priority = TaskPriority.MEDIUM;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    private TaskStatus status = TaskStatus.TODO;

    @Enumerated(EnumType.STRING)
    @Column(name = "kanban_column", nullable = false, length = 30)
    @Builder.Default
    private KanbanColumn kanbanColumn = KanbanColumn.NOW;

    @Column(name = "column_order", nullable = false)
    @Builder.Default
    private int columnOrder = 0;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "estimated_hours")
    private Double estimatedHours;

    @Column(name = "progress_percent")
    private Integer progressPercent;

    @Builder.Default
    @Column(name = "approved_due_date_extension", nullable = false)
    private boolean approvedDueDateExtension = false;

    @Column(name = "source_type", length = 30)
    private String sourceType;

    @Column(name = "source_id")
    private UUID sourceId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    public void prePersist() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.priority == null) {
            this.priority = TaskPriority.MEDIUM;
        }
        if (this.status == null) {
            this.status = TaskStatus.TODO;
        }
        if (this.kanbanColumn == null) {
            this.kanbanColumn = KanbanColumn.NOW;
        }
        if ((this.status == TaskStatus.IN_PROGRESS || this.status == TaskStatus.IN_REVIEW || this.status == TaskStatus.COMPLETED)
                && this.startedAt == null) {
            this.startedAt = Instant.now();
        }
        if (this.status == TaskStatus.COMPLETED && this.completedAt == null) {
            this.completedAt = Instant.now();
        }
    }

    @PreUpdate
    public void preUpdate() {
        if ((this.status == TaskStatus.IN_PROGRESS || this.status == TaskStatus.IN_REVIEW || this.status == TaskStatus.COMPLETED)
                && this.startedAt == null) {
            this.startedAt = Instant.now();
        }
        if (this.status == TaskStatus.COMPLETED && this.completedAt == null) {
            this.completedAt = Instant.now();
        } else if (this.status != TaskStatus.COMPLETED) {
            this.completedAt = null;
        }
    }
}
