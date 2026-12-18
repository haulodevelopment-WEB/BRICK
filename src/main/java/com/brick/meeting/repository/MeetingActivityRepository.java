package com.brick.meeting.repository;

import com.brick.meeting.entity.MeetingActivity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MeetingActivityRepository extends JpaRepository<MeetingActivity, UUID> {
    List<MeetingActivity> findByMeetingIdOrderByCreatedAtDesc(UUID meetingId);
}
