package com.brick.meeting.dto;

import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MeetingDetailDto {
    private UUID id;
    private UUID calendarEventId;
    private String title;
    private String description;
    private List<MentionTokenDto> descriptionMentions;
    private String agendaSummary;
    private List<MentionTokenDto> agendaMentions;
    private String meetingType;
    private MeetingParticipantDto organizer;
    private Instant startAt;
    private Instant endAt;
    private LocalDate meetingDate;
    private String startTime;
    private String endTime;
    private String timezone;
    private String location;
    private String meetingUrl;
    private String status;
    private String relatedEntityType;
    private UUID relatedEntityId;
    private String relatedEntityTitle;
    private boolean requireAttendeeResponse;
    private boolean allowPublicComments;
    private boolean allowPrivateComments;
    private int reminderMinutes;
    private boolean personal;
    private String decisionSummary;
    private String myParticipantStatus;
    private String myParticipantRole;
    private boolean canEdit;
    private boolean canManageParticipants;
    private boolean canCommentPublic;
    private boolean canCommentPrivate;
    private List<MeetingParticipantDto> participants;
    private MeetingResponseSummaryDto responseSummary;
    private List<MentionTokenDto> mentions;
    private List<MeetingAgendaItemDto> agendaItems;
    private List<MeetingAttachmentDto> attachments;
    private List<MeetingRescheduleRequestDto> rescheduleRequests;
    private String googleCalendarUrl;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant cancelledAt;
}
