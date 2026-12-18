package com.brick.calendar.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CalendarSyncStatusDto {
    private String connectionStatus;
    private String accountEmail;
    private String syncDirection;
    private Instant lastSyncedAt;
    private String lastError;
    private long totalMappedEvents;
    private int selectedCalendarsCount;
    private List<CalendarSyncLogDto> recentLogs;
}
