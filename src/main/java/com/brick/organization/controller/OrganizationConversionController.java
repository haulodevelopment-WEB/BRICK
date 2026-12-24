package com.brick.organization.controller;

import com.brick.auth.dto.UserProfileDto;
import com.brick.common.response.ApiResponse;
import com.brick.organization.dto.ConvertOrganizationRequest;
import com.brick.organization.service.OrganizationConversionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/organization")
@RequiredArgsConstructor
public class OrganizationConversionController {

    private final OrganizationConversionService conversionService;

    @PostMapping("/convert")
    public ResponseEntity<ApiResponse<UserProfileDto>> convertToOrganization(
            @RequestBody ConvertOrganizationRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                "Workspace converted to organization",
                conversionService.convertToOrganization(request)));
    }
}
