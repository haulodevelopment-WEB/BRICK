package com.brick.meeting.controller;

import com.brick.meeting.dto.*;
import com.brick.meeting.service.MeetingAttachmentService;
import com.brick.meeting.service.MeetingPermissionService;
import com.brick.meeting.service.MeetingService;
import com.brick.security.OrganizationAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/meetings")
@RequiredArgsConstructor
public class MeetingController {

    private final MeetingService meetingService;
    private final MeetingAttachmentService attachmentService;
    private final MeetingPermissionService permissionService;
    private final OrganizationAccessService accessService;

    @GetMapping("/invite-options")
    public ResponseEntity<MeetingInviteOptionsDto> getInviteOptions() {
        return ResponseEntity.ok(permissionService.getInviteOptions(
                accessService.requireAuthenticatedContext().organization().getId()));
    }

    @GetMapping
    public ResponseEntity<List<MeetingDetailDto>> listMeetings(
            @RequestParam(name = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(name = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return ResponseEntity.ok(meetingService.listMeetings(fromDate, toDate));
    }

    @PostMapping
    public ResponseEntity<MeetingDetailDto> createMeeting(@RequestBody CreateMeetingRequestDto req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(meetingService.createMeeting(req));
    }

    @GetMapping("/{meetingId}")
    public ResponseEntity<MeetingDetailDto> getMeetingDetail(@PathVariable UUID meetingId) {
        return ResponseEntity.ok(meetingService.getMeetingDetail(meetingId));
    }

    @PutMapping("/{meetingId}")
    public ResponseEntity<MeetingDetailDto> updateMeeting(
            @PathVariable UUID meetingId,
            @RequestBody UpdateMeetingRequestDto req) {
        return ResponseEntity.ok(meetingService.updateMeeting(meetingId, req));
    }

    @PostMapping("/{meetingId}/cancel")
    public ResponseEntity<MeetingDetailDto> cancelMeeting(
            @PathVariable UUID meetingId,
            @RequestBody(required = false) Map<String, String> body) {
        String reason = body != null ? body.get("reason") : null;
        return ResponseEntity.ok(meetingService.cancelMeeting(meetingId, reason));
    }

    @GetMapping("/{meetingId}/activity")
    public ResponseEntity<List<MeetingActivityDto>> listActivity(@PathVariable UUID meetingId) {
        return ResponseEntity.ok(meetingService.listActivity(meetingId));
    }

    @GetMapping("/{meetingId}/history")
    public ResponseEntity<List<MeetingInvitationHistoryDto>> listInvitationHistory(@PathVariable UUID meetingId) {
        return ResponseEntity.ok(meetingService.listInvitationHistory(meetingId));
    }

    @PostMapping("/{meetingId}/agenda")
    public ResponseEntity<MeetingAgendaItemDto> addAgendaItem(
            @PathVariable UUID meetingId,
            @RequestBody CreateAgendaItemRequestDto req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(meetingService.addAgendaItem(meetingId, req));
    }

    @PatchMapping("/{meetingId}/agenda/{agendaId}")
    public ResponseEntity<MeetingAgendaItemDto> updateAgendaItem(
            @PathVariable UUID meetingId,
            @PathVariable UUID agendaId,
            @RequestBody UpdateAgendaItemRequestDto req) {
        return ResponseEntity.ok(meetingService.updateAgendaItem(meetingId, agendaId, req));
    }

    @PostMapping("/{meetingId}/agenda/{agendaId}/convert-task")
    public ResponseEntity<MeetingAgendaItemDto> convertAgendaToTask(
            @PathVariable UUID meetingId,
            @PathVariable UUID agendaId,
            @RequestBody(required = false) ConvertActionItemTaskRequestDto req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(meetingService.convertAgendaItemToTask(meetingId, agendaId, req));
    }

    @GetMapping("/{meetingId}/attachments")
    public ResponseEntity<List<MeetingAttachmentDto>> listAttachments(@PathVariable UUID meetingId) {
        return ResponseEntity.ok(attachmentService.listVisibleAttachments(meetingId));
    }

    @PostMapping(value = "/{meetingId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MeetingAttachmentDto> uploadAttachment(
            @PathVariable UUID meetingId,
            @RequestParam(name = "commentId", required = false) UUID commentId,
            @RequestPart("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(attachmentService.uploadAttachment(meetingId, commentId, file));
    }

    @GetMapping("/{meetingId}/attachments/{attachmentId}/download")
    public ResponseEntity<Resource> downloadAttachment(
            @PathVariable UUID meetingId,
            @PathVariable UUID attachmentId) {
        var download = attachmentService.loadAttachmentForDownload(meetingId, attachmentId);
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(download.metadata().getContentType());
        } catch (Exception e) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(download.metadata().getOriginalFileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(download.resource());
    }
}
