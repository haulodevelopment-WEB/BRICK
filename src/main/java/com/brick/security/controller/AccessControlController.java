package com.brick.security.controller;

import com.brick.common.exception.ResourceNotFoundException;
import com.brick.security.AccessScopeService;
import com.brick.security.dto.AccessLevelDto;
import com.brick.security.dto.UpdateUserAccessRequestDto;
import com.brick.security.dto.UserAccessSummaryDto;
import com.brick.settings.dto.CreatePermissionOverrideRequestDto;
import com.brick.settings.dto.HierarchyRoleTemplateDto;
import com.brick.settings.dto.UpdateRolePermissionsRequestDto;
import com.brick.settings.dto.UserPermissionOverrideDto;
import com.brick.settings.service.SettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AccessControlController {

    private final AccessScopeService accessScopeService;
    private final SettingsService settingsService;

    @GetMapping("/access-levels")
    public ResponseEntity<List<AccessLevelDto>> getAccessLevels() {
        return ResponseEntity.ok(accessScopeService.listAccessLevels());
    }

    @GetMapping("/roles")
    public ResponseEntity<List<HierarchyRoleTemplateDto>> getRoles() {
        return ResponseEntity.ok(settingsService.getHierarchyRolesData().getRoles());
    }

    @GetMapping("/roles/{roleId}/permissions")
    public ResponseEntity<HierarchyRoleTemplateDto> getRolePermissions(@PathVariable("roleId") String roleId) {
        HierarchyRoleTemplateDto match = settingsService.getHierarchyRolesData().getRoles().stream()
                .filter(r -> r.getRoleCode().equalsIgnoreCase(roleId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Role template not found: " + roleId));
        return ResponseEntity.ok(match);
    }

    @PutMapping("/roles/{roleId}/permissions")
    public ResponseEntity<HierarchyRoleTemplateDto> updateRolePermissions(
            @PathVariable("roleId") String roleId,
            @RequestBody UpdateRolePermissionsRequestDto request) {
        return ResponseEntity.ok(settingsService.updateHierarchyRolePermissions(roleId, request));
    }

    @GetMapping("/users/{id}/access")
    public ResponseEntity<UserAccessSummaryDto> getUserAccess(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(accessScopeService.getUserAccessSummary(id));
    }

    @PutMapping("/users/{id}/access")
    public ResponseEntity<UserAccessSummaryDto> updateUserAccess(
            @PathVariable("id") UUID id,
            @RequestBody UpdateUserAccessRequestDto request) {
        return ResponseEntity.ok(accessScopeService.updateUserAccess(id, request));
    }

    @PostMapping("/users/{id}/permission-overrides")
    public ResponseEntity<UserPermissionOverrideDto> addUserPermissionOverride(
            @PathVariable("id") UUID id,
            @RequestBody CreatePermissionOverrideRequestDto request) {
        if (request == null) {
            request = new CreatePermissionOverrideRequestDto();
        }
        UserAccessSummaryDto summary = accessScopeService.getUserAccessSummary(id);
        request.setUserId(summary.getUserId());
        if (summary.getEmployeeId() != null) {
            request.setEmployeeId(summary.getEmployeeId());
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(settingsService.createPermissionOverride(request));
    }

    @DeleteMapping("/users/{id}/permission-overrides/{overrideId}")
    public ResponseEntity<Map<String, Object>> revokeUserPermissionOverride(
            @PathVariable("id") UUID id,
            @PathVariable("overrideId") UUID overrideId) {
        settingsService.revokePermissionOverrideForUser(id, overrideId);
        return ResponseEntity.ok(Map.of("success", true, "message", "Permission override revoked"));
    }
}
