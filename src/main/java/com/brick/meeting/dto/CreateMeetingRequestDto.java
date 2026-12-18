package com.brick.meeting.dto;

import lombok.*;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateMeetingRequestDto {
    private String title;
    private String description;
    private List<MentionTokenDto> descriptionMentions;
    private String agendaSummary;
    private List<MentionTokenDto> agendaMentions;
    private List<CreateAgendaItemRequestDto> agendaItems;
    private String meetingType;
    private String meetingDate;
    private String startTime;
    private String endTime;
    private String timezone;
    private List<UUID> requiredAttendeeIds;
    private List<UUID> optionalAttendeeIds;
    private List<UUID> requiredTeamIds;
    private List<UUID> optionalTeamIds;
    private List<UUID> requiredDepartmentIds;
    private List<UUID> optionalDepartmentIds;
    private String relatedEntityType;
    private UUID relatedEntityId;
    private String location;
    private String meetingUrl;
    private Boolean requireAttendeeResponse;
    private Boolean allowPublicComments;
    private Boolean allowPrivateComments;
    private Integer reminderMinutes;
    private Boolean personal;
    private Boolean syncToGoogleCalendar;
}
