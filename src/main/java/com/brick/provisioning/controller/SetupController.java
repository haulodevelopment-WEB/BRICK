package com.brick.provisioning.controller;

import com.brick.common.response.ApiResponse;
import com.brick.provisioning.dto.RegisterRequestDto;
import com.brick.provisioning.dto.SetupRequest;
import com.brick.provisioning.dto.SetupStatusResponse;
import com.brick.provisioning.service.SetupService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/setup")
@RequiredArgsConstructor
public class SetupController {

    private final SetupService setupService;

    @GetMapping("/status")
    public ResponseEntity<ApiResponse<SetupStatusResponse>> getStatus() {
        return ResponseEntity.ok(ApiResponse.success(setupService.getSetupStatus()));
    }

    @PostMapping("/initialize")
    public ResponseEntity<ApiResponse<Void>> initializeWorkspace(@Valid @RequestBody SetupRequest request) {
        setupService.provisionInitialWorkspace(request);
        return ResponseEntity.ok(ApiResponse.success("Initial workspace and owner account provisioned successfully", null));
    }

    @PostMapping("/register-company")
    public ResponseEntity<ApiResponse<Void>> registerCompany(@Valid @RequestBody RegisterRequestDto request) {
        setupService.registerCompany(request);
        return ResponseEntity.ok(ApiResponse.success("Workspace and owner account registered successfully", null));
    }
}
