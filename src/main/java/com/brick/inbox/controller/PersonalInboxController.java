package com.brick.inbox.controller;

import com.brick.inbox.dto.*;
import com.brick.inbox.service.PersonalAttachmentService;
import com.brick.inbox.service.PersonalInboxService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/inbox/personal")
@RequiredArgsConstructor
public class PersonalInboxController {

    private final PersonalInboxService personalInboxService;
    private final PersonalAttachmentService attachmentService;

    @GetMapping
    public ResponseEntity<PersonalInboxResponseDto> listConversations(
            @RequestParam(name = "filter", defaultValue = "ALL") String filter,
            @RequestParam(name = "relatedType", defaultValue = "ALL") String relatedType,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "25") int size,
            @RequestParam(name = "activeConversationId", required = false) UUID activeConversationId) {
        return ResponseEntity.ok(personalInboxService.listConversations(
                filter, relatedType, q, page, size, activeConversationId));
    }

    @GetMapping("/compose-options")
    public ResponseEntity<PersonalComposeOptionsDto> getComposeOptions(
            @RequestParam(name = "employeeQuery", required = false) String employeeQuery,
            @RequestParam(name = "relatedType", required = false) String relatedType,
            @RequestParam(name = "relatedQuery", required = false) String relatedQuery) {
        return ResponseEntity.ok(personalInboxService.getComposeOptions(employeeQuery, relatedType, relatedQuery));
    }

    @GetMapping("/requests")
    public ResponseEntity<List<PersonalRequestDto>> listRequests(
            @RequestParam(name = "scope", defaultValue = "ALL") String scope,
            @RequestParam(name = "status", defaultValue = "ALL") String status,
            @RequestParam(name = "q", required = false) String q) {
        return ResponseEntity.ok(personalInboxService.listRequests(scope, status, q));
    }

    @PostMapping("/requests")
    public ResponseEntity<PersonalConversationDetailDto> createPersonalRequest(
            @RequestBody CreatePersonalConversationRequestDto request) {
        request.setMessageType("REQUEST");
        return ResponseEntity.status(HttpStatus.CREATED).body(personalInboxService.createConversation(request));
    }

    @PatchMapping("/requests/{id}")
    public ResponseEntity<PersonalRequestDto> updateRequestStatus(
            @PathVariable UUID id,
            @RequestBody UpdatePersonalRequestStatusDto request) {
        return ResponseEntity.ok(personalInboxService.updateRequestStatus(id, request));
    }

    @GetMapping("/attachments/{attachmentId}/download")
    public ResponseEntity<Resource> downloadAttachment(@PathVariable UUID attachmentId) {
        var download = attachmentService.loadAttachmentForDownload(attachmentId);
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(download.metadata().getContentType());
        } catch (Exception ex) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(download.metadata().getFileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(download.resource());
    }

    @GetMapping("/{conversationId}")
    public ResponseEntity<PersonalConversationDetailDto> getConversationDetail(@PathVariable UUID conversationId) {
        return ResponseEntity.ok(personalInboxService.getConversationDetail(conversationId));
    }

    @PostMapping
    public ResponseEntity<PersonalConversationDetailDto> createConversation(
            @RequestBody CreatePersonalConversationRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(personalInboxService.createConversation(request));
    }

    @PostMapping("/{id}/messages")
    public ResponseEntity<PersonalMessageDto> sendReply(
            @PathVariable UUID id,
            @RequestBody SendPersonalReplyRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(personalInboxService.sendReply(id, request));
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<PersonalConversationSummaryDto> markRead(
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Boolean> body) {
        boolean read = body == null || !body.containsKey("read") || Boolean.TRUE.equals(body.get("read"));
        return ResponseEntity.ok(personalInboxService.setReadState(id, read));
    }

    @PatchMapping("/{id}/unread")
    public ResponseEntity<PersonalConversationSummaryDto> markUnread(@PathVariable UUID id) {
        return ResponseEntity.ok(personalInboxService.setReadState(id, false));
    }

    @PatchMapping("/{id}/archive")
    public ResponseEntity<PersonalConversationSummaryDto> archiveConversation(
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Boolean> body) {
        boolean archived = body == null || !body.containsKey("archived") || Boolean.TRUE.equals(body.get("archived"));
        return ResponseEntity.ok(personalInboxService.setArchivedState(id, archived));
    }

    @PatchMapping("/{id}/mute")
    public ResponseEntity<PersonalConversationSummaryDto> muteConversation(
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Boolean> body) {
        boolean muted = body == null || !body.containsKey("muted") || Boolean.TRUE.equals(body.get("muted"));
        return ResponseEntity.ok(personalInboxService.setMutedState(id, muted));
    }

    @PostMapping(value = "/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<List<PersonalAttachmentDto>> uploadAttachments(
            @PathVariable UUID id,
            @RequestParam(name = "messageId", required = false) UUID messageId,
            @RequestParam(name = "files", required = false) List<MultipartFile> files,
            @RequestParam(name = "file", required = false) MultipartFile file) {
        List<MultipartFile> combined = new java.util.ArrayList<>();
        if (files != null) combined.addAll(files);
        if (file != null && !file.isEmpty()) combined.add(file);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(attachmentService.uploadAttachments(id, messageId, combined));
    }
}
