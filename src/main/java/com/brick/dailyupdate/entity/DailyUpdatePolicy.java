package com.brick.dailyupdate.entity;

import com.brick.organization.entity.Organization;
import com.brick.project.entity.Project;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "daily_update_policies")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DailyUpdatePolicy {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id")
    private Project project;

    @Column(name = "reporting_frequency", nullable = false, length = 30)
    @Builder.Default
    private String reportingFrequency = "DAILY";

    @Column(name = "working_days", nullable = false, length = 60)
    @Builder.Default
    private String workingDays = "MON,TUE,WED,THU,FRI";

    @Column(name = "submission_deadline_time", nullable = false, length = 10)
    @Builder.Default
    private String submissionDeadlineTime = "17:30";

    @Column(name = "reminder_time", nullable = false, length = 10)
    @Builder.Default
    private String reminderTime = "16:30";

    @Column(name = "late_threshold_time", nullable = false, length = 10)
    @Builder.Default
    private String lateThresholdTime = "17:31";

    @Column(name = "escalation_time", nullable = false, length = 10)
    @Builder.Default
    private String escalationTime = "10:00";

    @Column(name = "allow_edit_after_submit", nullable = false)
    @Builder.Default
    private boolean allowEditAfterSubmit = true;

    @Column(name = "require_approval", nullable = false)
    @Builder.Default
    private boolean requireApproval = false;

    @Column(name = "require_tomorrow_plan", nullable = false)
    @Builder.Default
    private boolean requireTomorrowPlan = false;

    @Column(name = "require_completed_or_progress", nullable = false)
    @Builder.Default
    private boolean requireCompletedOrProgress = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    public void prePersist() {
        if (this.id == null) this.id = UUID.randomUUID();
        if (this.createdAt == null) this.createdAt = Instant.now();
        if (this.updatedAt == null) this.updatedAt = Instant.now();
    }

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = Instant.now();
    }
}
