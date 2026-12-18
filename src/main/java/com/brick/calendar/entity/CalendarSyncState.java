package com.brick.calendar.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
    name = "calendar_sync_state",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_cal_sync_state_int_cal", columnNames = {"integration_id", "external_calendar_id"})
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CalendarSyncState {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "integration_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private CalendarIntegration integration;

    @Column(name = "external_calendar_id", nullable = false, length = 255)
    private String externalCalendarId;

    @Column(name = "sync_token", columnDefinition = "TEXT")
    private String syncToken;

    @Column(name = "channel_id", length = 128)
    private String channelId;

    @Column(name = "channel_resource_id", length = 255)
    private String channelResourceId;

    @Column(name = "channel_token", length = 128)
    private String channelToken;

    @Column(name = "channel_expires_at")
    private Instant channelExpiresAt;

    @Column(name = "last_incremental_sync_at")
    private Instant lastIncrementalSyncAt;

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
