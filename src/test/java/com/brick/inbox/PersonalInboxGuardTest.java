package com.brick.inbox;

import com.brick.inbox.service.InboxEventService;
import com.brick.inbox.service.InboxNotificationEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PersonalInboxGuardTest {

    private InboxNotificationEvent evt(String notificationType, String category, String itemType, String actionType) {
        return new InboxNotificationEvent(
                UUID.randomUUID(), UUID.randomUUID(), List.of(UUID.randomUUID()),
                UUID.randomUUID(), "Actor", notificationType, category, "NEEDS_ACTION", itemType,
                "NORMAL", "Title", "Sub", null, "Desc", "Proj", UUID.randomUUID(),
                "TASK", UUID.randomUUID(), UUID.randomUUID(), null, null, null,
                "View", "/x", true, actionType, null
        );
    }

    @Test
    @DisplayName("Suppresses mentions, approvals, access requests, and review/clarification items for PERSONAL")
    void personalSuppressesCollaborativeItems() {
        assertThat(InboxEventService.isSuppressedForPersonal(evt("USER_MENTIONED", "MENTIONS", "MENTION", null))).isTrue();
        assertThat(InboxEventService.isSuppressedForPersonal(evt("TIMESHEET_APPROVAL", "APPROVALS", "APPROVAL", "APPROVAL"))).isTrue();
        assertThat(InboxEventService.isSuppressedForPersonal(evt("PROJECT_ACCESS_REQUEST", "SYSTEM", "REQUEST", "ACCESS_REQUEST"))).isTrue();
        assertThat(InboxEventService.isSuppressedForPersonal(evt("TASK_REVIEW_REQUESTED", "TASKS", "FEEDBACK", "REVIEW"))).isTrue();
        assertThat(InboxEventService.isSuppressedForPersonal(evt("DAILY_UPDATE_CLARIFICATION", "UPDATES", "FEEDBACK", "CLARIFICATION"))).isTrue();
    }

    @Test
    @DisplayName("Allows system deadline reminders, meeting reminders, and check-in reminders for PERSONAL")
    void personalAllowsPersonalReminders() {
        assertThat(InboxEventService.isSuppressedForPersonal(evt("TASK_DEADLINE_REMINDER", "DEADLINES", "REMINDER", null))).isFalse();
        assertThat(InboxEventService.isSuppressedForPersonal(evt("MEETING_REMINDER", "CALENDAR", "REMINDER", null))).isFalse();
        assertThat(InboxEventService.isSuppressedForPersonal(evt("DAILY_CHECKIN_REMINDER", "SYSTEM", "REMINDER", null))).isFalse();
    }
}
