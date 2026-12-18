package com.brick.project.health.entity;

import com.brick.organization.entity.Organization;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "project_health_configs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProjectHealthConfig {

    @Id
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Organization organization;

    @Builder.Default
    @Column(name = "task_weight", nullable = false)
    private int taskWeight = 25;

    @Builder.Default
    @Column(name = "schedule_weight", nullable = false)
    private int scheduleWeight = 25;

    @Builder.Default
    @Column(name = "overdue_weight", nullable = false)
    private int overdueWeight = 20;

    @Builder.Default
    @Column(name = "blocker_weight", nullable = false)
    private int blockerWeight = 15;

    @Builder.Default
    @Column(name = "milestone_weight", nullable = false)
    private int milestoneWeight = 10;

    @Builder.Default
    @Column(name = "activity_weight", nullable = false)
    private int activityWeight = 5;

    @Builder.Default
    @Column(name = "inactivity_warning_days", nullable = false)
    private int inactivityWarningDays = 3;

    @Builder.Default
    @Column(name = "inactivity_risk_days", nullable = false)
    private int inactivityRiskDays = 7;

    @Builder.Default
    @Column(name = "inactivity_critical_days", nullable = false)
    private int inactivityCriticalDays = 14;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    public void preSave() {
        if (this.id == null) this.id = UUID.randomUUID();
        this.updatedAt = Instant.now();
        int sum = taskWeight + scheduleWeight + overdueWeight + blockerWeight + milestoneWeight + activityWeight;
        if (sum != 100) {
            throw new IllegalArgumentException("Project health factor weights must sum to 100 (got " + sum + ")");
        }
    }
}
