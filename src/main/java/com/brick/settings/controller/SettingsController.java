package com.brick.settings.controller;

import com.brick.inbox.dto.NotificationPreferencesDto;
import com.brick.inbox.service.InboxControlService;
import com.brick.settings.dto.*;
import com.brick.settings.service.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/settings")
@RequiredArgsConstructor
@Slf4j
public class SettingsController {

    private final SettingsService settingsService;
    private final InboxControlService inboxControlService;

    @GetMapping("/notifications")
    public ResponseEntity<NotificationPreferencesDto> getNotificationPreferences() {
        return ResponseEntity.ok(inboxControlService.getNotificationPreferences());
    }

    @PutMapping("/notifications")
    public ResponseEntity<NotificationPreferencesDto> updateNotificationPreferences(
            @RequestBody NotificationPreferencesDto request) {
        return ResponseEntity.ok(inboxControlService.updateNotificationPreferences(request));
    }

    @GetMapping("/data")
    public ResponseEntity<SettingsPageDataDto> getSettingsData() {
        return ResponseEntity.ok(settingsService.getSettingsData());
    }

    @PutMapping("/organization")
    public ResponseEntity<WorkspaceSettingDto> updateOrganization(@RequestBody UpdateOrganizationRequestDto request) {
        return ResponseEntity.ok(settingsService.updateOrganization(request));
    }

    @PostMapping("/members/invite")
    public ResponseEntity<MemberSettingDto> inviteMember(@RequestBody InviteMemberRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(settingsService.inviteMember(request));
    }

    @PutMapping("/members/{id}/role")
    public ResponseEntity<MemberSettingDto> updateMemberRole(
            @PathVariable("id") String memberId,
            @RequestBody UpdateMemberRoleRequestDto request) {
        return ResponseEntity.ok(settingsService.updateMemberRole(memberId, request));
    }

    @PutMapping("/roles/{id}/permissions")
    public ResponseEntity<RolePermissionDto> updateRolePermissions(
            @PathVariable("id") String roleCode,
            @RequestBody UpdateRolePermissionsRequestDto request) {
        return ResponseEntity.ok(settingsService.updateRolePermissions(roleCode, request));
    }

    @DeleteMapping("/members/{id}")
    public ResponseEntity<Void> removeMember(@PathVariable("id") String memberId) {
        settingsService.removeMember(memberId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/integrations/{code}/toggle")
    public ResponseEntity<IntegrationSettingDto> toggleIntegration(@PathVariable("code") String code) {
        return ResponseEntity.ok(settingsService.toggleIntegration(code));
    }

    @PostMapping("/security/{key}/toggle")
    public ResponseEntity<SecurityPolicyDto> toggleSecurityPolicy(@PathVariable("key") String policyKey) {
        return ResponseEntity.ok(settingsService.toggleSecurityPolicy(policyKey));
    }

    @GetMapping("/hierarchy-roles")
    public ResponseEntity<HierarchyRolesPageDto> getHierarchyRolesData() {
        return ResponseEntity.ok(settingsService.getHierarchyRolesData());
    }

    @PutMapping("/hierarchy-roles/{roleCode}/permissions")
    public ResponseEntity<HierarchyRoleTemplateDto> updateHierarchyRolePermissions(
            @PathVariable("roleCode") String roleCode,
            @RequestBody UpdateRolePermissionsRequestDto request) {
        return ResponseEntity.ok(settingsService.updateHierarchyRolePermissions(roleCode, request));
    }

    @PostMapping("/manager-scopes")
    public ResponseEntity<ManagerScopeDto> assignManagerScope(@RequestBody CreateManagerScopeRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(settingsService.assignManagerScope(request));
    }

    @DeleteMapping("/manager-scopes/{id}")
    public ResponseEntity<Void> revokeManagerScope(@PathVariable("id") UUID scopeId) {
        settingsService.revokeManagerScope(scopeId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/overrides")
    public ResponseEntity<UserPermissionOverrideDto> createPermissionOverride(
            @RequestBody CreatePermissionOverrideRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(settingsService.createPermissionOverride(request));
    }

    @DeleteMapping("/overrides/{id}")
    public ResponseEntity<Void> revokePermissionOverride(@PathVariable("id") UUID overrideId) {
        settingsService.revokePermissionOverride(overrideId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/organization/transfer-ownership")
    public ResponseEntity<Map<String, Object>> transferOwnership(@RequestBody TransferOwnershipRequestDto request) {
        return ResponseEntity.ok(settingsService.transferOwnership(request));
    }
}
