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
public class CalendarIntegrationDto {
    private String id;
    private String provider;
    private String displayName;
    private String accountEmail;
    private String connectionStatus;
    private boolean available;
    private boolean recommended;
    private boolean oauthConfigured;
    private Instant connectedAt;
    private Instant lastSyncedAt;
    private String lastError;
    private List<ExternalCalendarDto> calendars;
    private CalendarSyncSettingsDto settings;
}
