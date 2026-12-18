package com.brick.security.controller;

import com.brick.security.dto.RoleManagementDto.*;
import com.brick.security.service.RoleManagementService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class RoleManagementController {

    private final RoleManagementService roleManagementService;

    @GetMapping("/api/org-roles")
    public ResponseEntity<RoleListResponseDto> listRoles(
            @RequestParam(value = "filter", required = false) String filter,
            @RequestParam(value = "search", required = false) String search) {
        return ResponseEntity.ok(roleManagementService.listRoles(filter, search));
    }

    @GetMapping({
            "/api/org-roles/{roleId}",
            "/api/roles/{roleId:[0-9a-fA-F\\-]{36}}"
    })
    public ResponseEntity<RoleDetailDto> getRoleDetail(@PathVariable UUID roleId) {
        return ResponseEntity.ok(roleManagementService.getRoleDetail(roleId));
    }

    @GetMapping("/api/org-roles/{roleId}/permissions")
    public ResponseEntity<List<PermissionCatalogGroupDto>> getRolePermissions(@PathVariable UUID roleId) {
        return ResponseEntity.ok(roleManagementService.getRolePermissions(roleId));
    }

    @GetMapping({
            "/api/org-roles/{roleId}/users",
            "/api/roles/{roleId:[0-9a-fA-F\\-]{36}}/users"
    })
    public ResponseEntity<List<AssignedUserRoleDto>> getRoleAssignedUsers(@PathVariable UUID roleId) {
        return ResponseEntity.ok(roleManagementService.getRoleAssignedUsers(roleId));
    }

    @GetMapping("/api/permissions")
    public ResponseEntity<List<PermissionCatalogGroupDto>> getPermissionCatalog() {
        return ResponseEntity.ok(roleManagementService.getPermissionCatalog());
    }

    @GetMapping("/api/org-roles/custom-tiers")
    public ResponseEntity<List<CustomOperationalTierDto>> listCustomOperationalTiers() {
        return ResponseEntity.ok(roleManagementService.listCustomOperationalTiers());
    }

    @PutMapping("/api/org-roles/custom-tiers/{tierId}")
    public ResponseEntity<CustomOperationalTierDto> updateCustomOperationalTier(
            @PathVariable UUID tierId,
            @RequestBody UpdateCustomOperationalTierRequestDto req) {
        return ResponseEntity.ok(roleManagementService.updateCustomOperationalTier(tierId, req));
    }

    @PostMapping({"/api/org-roles", "/api/roles"})
    public ResponseEntity<RoleSummaryDto> createCustomRole(@RequestBody CreateOrUpdateRoleRequestDto req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(roleManagementService.createCustomRole(req));
    }

    @PostMapping({
            "/api/org-roles/{roleId}/preview-edit",
            "/api/roles/{roleId:[0-9a-fA-F\\-]{36}}/preview-edit"
    })
    public ResponseEntity<RoleEditPreviewDto> previewRoleEdit(
            @PathVariable UUID roleId,
            @RequestBody CreateOrUpdateRoleRequestDto req) {
        return ResponseEntity.ok(roleManagementService.previewRoleEdit(roleId, req));
    }

    @PutMapping({
            "/api/org-roles/{roleId}",
            "/api/roles/{roleId:[0-9a-fA-F\\-]{36}}"
    })
    public ResponseEntity<RoleSummaryDto> updateCustomRole(
            @PathVariable UUID roleId,
            @RequestBody CreateOrUpdateRoleRequestDto req) {
        return ResponseEntity.ok(roleManagementService.updateCustomRole(roleId, req));
    }

    @PostMapping({
            "/api/org-roles/{roleId}/duplicate",
            "/api/roles/{roleId:[0-9a-fA-F\\-]{36}}/duplicate"
    })
    public ResponseEntity<RoleSummaryDto> duplicateRole(
            @PathVariable UUID roleId,
            @RequestBody(required = false) DuplicateRoleRequestDto req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(roleManagementService.duplicateRole(roleId, req));
    }

    @PostMapping({
            "/api/org-roles/{roleId}/archive",
            "/api/roles/{roleId:[0-9a-fA-F\\-]{36}}/archive"
    })
    public ResponseEntity<RoleSummaryDto> archiveRole(
            @PathVariable UUID roleId,
            @RequestBody(required = false) ArchiveRoleRequestDto req) {
        return ResponseEntity.ok(roleManagementService.archiveRole(roleId, req));
    }

    @PostMapping({
            "/api/org-roles/{roleId}/restore",
            "/api/roles/{roleId:[0-9a-fA-F\\-]{36}}/restore"
    })
    public ResponseEntity<RoleSummaryDto> restoreRole(@PathVariable UUID roleId) {
        return ResponseEntity.ok(roleManagementService.restoreRole(roleId));
    }

    @PutMapping("/api/users/{userId}/role")
    public ResponseEntity<EffectivePermissionsDto> assignUserRole(
            @PathVariable UUID userId,
            @RequestBody AssignUserRoleRequestDto req) {
        return ResponseEntity.ok(roleManagementService.assignUserRole(userId, req));
    }

    @GetMapping("/api/users/{userId}/effective-permissions")
    public ResponseEntity<EffectivePermissionsDto> getUserEffectivePermissions(@PathVariable UUID userId) {
        return ResponseEntity.ok(roleManagementService.getUserEffectivePermissions(userId));
    }
}
