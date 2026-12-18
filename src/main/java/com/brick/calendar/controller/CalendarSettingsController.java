package com.brick.calendar.controller;

import com.brick.calendar.dto.CalendarSyncSettingsDto;
import com.brick.calendar.dto.ExternalCalendarDto;
import com.brick.calendar.dto.SelectExternalCalendarsRequestDto;
import com.brick.calendar.dto.UpdateCalendarSyncSettingsRequestDto;
import com.brick.calendar.service.CalendarIntegrationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/calendar/google")
@RequiredArgsConstructor
public class CalendarSettingsController {

    private final CalendarIntegrationService integrationService;

    @GetMapping("/calendars")
    public ResponseEntity<List<ExternalCalendarDto>> listCalendars(
            @RequestParam(defaultValue = "false") boolean refresh) {
        return ResponseEntity.ok(integrationService.listGoogleCalendars(refresh));
    }

    @PostMapping("/calendars/select")
    public ResponseEntity<List<ExternalCalendarDto>> selectCalendars(
            @RequestBody SelectExternalCalendarsRequestDto request) {
        return ResponseEntity.ok(integrationService.selectGoogleCalendars(request));
    }

    @GetMapping("/settings")
    public ResponseEntity<CalendarSyncSettingsDto> getSettings() {
        return ResponseEntity.ok(integrationService.getSyncSettings());
    }

    @PutMapping("/settings")
    public ResponseEntity<CalendarSyncSettingsDto> updateSettings(
            @RequestBody UpdateCalendarSyncSettingsRequestDto request) {
        return ResponseEntity.ok(integrationService.updateSyncSettings(request));
    }
}
