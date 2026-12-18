package com.brick.meeting.dto;

import lombok.*;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MeetingResponseSummaryDto {
    private int totalInvited;
    private int acceptedCount;
    private int rejectedCount;
    private int pendingCount;
    private int tentativeCount;
    private int rescheduleRequestedCount;
    private List<MeetingParticipantDto> participants;
}
