package com.brick.meeting.repository;

import com.brick.meeting.entity.MeetingAttachment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MeetingAttachmentRepository extends JpaRepository<MeetingAttachment, UUID> {
    List<MeetingAttachment> findByMeetingIdOrderByCreatedAtDesc(UUID meetingId);
    List<MeetingAttachment> findByCommentIdIn(List<UUID> commentIds);
    Optional<MeetingAttachment> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
