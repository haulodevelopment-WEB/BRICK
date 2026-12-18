package com.brick.profile.controller;

import com.brick.common.response.ApiResponse;
import com.brick.profile.dto.UserPreferencesDto;
import com.brick.profile.service.ProfilePreferencesService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/me/preferences")
@RequiredArgsConstructor
public class ProfilePreferencesController {

    private final ProfilePreferencesService profilePreferencesService;

    @GetMapping
    public ResponseEntity<ApiResponse<UserPreferencesDto>> getPreferences() {
        return ResponseEntity.ok(ApiResponse.success(profilePreferencesService.getPreferences()));
    }

    @PutMapping
    public ResponseEntity<ApiResponse<UserPreferencesDto>> updatePreferences(@Valid @RequestBody UserPreferencesDto request) {
        return ResponseEntity.ok(ApiResponse.success("Preferences updated successfully", profilePreferencesService.updatePreferences(request)));
    }
}
