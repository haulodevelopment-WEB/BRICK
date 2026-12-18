package com.brick.dev.controller;

import com.brick.auth.dto.AuthResponse;
import com.brick.common.response.ApiResponse;
import com.brick.dev.dto.DevOverviewDto;
import com.brick.dev.dto.DevSetPasswordRequest;
import com.brick.dev.dto.DevUserDto;
import com.brick.dev.dto.TableDataDto;
import com.brick.dev.dto.TableMetadataDto;
import com.brick.dev.service.DevPortalService;
import com.brick.dev.service.WorkspaceDemoSeederService;
import com.brick.dev.service.WorkspaceDemoSeederService.SeedResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/dev")
@Profile({"dev", "local", "test"})
@ConditionalOnProperty(name = "brick.dev-portal.enabled", havingValue = "true")
@RequiredArgsConstructor
public class DevPortalController {

    private final DevPortalService devPortalService;
    private final WorkspaceDemoSeederService workspaceDemoSeederService;

    @GetMapping("/tables")
    public ResponseEntity<ApiResponse<List<TableMetadataDto>>> getTables() {
        return ResponseEntity.ok(ApiResponse.success("Database tables and columns retrieved successfully", devPortalService.getAllTablesWithColumns()));
    }

    @GetMapping("/tables/{tableName}/data")
    public ResponseEntity<ApiResponse<TableDataDto>> getTableData(
            @PathVariable String tableName,
            @RequestParam(defaultValue = "50") int limit
    ) {
        return ResponseEntity.ok(ApiResponse.success("Table data retrieved successfully", devPortalService.getTableData(tableName, limit)));
    }

    @GetMapping("/users")
    public ResponseEntity<ApiResponse<List<DevUserDto>>> getDevUsers() {
        return ResponseEntity.ok(ApiResponse.success("Developer user accounts retrieved successfully", devPortalService.getDevUsers()));
    }

    @PostMapping("/users/{userId}/password")
    public ResponseEntity<ApiResponse<DevUserDto>> setDevUserPassword(
            @PathVariable UUID userId,
            @RequestBody DevSetPasswordRequest request
    ) {
        DevUserDto updated = devPortalService.setDevUserPassword(userId, request != null ? request.getPassword() : null);
        return ResponseEntity.ok(ApiResponse.success("Developer password updated for " + updated.getEmail(), updated));
    }

    @PostMapping("/login-as/{userId}")
    public ResponseEntity<ApiResponse<AuthResponse>> loginAsUser(
            @PathVariable UUID userId,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        AuthResponse authResponse = devPortalService.loginAsUser(userId, request, response);
        return ResponseEntity.ok(ApiResponse.success("Authenticated successfully as " + authResponse.getUser().getFullName(), authResponse));
    }

    @GetMapping("/overview")
    public ResponseEntity<ApiResponse<DevOverviewDto>> getDevOverview() {
        return ResponseEntity.ok(ApiResponse.success("Database overview retrieved successfully", devPortalService.getDevOverview()));
    }

    @PostMapping("/seed-workspace")
    public ResponseEntity<ApiResponse<SeedResult>> seedEnterpriseWorkspace(
            @RequestParam(defaultValue = "true") boolean reset) {
        return ResponseEntity.ok(ApiResponse.success(
                "Seeded 10 departments, 22 teams, 50 employees, projects, tasks, meetings, and time records",
                workspaceDemoSeederService.seedEnterpriseWorkspace(reset)));
    }
}
