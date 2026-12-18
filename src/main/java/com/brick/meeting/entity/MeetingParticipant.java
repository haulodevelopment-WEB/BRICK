package com.brick.meeting.entity;

import com.brick.meeting.enums.ParticipantResponseStatus;
import com.brick.meeting.enums.ParticipantRole;
import com.brick.organization.entity.Organization;
import com.brick.user.entity.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "meeting_participants")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MeetingParticipant {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meeting_id", nullable = false)
    private Meeting meeting;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "participant_role", nullable = false, length = 30)
    @Builder.Default
    private ParticipantRole participantRole = ParticipantRole.REQUIRED;

    @Enumerated(EnumType.STRING)
    @Column(name = "response_status", nullable = false, length = 40)
    @Builder.Default
    private ParticipantResponseStatus responseStatus = ParticipantResponseStatus.PENDING;

    @Column(name = "response_message", columnDefinition = "TEXT")
    private String responseMessage;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invited_by_user_id")
    private User invitedBy;

    @Column(name = "invited_at", nullable = false, updatable = false)
    private Instant invitedAt;

    @Column(name = "responded_at")
    private Instant respondedAt;

    @Column(name = "removed_at")
    private Instant removedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @PrePersist
    public void prePersist() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.invitedAt == null) {
            this.invitedAt = Instant.now();
        }
    }

    public boolean isActive() {
        return this.removedAt == null && this.responseStatus != ParticipantResponseStatus.REMOVED;
    }
}
