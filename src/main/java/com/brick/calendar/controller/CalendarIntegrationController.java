package com.brick.calendar.controller;

import com.brick.calendar.dto.CalendarIntegrationDto;
import com.brick.calendar.service.CalendarIntegrationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/calendar/integrations")
@RequiredArgsConstructor
public class CalendarIntegrationController {

    private final CalendarIntegrationService integrationService;

    @GetMapping
    public ResponseEntity<List<CalendarIntegrationDto>> listIntegrations() {
        return ResponseEntity.ok(integrationService.listIntegrations());
    }
}
