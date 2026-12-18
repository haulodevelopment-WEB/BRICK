package com.brick.meeting.service;

import com.brick.inbox.service.InboxNotificationEvent;
import com.brick.meeting.entity.Meeting;
import com.brick.meeting.entity.MeetingReminder;
import com.brick.meeting.enums.MeetingReminderStatus;
import com.brick.meeting.enums.MeetingStatus;
import com.brick.meeting.repository.MeetingReminderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class MeetingReminderScheduler {

    private final MeetingReminderRepository reminderRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Scheduled(fixedDelayString = "${brick.meetings.reminder-poll-ms:60000}")
    @Transactional
    public void processDueReminders() {
        List<MeetingReminder> due = reminderRepository.findDueReminders(Instant.now());
        for (MeetingReminder rem : due) {
            Meeting m = rem.getMeeting();
            if (m.getStatus() != MeetingStatus.SCHEDULED) {
                rem.setStatus(MeetingReminderStatus.CANCELLED);
                reminderRepository.save(rem);
                continue;
            }
            rem.setStatus(MeetingReminderStatus.SENT);
            rem.setSentAt(Instant.now());
            reminderRepository.save(rem);

            eventPublisher.publishEvent(new InboxNotificationEvent(
                    UUID.randomUUID(),
                    rem.getOrganization().getId(),
                    List.of(rem.getUser().getId()),
                    m.getOrganizer().getId(),
                    m.getOrganizer().getFullName(),
                    "MEETING_REMINDER",
                    "MEETING",
                    "UPDATES",
                    "REMINDER",
                    "HIGH",
                    "Starting Soon: " + m.getTitle(),
                    m.getMeetingDate() + " · " + m.getStartTime() + "–" + m.getEndTime() + " (" + m.getTimezone() + ")",
                    m.getLocation() != null ? m.getLocation() : m.getMeetingUrl(),
                    "Reminder: This meeting starts in " + m.getReminderMinutes() + " minutes.",
                    null, null,
                    "MEETING", m.getId(), m.getId(),
                    null, null,
                    m.getMeetingDate().toString(),
                    "Join / Open Meeting",
                    "/pages/calendar/meetings/meeting-details.html?meetingId=" + m.getId(),
                    false,
                    null,
                    m.getStartAt()
            ));
        }
    }
}
