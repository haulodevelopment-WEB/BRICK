package com.brick.calendar.entity;

import com.brick.calendar.enums.SyncDirection;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "calendar_sync_settings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CalendarSyncSettings {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "integration_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private CalendarIntegration integration;

    @Column(name = "sync_projects", nullable = false)
    @Builder.Default
    private boolean syncProjects = true;

    @Column(name = "sync_tasks", nullable = false)
    @Builder.Default
    private boolean syncTasks = true;

    @Column(name = "sync_milestones", nullable = false)
    @Builder.Default
    private boolean syncMilestones = true;

    @Column(name = "sync_meetings", nullable = false)
    @Builder.Default
    private boolean syncMeetings = true;

    @Column(name = "sync_personal_events", nullable = false)
    @Builder.Default
    private boolean syncPersonalEvents = false;

    @Column(name = "sync_leave", nullable = false)
    @Builder.Default
    private boolean syncLeave = false;

    @Column(name = "sync_team_events", nullable = false)
    @Builder.Default
    private boolean syncTeamEvents = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "sync_direction", nullable = false, length = 30)
    @Builder.Default
    private SyncDirection syncDirection = SyncDirection.PUSH;

    @Column(name = "sync_deletions", nullable = false)
    @Builder.Default
    private boolean syncDeletions = false;

    @Column(name = "minimal_descriptions", nullable = false)
    @Builder.Default
    private boolean minimalDescriptions = true;

    @Column(name = "auto_sync_enabled", nullable = false)
    @Builder.Default
    private boolean autoSyncEnabled = true;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    public void prePersist() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
    }
}
