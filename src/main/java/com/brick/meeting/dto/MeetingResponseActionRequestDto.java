package com.brick.meeting.dto;

import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MeetingResponseActionRequestDto {
    private String message;
    private Boolean notifyOrganizer;
}
