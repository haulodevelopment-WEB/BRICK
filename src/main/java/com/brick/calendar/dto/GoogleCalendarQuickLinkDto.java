package com.brick.calendar.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GoogleCalendarQuickLinkDto {
    private String entityType;
    private String entityId;
    private String title;
    private String dateLabel;
    private String timeLabel;
    private boolean allDay;
    private String subtitle;
    private String googleCalendarUrl;
    private String brickUrl;
}
