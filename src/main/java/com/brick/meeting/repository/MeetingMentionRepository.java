package com.brick.meeting.repository;

import com.brick.meeting.entity.MeetingMention;
import com.brick.meeting.enums.MeetingMentionSourceType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MeetingMentionRepository extends JpaRepository<MeetingMention, UUID> {
    List<MeetingMention> findByMeetingIdOrderByCreatedAtAsc(UUID meetingId);
    void deleteByMeetingIdAndSourceType(UUID meetingId, MeetingMentionSourceType sourceType);
}
