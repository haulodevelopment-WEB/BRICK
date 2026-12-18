package com.brick.meeting.repository;

import com.brick.meeting.entity.MeetingInvitationHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MeetingInvitationHistoryRepository extends JpaRepository<MeetingInvitationHistory, UUID> {
    List<MeetingInvitationHistory> findByMeetingIdOrderByCreatedAtDesc(UUID meetingId);
}
