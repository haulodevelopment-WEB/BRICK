package com.brick.security.controller;

import com.brick.security.PlatformAdminService;
import com.brick.security.dto.CreatePlatformSupportGrantRequestDto;
import com.brick.security.dto.PlatformSupportGrantDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/platform")
@RequiredArgsConstructor
public class PlatformAdminController {

    private final PlatformAdminService platformAdminService;

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> getPlatformHealth() {
        return ResponseEntity.ok(platformAdminService.getPlatformHealth());
    }

    @GetMapping("/tenants")
    public ResponseEntity<List<Map<String, Object>>> listTenants() {
        return ResponseEntity.ok(platformAdminService.listTenants());
    }

    @GetMapping("/tenants/{orgId}/support-overview")
    public ResponseEntity<Map<String, Object>> getAuditedTenantSupportOverview(@PathVariable("orgId") UUID orgId) {
        return ResponseEntity.ok(platformAdminService.getAuditedTenantSupportOverview(orgId));
    }

    @GetMapping("/support-grants")
    public ResponseEntity<List<PlatformSupportGrantDto>> listSupportGrants() {
        return ResponseEntity.ok(platformAdminService.listOrgSupportGrants());
    }

    @PostMapping("/support-grants")
    public ResponseEntity<PlatformSupportGrantDto> createSupportGrant(
            @RequestBody CreatePlatformSupportGrantRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(platformAdminService.grantSupportAccess(request));
    }

    @DeleteMapping("/support-grants/{grantId}")
    public ResponseEntity<Map<String, Object>> revokeSupportGrant(@PathVariable("grantId") UUID grantId) {
        platformAdminService.revokeSupportGrant(grantId);
        return ResponseEntity.ok(Map.of("success", true, "message", "Support grant revoked"));
    }
}
