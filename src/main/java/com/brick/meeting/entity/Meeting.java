package com.brick.meeting.entity;

import com.brick.meeting.enums.MeetingStatus;
import com.brick.organization.entity.Organization;
import com.brick.user.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "meetings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Meeting {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @Column(name = "calendar_event_id")
    private UUID calendarEventId;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "description_mentions_json", nullable = false, columnDefinition = "TEXT")
    @Builder.Default
    private String descriptionMentionsJson = "[]";

    @Column(name = "agenda_summary", columnDefinition = "TEXT")
    private String agendaSummary;

    @Column(name = "agenda_mentions_json", nullable = false, columnDefinition = "TEXT")
    @Builder.Default
    private String agendaMentionsJson = "[]";

    @Column(name = "meeting_type", nullable = false, length = 60)
    @Builder.Default
    private String meetingType = "TEAM_SYNC";

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organizer_user_id", nullable = false)
    private User organizer;

    @Column(name = "start_at", nullable = false)
    private Instant startAt;

    @Column(name = "end_at", nullable = false)
    private Instant endAt;

    @Column(name = "meeting_date", nullable = false)
    private LocalDate meetingDate;

    @Column(name = "start_time", nullable = false, length = 16)
    private String startTime;

    @Column(name = "end_time", nullable = false, length = 16)
    private String endTime;

    @Column(name = "timezone", nullable = false, length = 100)
    @Builder.Default
    private String timezone = "Asia/Kolkata";

    @Column(name = "location", length = 500)
    private String location;

    @Column(name = "meeting_url", length = 500)
    private String meetingUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 40)
    @Builder.Default
    private MeetingStatus status = MeetingStatus.SCHEDULED;

    @Column(name = "related_entity_type", length = 50)
    private String relatedEntityType;

    @Column(name = "related_entity_id")
    private UUID relatedEntityId;

    @Column(name = "related_entity_title", length = 255)
    private String relatedEntityTitle;

    @Column(name = "require_attendee_response", nullable = false)
    @Builder.Default
    private boolean requireAttendeeResponse = true;

    @Column(name = "allow_public_comments", nullable = false)
    @Builder.Default
    private boolean allowPublicComments = true;

    @Column(name = "allow_private_comments", nullable = false)
    @Builder.Default
    private boolean allowPrivateComments = true;

    @Column(name = "reminder_minutes", nullable = false)
    @Builder.Default
    private int reminderMinutes = 15;

    @Column(name = "is_personal", nullable = false)
    @Builder.Default
    private boolean personal = false;

    @Column(name = "decision_summary", columnDefinition = "TEXT")
    private String decisionSummary;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @PrePersist
    public void prePersist() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.descriptionMentionsJson == null) {
            this.descriptionMentionsJson = "[]";
        }
        if (this.agendaMentionsJson == null) {
            this.agendaMentionsJson = "[]";
        }
    }
}
