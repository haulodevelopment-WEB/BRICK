package com.brick.provisioning.controller;

import com.brick.auth.dto.OrganizationMembershipDto;
import com.brick.auth.dto.UserProfileDto;
import com.brick.auth.service.AuthService;
import com.brick.common.response.ApiResponse;
import com.brick.common.validation.PasswordPolicyValidator;
import com.brick.organization.entity.Organization;
import com.brick.provisioning.dto.CreateOrganizationRequestDto;
import com.brick.provisioning.dto.RegisterRequestDto;
import com.brick.provisioning.dto.SetupRegisterRequest;
import com.brick.provisioning.dto.SetupRegisterResponse;
import com.brick.provisioning.dto.SetupStatusResponse;
import com.brick.provisioning.service.SetupService;
import com.brick.security.CustomUserDetails;
import com.brick.security.SecurityUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/setup")
@RequiredArgsConstructor
public class SetupController {

    private final SetupService setupService;
    private final AuthService authService;

    @Value("${brick.turnstile.enabled:false}")
    private boolean turnstileEnabled;

    @Value("${brick.turnstile.site-key:}")
    private String turnstileSiteKey;

    @GetMapping("/config")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getConfig() {
        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "turnstileEnabled", turnstileEnabled,
                "turnstileSiteKey", turnstileEnabled && turnstileSiteKey != null ? turnstileSiteKey : ""
        )));
    }

    @GetMapping("/status")
    public ResponseEntity<ApiResponse<SetupStatusResponse>> getStatus() {
        return ResponseEntity.ok(ApiResponse.success(setupService.getSetupStatus()));
    }

    @GetMapping("/email-available")
    public ResponseEntity<ApiResponse<Map<String, Boolean>>> isEmailAvailable(@RequestParam("email") String email) {
        return ResponseEntity.ok(ApiResponse.success(Map.of("available", setupService.isEmailAvailable(email))));
    }

    @GetMapping("/password-rules")
    public ResponseEntity<ApiResponse<PasswordPolicyValidator.PasswordRulesSpec>> getPasswordRules() {
        return ResponseEntity.ok(ApiResponse.success(PasswordPolicyValidator.RULES));
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<SetupRegisterResponse>> register(
            @Valid @RequestBody SetupRegisterRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        String clientIp = resolveClientIp(httpRequest);
        var ownerUser = setupService.register(request, clientIp);
        UserProfileDto profile = authService.authenticateAfterRegistration(
                ownerUser.getEmail(),
                request.getAccount().getPassword(),
                httpRequest,
                httpResponse
        );
        SetupRegisterResponse body = SetupRegisterResponse.builder()
                .user(profile)
                .redirectUrl("/pages/dashboard/dashboard.html")
                .build();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Workspace and owner account registered successfully", body));
    }

    @Deprecated
    @PostMapping("/register-company")
    public ResponseEntity<ApiResponse<Void>> registerCompany(@Valid @RequestBody RegisterRequestDto request) {
        setupService.registerCompany(request);
        return ResponseEntity.ok(ApiResponse.success("Workspace and owner account registered successfully", null));
    }

    @PostMapping("/organizations")
    public ResponseEntity<ApiResponse<OrganizationMembershipDto>> createOrganization(
            @Valid @RequestBody CreateOrganizationRequestDto request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        CustomUserDetails userDetails = SecurityUtils.getRequiredAuthenticatedUser();
        Organization created = setupService.createOrganizationForAuthenticatedUser(userDetails.getId(), request);
        OrganizationMembershipDto switched = authService.switchOrganization(created.getId(), httpRequest, httpResponse);
        return ResponseEntity.ok(ApiResponse.success("Organization created and activated", switched));
    }

    private String resolveClientIp(HttpServletRequest request) {
        return request.getRemoteAddr();
    }
}
