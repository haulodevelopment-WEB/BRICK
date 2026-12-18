package com.brick.calendar.webhook;

import com.brick.calendar.service.CalendarSyncService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/calendar/google")
@RequiredArgsConstructor
@Slf4j
public class GoogleCalendarWebhookController {

    private final CalendarSyncService syncService;

    @PostMapping("/webhook")
    public ResponseEntity<Map<String, Object>> receiveWebhook(
            @RequestHeader(value = "X-Goog-Channel-ID", required = false) String channelId,
            @RequestHeader(value = "X-Goog-Resource-ID", required = false) String resourceId,
            @RequestHeader(value = "X-Goog-Channel-Token", required = false) String channelToken,
            @RequestHeader(value = "X-Goog-Resource-State", required = false) String resourceState) {
        log.debug("Received Google Calendar webhook: channelId={}, state={}", channelId, resourceState);
        syncService.handleWebhookNotification(channelId, resourceId, channelToken, resourceState);
        return ResponseEntity.ok(Map.of("accepted", true));
    }
}
