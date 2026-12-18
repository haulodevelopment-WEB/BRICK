package com.brick.profile.sharing.controller;

import com.brick.common.response.ApiResponse;
import com.brick.profile.sharing.dto.ProfileSharingDto.*;
import com.brick.profile.sharing.service.ProfileSharingService;
import com.brick.profile.sharing.service.ProfileSharingService.BinaryAsset;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/profile/me")
@RequiredArgsConstructor
public class ProfileSharingController {

    private final ProfileSharingService profileSharingService;

    @Data
    public static class SharePreviewRequest {
        private List<String> documentFields;
        private List<String> cardFields;
    }

    @GetMapping("/share-preview")
    public ResponseEntity<ApiResponse<ProfileSharePreviewDTO>> getSharePreview(
            @RequestParam(value = "docFields", required = false) List<String> docFields,
            @RequestParam(value = "cardFields", required = false) List<String> cardFields,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                profileSharingService.getSharePreview(docFields, cardFields, resolveBaseUrl(request))));
    }

    @PostMapping("/share-preview")
    public ResponseEntity<ApiResponse<ProfileSharePreviewDTO>> postSharePreview(
            @RequestBody(required = false) SharePreviewRequest body,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                profileSharingService.getSharePreview(
                        body != null ? body.getDocumentFields() : null,
                        body != null ? body.getCardFields() : null,
                        resolveBaseUrl(request))));
    }

    @GetMapping("/share-preferences")
    public ResponseEntity<ApiResponse<ProfileSharePreferencesDTO>> getSharePreferences() {
        return ResponseEntity.ok(ApiResponse.success(profileSharingService.getSharePreferences()));
    }

    @PutMapping("/share-preferences")
    public ResponseEntity<ApiResponse<ProfileSharePreferencesDTO>> updateSharePreferences(
            @RequestBody ProfileSharePreferencesDTO req) {
        return ResponseEntity.ok(ApiResponse.success("Sharing preferences saved",
                profileSharingService.updateSharePreferences(req)));
    }

    @PostMapping("/share-document")
    public ResponseEntity<ApiResponse<GeneratedDocumentResponseDTO>> generateDocument(
            @RequestBody(required = false) ProfileDocumentRequestDTO req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Detailed Profile Document generated",
                        profileSharingService.generateDocument(req)));
    }

    @GetMapping("/share-documents/{id}/download")
    public ResponseEntity<byte[]> downloadOwnDocument(@PathVariable("id") UUID id) {
        BinaryAsset asset = profileSharingService.downloadOwnDocument(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + asset.filename() + "\"")
                .contentType(MediaType.parseMediaType(asset.contentType()))
                .body(asset.bytes());
    }

    @PostMapping("/share-card")
    public ResponseEntity<ApiResponse<GeneratedCardResponseDTO>> generateCard(
            @RequestBody(required = false) ProfileCardRequestDTO req,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Digital Profile Card generated",
                        profileSharingService.generateCard(req, resolveBaseUrl(request))));
    }

    @GetMapping("/share-cards/{id}/download")
    public ResponseEntity<byte[]> downloadOwnCard(
            @PathVariable("id") UUID id,
            @RequestParam(value = "format", defaultValue = "png") String format) {
        BinaryAsset asset = profileSharingService.downloadOwnCardAsset(id, format);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + asset.filename() + "\"")
                .contentType(MediaType.parseMediaType(asset.contentType()))
                .body(asset.bytes());
    }

    @PostMapping("/share")
    public ResponseEntity<ApiResponse<ProfileShareBundleResponseDTO>> createShareBundle(
            @RequestBody(required = false) CreateShareLinkRequestDTO req,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Profile share link created",
                        profileSharingService.createShareBundle(req, resolveBaseUrl(request))));
    }

    @GetMapping("/share-links")
    public ResponseEntity<ApiResponse<List<ProfileShareLinkDTO>>> listShareLinks(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                profileSharingService.listShareLinks(resolveBaseUrl(request))));
    }

    @GetMapping("/share-history")
    public ResponseEntity<ApiResponse<List<ProfileShareHistoryDTO>>> listShareHistory() {
        return ResponseEntity.ok(ApiResponse.success(profileSharingService.listShareHistory()));
    }

    @PatchMapping("/share-links/{id}/revoke")
    public ResponseEntity<ApiResponse<ProfileShareLinkDTO>> revokeShareLink(@PathVariable("id") UUID id) {
        return ResponseEntity.ok(ApiResponse.success("Share link revoked",
                profileSharingService.revokeShareLink(id)));
    }

    @PatchMapping("/share-links/{id}/extend")
    public ResponseEntity<ApiResponse<ProfileShareLinkDTO>> extendShareLink(
            @PathVariable("id") UUID id,
            @RequestBody(required = false) ExtendLinkExpiryRequestDTO req) {
        return ResponseEntity.ok(ApiResponse.success("Share link expiry extended",
                profileSharingService.extendShareLink(id, req)));
    }

    @PostMapping("/share-email")
    public ResponseEntity<ApiResponse<ProfileShareEmailResponseDTO>> shareByEmail(
            @RequestBody ProfileShareEmailRequestDTO req,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Profile shared via email",
                        profileSharingService.shareByEmail(req, resolveBaseUrl(request))));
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
