package com.brick.profile.controller;

import com.brick.common.response.ApiResponse;
import com.brick.profile.dto.ProfileSecurityDto.*;
import com.brick.profile.service.ProfileSecurityService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/me/security")
@RequiredArgsConstructor
public class ProfileSecurityController {

    private final ProfileSecurityService profileSecurityService;

    @GetMapping("/status")
    public ResponseEntity<ApiResponse<SecurityOverview>> getSecurityOverview(HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ApiResponse.success(profileSecurityService.getSecurityOverview(httpRequest)));
    }

    @PostMapping("/change-password")
    public ResponseEntity<ApiResponse<Void>> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            HttpServletRequest httpRequest) {
        profileSecurityService.changePassword(request, httpRequest);
        return ResponseEntity.ok(ApiResponse.success("Password changed successfully", null));
    }

    @GetMapping("/sessions")
    public ResponseEntity<ApiResponse<List<ActiveSessionItem>>> listActiveSessions(HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ApiResponse.success(profileSecurityService.listActiveSessions(httpRequest)));
    }

    @DeleteMapping("/sessions/{id}")
    public ResponseEntity<ApiResponse<Void>> terminateSession(
            @PathVariable UUID id,
            @Valid @RequestBody ReauthPasswordRequest request,
            HttpServletRequest httpRequest) {
        profileSecurityService.terminateSession(id, request, httpRequest);
        return ResponseEntity.ok(ApiResponse.success("Session terminated successfully", null));
    }

    @PostMapping("/sessions/revoke-others")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> terminateOtherSessions(
            @Valid @RequestBody ReauthPasswordRequest request,
            HttpServletRequest httpRequest) {
        int count = profileSecurityService.terminateOtherSessions(request, httpRequest);
        return ResponseEntity.ok(ApiResponse.success("Signed out of other sessions", Map.of("revokedCount", count)));
    }

    @PutMapping("/two-factor")
    public ResponseEntity<ApiResponse<SecurityOverview>> toggleTwoFactor(
            @Valid @RequestBody ToggleTwoFactorRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ApiResponse.success(
                request.isEnabled() ? "Two-factor protection enabled" : "Two-factor protection disabled",
                profileSecurityService.toggleTwoFactor(request, httpRequest)));
    }

    @PutMapping("/recovery")
    public ResponseEntity<ApiResponse<SecurityOverview>> updateRecoverySettings(
            @Valid @RequestBody UpdateRecoveryRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ApiResponse.success("Recovery contact updated", profileSecurityService.updateRecoverySettings(request, httpRequest)));
    }

    @GetMapping("/login-history")
    public ResponseEntity<ApiResponse<List<LoginHistoryItem>>> getLoginHistory(
            @RequestParam(defaultValue = "40") int limit) {
        return ResponseEntity.ok(ApiResponse.success(profileSecurityService.listLoginHistory(limit)));
    }
}
