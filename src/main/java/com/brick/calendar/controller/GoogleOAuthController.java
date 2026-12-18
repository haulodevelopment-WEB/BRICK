package com.brick.calendar.controller;

import com.brick.calendar.dto.GoogleCalendarQuickLinkDto;
import com.brick.calendar.dto.GoogleConnectInitResponseDto;
import com.brick.calendar.dto.GoogleOAuthAppConfigDto;
import com.brick.calendar.dto.SaveGoogleOAuthAppConfigRequest;
import com.brick.calendar.service.CalendarSyncService;
import com.brick.calendar.service.GoogleOAuthService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@RequestMapping("/api/calendar/google")
@RequiredArgsConstructor
@Slf4j
public class GoogleOAuthController {

    private final GoogleOAuthService oauthService;
    private final CalendarSyncService syncService;

    @GetMapping("/connect")
    public ResponseEntity<GoogleConnectInitResponseDto> initiateConnect(
            @RequestParam(defaultValue = "true") boolean includeRead,
            @RequestParam(defaultValue = "true") boolean includeWrite,
            @RequestParam(defaultValue = "false") boolean includeDelete,
            @RequestParam(required = false) String redirectAfterConnect) {
        return ResponseEntity.ok(oauthService.initiateConnection(includeRead, includeWrite, includeDelete, redirectAfterConnect));
    }

    @GetMapping("/callback")
    public void handleOAuthCallback(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String error,
            HttpServletResponse response) throws IOException {
        if (error != null && !error.isBlank()) {
            response.sendRedirect("/pages/calendar/calendar-page/calendar.html?gcal=error&reason=" + urlEncode(error));
            return;
        }
        try {
            var integration = oauthService.completeOAuthCallback(code, state);
            try {
                syncService.syncIntegration(integration, false);
            } catch (Exception syncEx) {
                log.warn("Initial Google Calendar sync after OAuth had warnings: {}", syncEx.getMessage());
            }
            response.sendRedirect("/pages/calendar/calendar-page/calendar.html?gcal=connected");
        } catch (Exception ex) {
            log.warn("Google Calendar OAuth callback failed: {}", ex.getMessage());
            response.sendRedirect("/pages/calendar/calendar-page/calendar.html?gcal=error&reason=" + urlEncode(ex.getMessage()));
        }
    }

    @GetMapping("/quick-links")
    public ResponseEntity<java.util.List<GoogleCalendarQuickLinkDto>> getQuickLinks(
            @RequestParam(required = false) String tz,
            @RequestParam(defaultValue = "ALL") String type) {
        return ResponseEntity.ok(syncService.getGoogleCalendarQuickLinks(tz, type));
    }

    @GetMapping("/app-config")
    public ResponseEntity<GoogleOAuthAppConfigDto> getAppConfig() {
        return ResponseEntity.ok(oauthService.getOAuthAppConfigStatus());
    }

    @PutMapping("/app-config")
    public ResponseEntity<GoogleOAuthAppConfigDto> saveAppConfig(
            @RequestBody SaveGoogleOAuthAppConfigRequest request) {
        return ResponseEntity.ok(oauthService.saveOAuthAppConfig(request));
    }

    @DeleteMapping("/app-config")
    public ResponseEntity<GoogleOAuthAppConfigDto> deleteAppConfig() {
        return ResponseEntity.ok(oauthService.deleteOAuthAppConfig());
    }

    @DeleteMapping("/disconnect")
    public ResponseEntity<Map<String, Object>> disconnect() {
        oauthService.disconnectGoogleForCurrentUser();
        return ResponseEntity.ok(Map.of("success", true, "status", "DISCONNECTED"));
    }

    private String urlEncode(String s) {
        return URLEncoder.encode(s != null ? s : "oauth_error", StandardCharsets.UTF_8);
    }
}
