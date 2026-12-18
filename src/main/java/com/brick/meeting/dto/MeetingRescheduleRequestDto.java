package com.brick.meeting.dto;

import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MeetingRescheduleRequestDto {
    private UUID id;
    private UUID meetingId;
    private UUID requestedByUserId;
    private String requestedByName;
    private String requestedByInitials;
    private LocalDate proposedDate;
    private String proposedStartTime;
    private String proposedEndTime;
    private String proposedTimezone;
    private String reason;
    private String status;
    private String reviewedByName;
    private Instant reviewedAt;
    private String reviewNote;
    private Instant createdAt;
}
