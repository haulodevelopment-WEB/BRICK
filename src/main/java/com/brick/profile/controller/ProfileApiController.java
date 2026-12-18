package com.brick.profile.controller;

import com.brick.common.response.ApiResponse;
import com.brick.profile.dto.EmployeePrivacyDto;
import com.brick.profile.dto.MyProfileDto;
import com.brick.profile.dto.RoleProfileContextDto.*;
import com.brick.profile.service.MyProfileService;
import com.brick.profile.service.ProfilePrivacyService;
import com.brick.profile.service.RoleProfileContextService;
import com.brick.security.OrganizationAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Unified role-aware /api/profile endpoints returning strictly authorized personal
 * profile, privacy settings, and role-scoped context records.
 */
@RestController
@RequestMapping("/api/profile")
@RequiredArgsConstructor
public class ProfileApiController {

    private final MyProfileService myProfileService;
    private final ProfilePrivacyService profilePrivacyService;
    private final RoleProfileContextService roleProfileContextService;
    private final OrganizationAccessService accessService;

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<MyProfileDto>> getMyProfileUnified() {
        return ResponseEntity.ok(ApiResponse.success(myProfileService.getMyProfile()));
    }

    @GetMapping("/me/privacy")
    public ResponseEntity<ApiResponse<EmployeePrivacyDto>> getPrivacy() {
        return ResponseEntity.ok(ApiResponse.success(
                profilePrivacyService.getPrivacySettings(accessService.requireAuthenticatedContext())));
    }

    @PutMapping("/me/privacy")
    public ResponseEntity<ApiResponse<EmployeePrivacyDto>> updatePrivacy(@RequestBody EmployeePrivacyDto request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Privacy settings saved",
                profilePrivacyService.updatePrivacySettings(accessService.requireAuthenticatedContext(), request)));
    }

    @GetMapping("/me/team")
    public ResponseEntity<ApiResponse<TeamRoleContextDto>> getTeamContext() {
        return ResponseEntity.ok(ApiResponse.success(roleProfileContextService.getTeamContext()));
    }

    @GetMapping("/me/department")
    public ResponseEntity<ApiResponse<DepartmentRoleContextDto>> getDepartmentContext() {
        return ResponseEntity.ok(ApiResponse.success(roleProfileContextService.getDepartmentContext()));
    }

    @GetMapping("/me/organization")
    public ResponseEntity<ApiResponse<OrganizationRoleContextDto>> getOrganizationContext() {
        return ResponseEntity.ok(ApiResponse.success(roleProfileContextService.getOrganizationContext()));
    }

    @GetMapping("/me/hr")
    public ResponseEntity<ApiResponse<HrRoleContextDto>> getHrContext() {
        return ResponseEntity.ok(ApiResponse.success(roleProfileContextService.getHrContext()));
    }
}
