package com.brick.profile.sharing.controller;

import com.brick.common.response.ApiResponse;
import com.brick.profile.sharing.dto.ProfileSharingDto.PublicSharedProfileDTO;
import com.brick.profile.sharing.dto.ProfileSharingDto.VerifyShareAccessRequestDTO;
import com.brick.profile.sharing.service.ProfileSharingService;
import com.brick.profile.sharing.service.ProfileSharingService.BinaryAsset;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/shared/profile")
@RequiredArgsConstructor
public class PublicSharedProfileController {

    private final ProfileSharingService profileSharingService;

    @GetMapping("/{token}")
    public ResponseEntity<ApiResponse<PublicSharedProfileDTO>> getSharedProfile(
            @PathVariable("token") String token,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                profileSharingService.getPublicSharedProfile(token, resolveBaseUrl(request))));
    }

    @PostMapping("/{token}/verify")
    public ResponseEntity<ApiResponse<PublicSharedProfileDTO>> verifySharedAccess(
            @PathVariable("token") String token,
            @RequestBody(required = false) VerifyShareAccessRequestDTO req,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                profileSharingService.verifyPublicSharedProfile(token, req, resolveBaseUrl(request))));
    }

    @GetMapping("/{token}/download")
    public ResponseEntity<byte[]> downloadSharedOutput(
            @PathVariable("token") String token,
            @RequestParam(value = "type", defaultValue = "document") String type,
            @RequestParam(value = "format", defaultValue = "pdf") String format,
            @RequestParam(value = "email", required = false) String recipientEmail) {
        BinaryAsset asset = profileSharingService.downloadPublicSharedOutput(token, type, format, null, recipientEmail);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + asset.filename() + "\"")
                .contentType(MediaType.parseMediaType(asset.contentType()))
                .body(asset.bytes());
    }

    @PostMapping("/{token}/download")
    public ResponseEntity<byte[]> downloadSharedOutputPost(
            @PathVariable("token") String token,
            @RequestParam(value = "type", defaultValue = "document") String type,
            @RequestParam(value = "format", defaultValue = "pdf") String format,
            @RequestBody(required = false) VerifyShareAccessRequestDTO req) {
        String password = req != null ? req.getPassword() : null;
        String recipientEmail = req != null ? req.getRecipientEmail() : null;
        BinaryAsset asset = profileSharingService.downloadPublicSharedOutput(token, type, format, password, recipientEmail);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + asset.filename() + "\"")
                .contentType(MediaType.parseMediaType(asset.contentType()))
                .body(asset.bytes());
    }

    private String resolveBaseUrl(HttpServletRequest req) {
        String scheme = req.getScheme();
        String host = req.getServerName();
        int port = req.getServerPort();
        boolean defaultPort = ("http".equalsIgnoreCase(scheme) && port == 80)
                || ("https".equalsIgnoreCase(scheme) && port == 443);
        return defaultPort ? (scheme + "://" + host) : (scheme + "://" + host + ":" + port);
    }
}
