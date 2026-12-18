package com.brick.meeting.repository;

import com.brick.meeting.entity.MeetingRescheduleRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MeetingRescheduleRequestRepository extends JpaRepository<MeetingRescheduleRequest, UUID> {
    List<MeetingRescheduleRequest> findByMeetingIdOrderByCreatedAtDesc(UUID meetingId);
    Optional<MeetingRescheduleRequest> findByIdAndMeetingIdAndOrganizationId(UUID id, UUID meetingId, UUID organizationId);
}
