package com.brick.project.health.entity;

import com.brick.organization.entity.Organization;
import com.brick.project.entity.Project;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "project_health_snapshots")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProjectHealthSnapshot {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Project project;

    @Column(name = "health_score", nullable = false)
    private int healthScore;

    @Column(name = "health_status", nullable = false, length = 30)
    private String healthStatus;

    @Column(name = "task_score", nullable = false)
    private double taskScore;

    @Column(name = "schedule_score", nullable = false)
    private double scheduleScore;

    @Column(name = "overdue_score", nullable = false)
    private double overdueScore;

    @Column(name = "blocker_score", nullable = false)
    private double blockerScore;

    @Column(name = "milestone_score", nullable = false)
    private double milestoneScore;

    @Column(name = "activity_score", nullable = false)
    private double activityScore;

    @Column(name = "task_completion_pct", nullable = false)
    private double taskCompletionPct;

    @Column(name = "schedule_performance_pct", nullable = false)
    private double schedulePerformancePct;

    @Column(name = "open_blockers_count", nullable = false)
    private int openBlockersCount;

    @Column(name = "overdue_tasks_count", nullable = false)
    private int overdueTasksCount;

    @Builder.Default
    @Column(name = "calculation_version", nullable = false, length = 30)
    private String calculationVersion = "1.0";

    @Column(name = "calculated_at", nullable = false)
    private Instant calculatedAt;

    @PrePersist
    public void prePersist() {
        if (this.id == null) this.id = UUID.randomUUID();
        if (this.calculatedAt == null) this.calculatedAt = Instant.now();
        if (this.calculationVersion == null) this.calculationVersion = "1.0";
    }
}
