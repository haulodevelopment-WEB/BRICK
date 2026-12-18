package com.brick.meeting.dto;

import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MeetingInvitationHistoryDto {
    private UUID id;
    private UUID targetUserId;
    private String targetUserName;
    private UUID actorUserId;
    private String actorName;
    private String previousStatus;
    private String newStatus;
    private String reason;
    private Instant createdAt;
}
