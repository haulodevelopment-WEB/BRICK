package com.brick.meeting.dto;

import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MeetingParticipantDto {
    private UUID id;
    private UUID userId;
    private String fullName;
    private String email;
    private String initials;
    private String avatarUrl;
    private String jobTitle;
    private String departmentName;
    private String participantRole;
    private String responseStatus;
    private String responseMessage;
    private Instant invitedAt;
    private Instant respondedAt;
}
