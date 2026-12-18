package com.brick.calendar.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NextCommitmentDto {
    private String title;
    private String project;
    private String timeText;
    private String targetEventId;
    private String meetingUrl;
}
