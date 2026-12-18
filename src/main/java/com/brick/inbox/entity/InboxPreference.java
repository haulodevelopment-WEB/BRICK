package com.brick.inbox.entity;

import com.brick.organization.entity.Organization;
import com.brick.user.entity.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "inbox_preferences", uniqueConstraints = {
        @UniqueConstraint(name = "uq_inbox_pref_user_org", columnNames = {"user_id", "organization_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InboxPreference {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private User user;

    @Column(name = "notify_mentions", nullable = false)
    @Builder.Default
    private boolean notifyMentions = true;

    @Column(name = "notify_assignments", nullable = false)
    @Builder.Default
    private boolean notifyAssignments = true;

    @Column(name = "notify_decisions", nullable = false)
    @Builder.Default
    private boolean notifyDecisions = true;

    @Column(name = "notify_approvals", nullable = false)
    @Builder.Default
    private boolean notifyApprovals = true;

    @Column(name = "notify_tasks", nullable = false)
    @Builder.Default
    private boolean notifyTasks = true;

    @Column(name = "notify_projects", nullable = false)
    @Builder.Default
    private boolean notifyProjects = true;

    @Column(name = "notify_comments", nullable = false)
    @Builder.Default
    private boolean notifyComments = true;

    @Column(name = "notify_teams", nullable = false)
    @Builder.Default
    private boolean notifyTeams = true;

    @Column(name = "notify_departments", nullable = false)
    @Builder.Default
    private boolean notifyDepartments = true;

    @Column(name = "notify_employees", nullable = false)
    @Builder.Default
    private boolean notifyEmployees = true;

    @Column(name = "notify_documents", nullable = false)
    @Builder.Default
    private boolean notifyDocuments = true;

    @Column(name = "notify_system", nullable = false)
    @Builder.Default
    private boolean notifySystem = true;

    @Column(name = "notify_deadlines", nullable = false)
    @Builder.Default
    private boolean notifyDeadlines = true;

    @Column(name = "notify_milestones", nullable = false)
    @Builder.Default
    private boolean notifyMilestones = true;

    @Column(name = "notify_calendar", nullable = false)
    @Builder.Default
    private boolean notifyCalendar = true;

    @Column(name = "notify_owner_deadlines", nullable = false)
    @Builder.Default
    private boolean notifyOwnerDeadlines = true;

    @Column(name = "notify_lead_deadlines", nullable = false)
    @Builder.Default
    private boolean notifyLeadDeadlines = true;

    @Column(name = "in_app_enabled", nullable = false)
    @Builder.Default
    private boolean inAppEnabled = true;

    @Column(name = "email_enabled", nullable = false)
    @Builder.Default
    private boolean emailEnabled = false;

    @Column(name = "push_enabled", nullable = false)
    @Builder.Default
    private boolean pushEnabled = false;

    @Column(name = "digest_frequency", nullable = false, length = 30)
    @Builder.Default
    private String digestFrequency = "IMMEDIATE";

    @Column(name = "dnd_enabled", nullable = false)
    @Builder.Default
    private boolean dndEnabled = false;

    @Column(name = "dnd_start", nullable = false, length = 10)
    @Builder.Default
    private String dndStart = "22:00";

    @Column(name = "dnd_end", nullable = false, length = 10)
    @Builder.Default
    private String dndEnd = "08:00";

    @Column(name = "working_hours_only", nullable = false)
    @Builder.Default
    private boolean workingHoursOnly = false;

    @Column(name = "working_hours_start", nullable = false, length = 10)
    @Builder.Default
    private String workingHoursStart = "09:00";

    @Column(name = "working_hours_end", nullable = false, length = 10)
    @Builder.Default
    private String workingHoursEnd = "18:00";

    @Column(name = "timezone", nullable = false, length = 64)
    @Builder.Default
    private String timezone = "UTC";

    @Column(name = "sound_enabled", nullable = false)
    @Builder.Default
    private boolean soundEnabled = true;

    @Column(name = "muted_threads", columnDefinition = "TEXT")
    private String mutedThreads;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    public void prePersist() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        notifySystem = true;
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (updatedAt == null) {
            updatedAt = Instant.now();
        }
    }

    @PreUpdate
    public void preUpdate() {
        notifySystem = true;
        updatedAt = Instant.now();
    }
}
