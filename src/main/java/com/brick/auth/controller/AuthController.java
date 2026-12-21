package com.brick.auth.controller;

import com.brick.auth.dto.AuthResponse;
import com.brick.auth.dto.CsrfResponse;
import com.brick.auth.dto.FirstLoginPasswordRequest;
import com.brick.auth.dto.LoginRequest;
import com.brick.auth.dto.OrganizationMembershipDto;
import com.brick.auth.dto.SwitchOrganizationRequest;
import com.brick.auth.dto.UserProfileDto;
import com.brick.auth.service.AuthService;
import com.brick.common.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        AuthResponse response = authService.login(request, httpRequest, httpResponse);
        return ResponseEntity.ok(ApiResponse.success("Authentication successful", response));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserProfileDto>> getCurrentUser() {
        UserProfileDto profile = authService.getCurrentUserProfile();
        return ResponseEntity.ok(ApiResponse.success(profile));
    }

    @PostMapping("/first-login-password")
    public ResponseEntity<ApiResponse<UserProfileDto>> updateFirstLoginPassword(
            @Valid @RequestBody FirstLoginPasswordRequest request
    ) {
        UserProfileDto profile = authService.updateFirstLoginPassword(request);
        return ResponseEntity.ok(ApiResponse.success("Password updated successfully", profile));
    }

    @GetMapping("/organizations")
    public ResponseEntity<ApiResponse<java.util.List<OrganizationMembershipDto>>> listOrganizations() {
        return ResponseEntity.ok(ApiResponse.success(authService.listActiveOrganizations()));
    }

    @PostMapping("/switch-organization")
    public ResponseEntity<ApiResponse<OrganizationMembershipDto>> switchOrganization(
            @Valid @RequestBody SwitchOrganizationRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        OrganizationMembershipDto switched = authService.switchOrganization(request.getOrganizationId(), httpRequest, httpResponse);
        return ResponseEntity.ok(ApiResponse.success("Active organization switched", switched));
    }

    @GetMapping("/csrf")
    public ResponseEntity<ApiResponse<CsrfResponse>> getCsrfToken(HttpServletRequest request) {
        CsrfToken csrfToken = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (csrfToken == null) {
            csrfToken = (CsrfToken) request.getAttribute("_csrf");
        }
        if (csrfToken != null) {
            CsrfResponse response = CsrfResponse.builder()
                    .token(csrfToken.getToken())
                    .headerName(csrfToken.getHeaderName())
                    .parameterName(csrfToken.getParameterName())
                    .build();
            return ResponseEntity.ok(ApiResponse.success(response));
        }
        return ResponseEntity.ok(ApiResponse.success(new CsrfResponse()));
    }
}
