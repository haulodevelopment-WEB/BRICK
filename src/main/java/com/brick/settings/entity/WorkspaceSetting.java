package com.brick.settings.entity;

import com.brick.organization.entity.Organization;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "workspace_settings",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_workspace_settings_org", columnNames = {"organization_id"})
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WorkspaceSetting {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @Column(name = "workspace_name", nullable = false, length = 150)
    @Builder.Default
    private String workspaceName = "Workspace";

    @Column(name = "workspace_type", nullable = false, length = 100)
    @Builder.Default
    private String workspaceType = "Organisation workspace";

    @Column(name = "workspace_url", nullable = false, length = 255)
    @Builder.Default
    private String workspaceUrl = "workspace.brick.app";

    @Column(name = "logo_initials", nullable = false, length = 10)
    @Builder.Default
    private String logoInitials = "AC";

    @Column(name = "workspace_icon", columnDefinition = "TEXT")
    private String workspaceIcon;

    @Column(name = "workspace_color", nullable = false, length = 32)
    @Builder.Default
    private String workspaceColor = "Purple";

    @Column(name = "workspace_description", length = 500)
    private String workspaceDescription;

    @Column(name = "workspace_visibility", nullable = false, length = 30)
    @Builder.Default
    private String workspaceVisibility = "PRIVATE";

    @Column(name = "timezone", nullable = false, length = 100)
    @Builder.Default
    private String timezone = "Asia/Kolkata (GMT+5:30)";

    @Column(name = "language", nullable = false, length = 50)
    @Builder.Default
    private String language = "English";

    @Column(name = "week_starts_on", nullable = false, length = 50)
    @Builder.Default
    private String weekStartsOn = "Monday";

    @Column(name = "working_hours_start", nullable = false, length = 5)
    @Builder.Default
    private String workingHoursStart = "09:00";

    @Column(name = "working_hours_end", nullable = false, length = 5)
    @Builder.Default
    private String workingHoursEnd = "18:00";

    @Column(name = "project_reminder_days", nullable = false, length = 64)
    @Builder.Default
    private String projectReminderDays = "14,7,3,1,0";

    @Column(name = "task_reminder_days", nullable = false, length = 64)
    @Builder.Default
    private String taskReminderDays = "3,1,0";

    @Column(name = "overdue_reminders_enabled", nullable = false)
    @Builder.Default
    private boolean overdueRemindersEnabled = true;

    @Column(name = "deadline_recipient_policy", nullable = false, length = 40)
    @Builder.Default
    private String deadlineRecipientPolicy = "ASSIGNED_ONLY";

    @Column(name = "login_retention_days", nullable = false)
    @Builder.Default
    private Integer loginRetentionDays = 365;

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
