package com.brick.calendar.entity;

import com.brick.calendar.enums.SyncDirection;
import com.brick.calendar.enums.SyncEntityType;
import com.brick.calendar.enums.SyncSource;
import com.brick.calendar.enums.SyncStatus;
import com.brick.organization.entity.Organization;
import com.brick.user.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
    name = "calendar_event_sync",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_cal_event_sync_entity_cal",
            columnNames = {"integration_id", "brick_entity_type", "brick_entity_id", "external_calendar_id"}
        )
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CalendarEventSync {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "integration_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private CalendarIntegration integration;

    @Enumerated(EnumType.STRING)
    @Column(name = "brick_entity_type", nullable = false, length = 40)
    private SyncEntityType brickEntityType;

    @Column(name = "brick_entity_id", nullable = false)
    private UUID brickEntityId;

    @Column(name = "external_calendar_id", nullable = false, length = 255)
    private String externalCalendarId;

    @Column(name = "external_event_id", nullable = false, length = 255)
    private String externalEventId;

    @Enumerated(EnumType.STRING)
    @Column(name = "sync_direction", nullable = false, length = 30)
    @Builder.Default
    private SyncDirection syncDirection = SyncDirection.PUSH;

    @Column(name = "last_synced_at")
    private Instant lastSyncedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "last_modified_source", nullable = false, length = 20)
    @Builder.Default
    private SyncSource lastModifiedSource = SyncSource.BRICK;

    @Enumerated(EnumType.STRING)
    @Column(name = "sync_status", nullable = false, length = 20)
    @Builder.Default
    private SyncStatus syncStatus = SyncStatus.SYNCED;

    @Column(name = "etag", length = 255)
    private String etag;

    @Column(name = "payload_hash", length = 128)
    private String payloadHash;

    @Column(name = "last_error", length = 500)
    private String lastError;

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
    }
}
