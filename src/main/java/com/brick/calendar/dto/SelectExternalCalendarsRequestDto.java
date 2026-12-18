package com.brick.calendar.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SelectExternalCalendarsRequestDto {
    private List<CalendarSelectionItem> calendars;
    private String publishCalendarId;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CalendarSelectionItem {
        private String externalCalendarId;
        private Boolean selected;
        private Boolean visible;
        private Boolean syncEnabled;
        private String colorHex;
    }
}
