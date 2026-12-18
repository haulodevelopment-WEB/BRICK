package com.brick.meeting.dto;

import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateRescheduleRequestDto {
    private String proposedDate;
    private String proposedStartTime;
    private String proposedEndTime;
    private String proposedTimezone;
    private String reason;
}
