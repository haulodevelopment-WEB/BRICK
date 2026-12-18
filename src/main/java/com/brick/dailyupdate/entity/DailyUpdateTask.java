package com.brick.dailyupdate.entity;

import com.brick.organization.entity.Organization;
import com.brick.project.entity.Project;
import com.brick.task.entity.Task;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "daily_update_tasks")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DailyUpdateTask {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "daily_update_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private DailyUpdate dailyUpdate;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id")
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "task_id", nullable = false)
    private Task task;

    @Column(name = "task_code", length = 50)
    private String taskCode;

    @Column(name = "task_title", nullable = false, length = 255)
    private String taskTitle;

    @Column(name = "task_status_snapshot", length = 40)
    private String taskStatusSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(name = "relation_type", nullable = false, length = 30)
    @Builder.Default
    private DailyUpdateTaskRelation relationType = DailyUpdateTaskRelation.COMPLETED;

    @Column(name = "mark_completed_requested", nullable = false)
    @Builder.Default
    private boolean markCompletedRequested = false;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    public void prePersist() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.relationType == null) {
            this.relationType = DailyUpdateTaskRelation.COMPLETED;
        }
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}
