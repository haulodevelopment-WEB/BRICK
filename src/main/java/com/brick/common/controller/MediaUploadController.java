package com.brick.common.controller;

import com.brick.common.service.ImageStorageService;
import com.brick.security.OrganizationAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/uploads")
@RequiredArgsConstructor
public class MediaUploadController {

    private final ImageStorageService imageStorageService;
    private final OrganizationAccessService accessService;

    @PostMapping("/images")
    public ResponseEntity<Map<String, String>> uploadImage(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "scope", defaultValue = "departments") String scope) {
        accessService.requireAuthenticatedContext();
        return ResponseEntity.ok(imageStorageService.storeImage(file, scope));
    }
}
