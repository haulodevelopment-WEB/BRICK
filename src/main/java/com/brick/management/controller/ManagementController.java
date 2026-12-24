package com.brick.management.controller;

import com.brick.common.response.ApiResponse;
import com.brick.management.dto.ManagementDashboardDto;
import com.brick.management.service.ManagementDashboardService;
import com.brick.organization.entity.OrganizationStatus;
import com.brick.user.entity.UserStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/management")
@Profile({"dev", "local", "test"})
@ConditionalOnProperty(name = "brick.dev-portal.enabled", havingValue = "true")
@RequiredArgsConstructor
public class ManagementController {

    private final ManagementDashboardService managementDashboardService;

    @GetMapping("/dashboard")
    public ResponseEntity<ApiResponse<ManagementDashboardDto>> getDashboard() {
        return ResponseEntity.ok(ApiResponse.success(
                "Management dashboard data retrieved successfully",
                managementDashboardService.getDashboard()));
    }

    @PostMapping("/organizations/{orgId}/suspend")
    public ResponseEntity<ApiResponse<Void>> suspendOrganization(@PathVariable UUID orgId) {
        managementDashboardService.setOrganizationStatus(orgId, OrganizationStatus.SUSPENDED);
        return ResponseEntity.ok(ApiResponse.success("Organization suspended", null));
    }

    @PostMapping("/organizations/{orgId}/unsuspend")
    public ResponseEntity<ApiResponse<Void>> unsuspendOrganization(@PathVariable UUID orgId) {
        managementDashboardService.setOrganizationStatus(orgId, OrganizationStatus.ACTIVE);
        return ResponseEntity.ok(ApiResponse.success("Organization unsuspended", null));
    }

    @PostMapping("/users/{userId}/suspend")
    public ResponseEntity<ApiResponse<Void>> suspendUser(@PathVariable UUID userId) {
        managementDashboardService.setUserStatus(userId, UserStatus.SUSPENDED);
        return ResponseEntity.ok(ApiResponse.success("User suspended", null));
    }

    @PostMapping("/users/{userId}/unsuspend")
    public ResponseEntity<ApiResponse<Void>> unsuspendUser(@PathVariable UUID userId) {
        managementDashboardService.setUserStatus(userId, UserStatus.ACTIVE);
        return ResponseEntity.ok(ApiResponse.success("User unsuspended", null));
    }

    @DeleteMapping("/organizations/{orgId}")
    public ResponseEntity<ApiResponse<Void>> deleteOrganization(@PathVariable UUID orgId) {
        managementDashboardService.deleteOrganizationAndAllData(orgId);
        return ResponseEntity.ok(ApiResponse.success("Organization and all related data deleted", null));
    }
}
