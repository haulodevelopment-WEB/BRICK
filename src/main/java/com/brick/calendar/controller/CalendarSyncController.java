package com.brick.calendar.controller;

import com.brick.calendar.dto.CalendarSyncResultDto;
import com.brick.calendar.dto.CalendarSyncStatusDto;
import com.brick.calendar.service.CalendarIntegrationService;
import com.brick.calendar.service.CalendarSyncService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/calendar/google/sync")
@RequiredArgsConstructor
public class CalendarSyncController {

    private final CalendarSyncService syncService;
    private final CalendarIntegrationService integrationService;

    @PostMapping
    public ResponseEntity<CalendarSyncResultDto> triggerSync() {
        return ResponseEntity.ok(syncService.syncCurrentUserGoogleCalendar());
    }

    @GetMapping("/status")
    public ResponseEntity<CalendarSyncStatusDto> getSyncStatus() {
        return ResponseEntity.ok(integrationService.getSyncStatus());
    }
}
