package com.brick.meeting.repository;

import com.brick.meeting.entity.MeetingAgendaItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MeetingAgendaItemRepository extends JpaRepository<MeetingAgendaItem, UUID> {
    List<MeetingAgendaItem> findByMeetingIdOrderBySortOrderAscCreatedAtAsc(UUID meetingId);
    Optional<MeetingAgendaItem> findByIdAndMeetingIdAndOrganizationId(UUID id, UUID meetingId, UUID organizationId);
}
