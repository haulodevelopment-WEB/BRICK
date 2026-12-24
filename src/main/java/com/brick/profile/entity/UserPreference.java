package com.brick.profile.entity;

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
@Table(name = "user_preferences")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserPreference {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(name = "theme", nullable = false, length = 20)
    @Builder.Default
    private String theme = "system";

    @Column(name = "language", nullable = false, length = 40)
    @Builder.Default
    private String language = "English";

    @Column(name = "timezone", nullable = false, length = 80)
    @Builder.Default
    private String timezone = "Asia/Kolkata";

    @Column(name = "date_format", nullable = false, length = 30)
    @Builder.Default
    private String dateFormat = "DD/MM/YYYY";

    @Column(name = "time_format", nullable = false, length = 20)
    @Builder.Default
    private String timeFormat = "12h";

    @Column(name = "first_day_of_week", nullable = false, length = 20)
    @Builder.Default
    private String firstDayOfWeek = "Monday";

    @Column(name = "calendar_view", nullable = false, length = 20)
    @Builder.Default
    private String calendarView = "week";

    @Column(name = "default_calendar", nullable = false, length = 40)
    @Builder.Default
    private String defaultCalendar = "brick";

    @Column(name = "desktop_notifications", nullable = false)
    @Builder.Default
    private Boolean desktopNotifications = true;

    @Column(name = "welcome_checklist_dismissed", nullable = false)
    @Builder.Default
    private Boolean welcomeChecklistDismissed = false;

    @Column(name = "review_nudge_days", nullable = false)
    @Builder.Default
    private Integer reviewNudgeDays = 3;

    @Column(name = "weekly_review_dismissed_week", length = 10)
    private String weeklyReviewDismissedWeek;

    @Column(name = "daily_checkin_enabled", nullable = false)
    @Builder.Default
    private Boolean dailyCheckinEnabled = false;

    @Column(name = "daily_checkin_reminder_time", nullable = false, length = 5)
    @Builder.Default
    private String dailyCheckinReminderTime = "17:00";

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    public void prePersist() {
        if (this.id == null) this.id = UUID.randomUUID();
        if (this.theme == null) this.theme = "system";
        if (this.language == null) this.language = "English";
        if (this.timezone == null) this.timezone = "Asia/Kolkata";
        if (this.dateFormat == null) this.dateFormat = "DD/MM/YYYY";
        if (this.timeFormat == null) this.timeFormat = "12h";
        if (this.firstDayOfWeek == null) this.firstDayOfWeek = "Monday";
        if (this.calendarView == null) this.calendarView = "week";
        if (this.defaultCalendar == null) this.defaultCalendar = "brick";
        if (this.desktopNotifications == null) this.desktopNotifications = true;
        if (this.welcomeChecklistDismissed == null) this.welcomeChecklistDismissed = false;
        if (this.reviewNudgeDays == null) this.reviewNudgeDays = 3;
        if (this.dailyCheckinEnabled == null) this.dailyCheckinEnabled = false;
        if (this.dailyCheckinReminderTime == null || this.dailyCheckinReminderTime.isBlank()) this.dailyCheckinReminderTime = "17:00";
    }
}
