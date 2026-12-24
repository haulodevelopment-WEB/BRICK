package com.brick.dailyupdate.entity;

import com.brick.organization.entity.Organization;
import com.brick.project.entity.Project;
import com.brick.user.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "daily_updates")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DailyUpdate {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id")
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "update_date", nullable = false)
    private LocalDate updateDate;

    @Column(name = "work_completed", columnDefinition = "TEXT")
    private String workCompleted;

    @Column(name = "completed_summary", columnDefinition = "TEXT")
    private String completedSummary;

    @Column(name = "other_work_completed", columnDefinition = "TEXT")
    private String otherWorkCompleted;

    @Column(name = "progress_summary", columnDefinition = "TEXT")
    private String progressSummary;

    @Column(name = "work_planned", columnDefinition = "TEXT")
    private String workPlanned;

    @Column(name = "tomorrow_plan", columnDefinition = "TEXT")
    private String tomorrowPlan;

    @Column(name = "blockers", columnDefinition = "TEXT")
    private String blockers;

    @Column(name = "additional_notes", columnDefinition = "TEXT")
    private String additionalNotes;

    @Column(name = "working_hours_label", length = 100)
    private String workingHoursLabel;

    @Column(name = "total_work_minutes", nullable = false)
    @Builder.Default
    private int totalWorkMinutes = 0;

    @Column(name = "has_blockers", nullable = false)
    @Builder.Default
    private boolean hasBlockers = false;

    @Column(name = "personal_checkin", nullable = false)
    @Builder.Default
    private boolean personalCheckin = false;

    @Column(name = "is_late", nullable = false)
    @Builder.Default
    private boolean isLate = false;

    @Column(name = "reference_image_url", columnDefinition = "TEXT")
    private String referenceImageUrl;

    @Column(name = "reference_image_name", length = 255)
    private String referenceImageName;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    private DailyUpdateStatus status = DailyUpdateStatus.DRAFT;

    @Enumerated(EnumType.STRING)
    @Column(name = "mood_tag", length = 30)
    @Builder.Default
    private DailyUpdateMood moodTag = DailyUpdateMood.ON_TRACK;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "resubmitted_at")
    private Instant resubmittedAt;

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewer_id")
    private User reviewer;

    @Column(name = "revision_number", nullable = false)
    @Builder.Default
    private int revisionNumber = 1;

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
        if (this.status == null) {
            this.status = DailyUpdateStatus.DRAFT;
        }
        if (this.moodTag == null) {
            this.moodTag = DailyUpdateMood.ON_TRACK;
        }
        if (this.revisionNumber < 1) {
            this.revisionNumber = 1;
        }
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
        if (this.updatedAt == null) {
            this.updatedAt = Instant.now();
        }
    }

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = Instant.now();
    }
}
