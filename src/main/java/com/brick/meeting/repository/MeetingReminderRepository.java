package com.brick.meeting.repository;

import com.brick.meeting.entity.MeetingReminder;
import com.brick.meeting.enums.MeetingReminderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MeetingReminderRepository extends JpaRepository<MeetingReminder, UUID> {
    Optional<MeetingReminder> findByMeetingIdAndUserId(UUID meetingId, UUID userId);
    List<MeetingReminder> findByMeetingId(UUID meetingId);

    @Query("""
            SELECT mr FROM MeetingReminder mr
            JOIN FETCH mr.meeting m
            JOIN FETCH mr.user u
            JOIN FETCH mr.organization o
            WHERE mr.status = com.brick.meeting.enums.MeetingReminderStatus.SCHEDULED
              AND mr.remindAt <= :now
              AND m.status = com.brick.meeting.enums.MeetingStatus.SCHEDULED
            ORDER BY mr.remindAt ASC
            """)
    List<MeetingReminder> findDueReminders(@Param("now") Instant now);

    List<MeetingReminder> findByOrganizationIdAndStatus(UUID organizationId, MeetingReminderStatus status);
}
