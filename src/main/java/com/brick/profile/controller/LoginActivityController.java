package com.brick.profile.controller;

import com.brick.common.exception.BadRequestException;
import com.brick.common.response.ApiResponse;
import com.brick.profile.dto.LoginActivityDto.*;
import com.brick.profile.dto.ProfileSecurityDto.ActiveSessionItem;
import com.brick.profile.dto.ProfileSecurityDto.ReauthPasswordRequest;
import com.brick.profile.service.LoginActivityService;
import com.brick.profile.service.ProfileSecurityService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class LoginActivityController {

    private final LoginActivityService loginActivityService;
    private final ProfileSecurityService profileSecurityService;

    @GetMapping("/api/profile/me/login-activity")
    public ResponseEntity<ApiResponse<MonthlyLoginActivityResponse>> getMyMonthlyLoginActivity(
            @RequestParam(value = "month", required = false) String month) {
        return ResponseEntity.ok(ApiResponse.success(loginActivityService.getMyMonthlyActivity(month)));
    }

    @GetMapping("/api/profile/me/login-activity/days/{date}")
    public ResponseEntity<ApiResponse<DailyLoginActivityResponse>> getMyDailyLoginActivity(
            @PathVariable("date") String dateStr) {
        LocalDate date = parseIsoDate(dateStr);
        return ResponseEntity.ok(ApiResponse.success(loginActivityService.getMyDailyActivity(date)));
    }

    @GetMapping("/api/profile/me/login-activity/lifetime")
    public ResponseEntity<ApiResponse<LifetimeLoginSummaryResponse>> getMyLifetimeLoginSummary() {
        return ResponseEntity.ok(ApiResponse.success(loginActivityService.getMyLifetimeSummary()));
    }

    @GetMapping("/api/profile/me/login-activity/recent")
    public ResponseEntity<ApiResponse<RecentLoginPageResponse>> getMyRecentLoginHistory(
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "15") int size) {
        return ResponseEntity.ok(ApiResponse.success(loginActivityService.getMyRecentLogins(page, size)));
    }

    @GetMapping("/api/profile/me/sessions")
    public ResponseEntity<ApiResponse<List<ActiveSessionItem>>> getMyActiveSessions(HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ApiResponse.success(profileSecurityService.listActiveSessions(httpRequest)));
    }

    @DeleteMapping("/api/profile/me/sessions/{sessionId}")
    public ResponseEntity<ApiResponse<Void>> revokeMySession(
            @PathVariable("sessionId") UUID sessionId,
            @RequestBody(required = false) ReauthPasswordRequest optionalReauth,
            HttpServletRequest httpRequest) {
        profileSecurityService.terminateSessionDirect(sessionId, optionalReauth, httpRequest);
        return ResponseEntity.ok(ApiResponse.success("Session revoked successfully", null));
    }

    @GetMapping("/api/admin/employees/{userId}/login-activity")
    public ResponseEntity<ApiResponse<MonthlyLoginActivityResponse>> getEmployeeLoginActivityForAdmin(
            @PathVariable("userId") UUID userId,
            @RequestParam(value = "month", required = false) String month) {
        return ResponseEntity.ok(ApiResponse.success(loginActivityService.getEmployeeMonthlyActivityForAdmin(userId, month)));
    }

    @GetMapping("/api/admin/employees/{userId}/login-activity/days/{date}")
    public ResponseEntity<ApiResponse<DailyLoginActivityResponse>> getEmployeeDailyLoginActivityForAdmin(
            @PathVariable("userId") UUID userId,
            @PathVariable("date") String dateStr) {
        LocalDate date = parseIsoDate(dateStr);
        return ResponseEntity.ok(ApiResponse.success(loginActivityService.getEmployeeDailyActivityForAdmin(userId, date)));
    }

    private static LocalDate parseIsoDate(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Date parameter is required");
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException ex) {
            throw new BadRequestException("Invalid date format. Expected YYYY-MM-DD");
        }
    }
}
