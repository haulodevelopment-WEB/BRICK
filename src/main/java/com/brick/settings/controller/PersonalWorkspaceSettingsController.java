package com.brick.settings.controller;

import com.brick.common.response.ApiResponse;
import com.brick.settings.dto.PersonalWorkspaceSettingsDto;
import com.brick.settings.service.PersonalWorkspaceSettingsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/me/workspace-settings")
@RequiredArgsConstructor
public class PersonalWorkspaceSettingsController {

    private final PersonalWorkspaceSettingsService personalWorkspaceSettingsService;

    @GetMapping
    public ResponseEntity<ApiResponse<PersonalWorkspaceSettingsDto>> getSettings() {
        return ResponseEntity.ok(ApiResponse.success(personalWorkspaceSettingsService.getPersonalWorkspaceSettings()));
    }

    @PutMapping
    public ResponseEntity<ApiResponse<PersonalWorkspaceSettingsDto>> updateSettings(
            @Valid @RequestBody PersonalWorkspaceSettingsDto request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Workspace settings updated",
                personalWorkspaceSettingsService.updatePersonalWorkspaceSettings(request)));
    }
}
