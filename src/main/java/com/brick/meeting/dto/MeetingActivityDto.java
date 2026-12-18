package com.brick.meeting.dto;

import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MeetingActivityDto {
    private UUID id;
    private String activityType;
    private String description;
    private UUID actorUserId;
    private String actorName;
    private String actorInitials;
    private Instant createdAt;
}
