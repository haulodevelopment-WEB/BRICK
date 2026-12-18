package com.brick.calendar.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExternalCalendarDto {
    private String id;
    private String externalCalendarId;
    private String calendarName;
    private String calendarTimezone;
    private String colorHex;
    private boolean primary;
    private boolean selected;
    private boolean publishTarget;
    private boolean syncEnabled;
    private boolean visible;
}
