package com.brick.meeting.dto;

import lombok.*;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateMeetingRequestDto {
    private String title;
    private String description;
    private List<MentionTokenDto> descriptionMentions;
    private String agendaSummary;
    private List<MentionTokenDto> agendaMentions;
    private String meetingType;
    private String meetingDate;
    private String startTime;
    private String endTime;
    private String timezone;
    private String relatedEntityType;
    private UUID relatedEntityId;
    private String location;
    private String meetingUrl;
    private Boolean requireAttendeeResponse;
    private Boolean allowPublicComments;
    private Boolean allowPrivateComments;
    private Integer reminderMinutes;
    private String decisionSummary;
    private Boolean requireReconfirmation;
    private String changeReason;
}
