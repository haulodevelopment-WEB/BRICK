package com.brick.dailyupdate.controller;

import com.brick.common.exception.BadRequestException;
import com.brick.dailyupdate.dto.DailyUpdateRequestDto;
import com.brick.dailyupdate.dto.DailyUpdateResponseDto;
import com.brick.dailyupdate.dto.DailyUpdateSuggestionDto;
import com.brick.dailyupdate.dto.DailyUpdateWorkflowDto.*;
import com.brick.dailyupdate.service.DailyUpdatePolicyService;
import com.brick.dailyupdate.service.DailyUpdateService;
import com.brick.dailyupdate.service.DailyUpdateWorkflowService;
import com.brick.security.OrganizationAccessService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/daily-updates")
@RequiredArgsConstructor
public class DailyUpdateController {

    private final DailyUpdateService dailyUpdateService;
    private final DailyUpdateWorkflowService workflowService;
    private final DailyUpdatePolicyService policyService;
    private final OrganizationAccessService accessService;

    // --- Legacy & Today Context Endpoints ---

    @GetMapping("/today")
    public ResponseEntity<DailyUpdateResponseDto> getTodayUpdate() {
        return ResponseEntity.ok(dailyUpdateService.getTodayUpdateForCurrentUser());
    }

    @GetMapping("/my/today")
    public ResponseEntity<MyTodayContextDto> getMyTodayContext(
            @RequestParam(value = "projectId", required = false) String projectId,
            @RequestParam(value = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        UUID parsedProjectId = projectId != null && !projectId.isBlank() ? parseUuid(projectId, "Project ID") : null;
        return ResponseEntity.ok(workflowService.getMyTodayContext(parsedProjectId, date));
    }

    @GetMapping("/my/history")
    public ResponseEntity<PersonalHistoryResponseDto> getMyHistory() {
        return ResponseEntity.ok(workflowService.getPersonalHistory());
    }

    @PostMapping
    public ResponseEntity<DailyUpdateResponseDto> saveOrPublishDailyUpdate(
            @Valid @RequestBody DailyUpdateRequestDto request) {
        if (request.getProjectId() != null) {
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(workflowService.saveOrCreateProjectUpdate(request.getProjectId(), request));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(dailyUpdateService.saveOrPublishDailyUpdate(request));
    }

    @PostMapping(value = "/upload-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, String>> uploadReferenceImage(
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(dailyUpdateService.storeReferenceImage(file));
    }

    @PostMapping(value = "/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> uploadAttachment(
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(workflowService.storeAttachment(file));
    }

    @GetMapping("/suggestions")
    public ResponseEntity<DailyUpdateSuggestionDto> getSuggestions() {
        return ResponseEntity.ok(dailyUpdateService.getSuggestionsForToday());
    }

    @GetMapping
    public ResponseEntity<List<DailyUpdateResponseDto>> getTeamUpdates(
            @RequestParam(value = "date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(dailyUpdateService.getTeamUpdatesForDate(date));
    }

    // --- Structured Daily Update Lifecycle Endpoints ---

    @GetMapping("/{id}")
    public ResponseEntity<DailyUpdateResponseDto> getDailyUpdateDetail(@PathVariable("id") String id) {
        return ResponseEntity.ok(workflowService.getUpdateDetail(parseUuid(id, "Daily Update ID")));
    }

    @PutMapping("/{id}")
    public ResponseEntity<DailyUpdateResponseDto> updateDailyUpdate(
            @PathVariable("id") String id,
            @RequestBody DailyUpdateRequestDto request) {
        return ResponseEntity.ok(workflowService.updateExistingUpdate(parseUuid(id, "Daily Update ID"), request));
    }

    @PostMapping("/{id}/submit")
    public ResponseEntity<DailyUpdateResponseDto> submitDailyUpdate(
            @PathVariable("id") String id,
            @RequestBody(required = false) DailyUpdateRequestDto request) {
        return ResponseEntity.ok(workflowService.submitUpdate(parseUuid(id, "Daily Update ID"), request));
    }

    @PostMapping("/{id}/resubmit")
    public ResponseEntity<DailyUpdateResponseDto> resubmitDailyUpdate(
            @PathVariable("id") String id,
            @RequestBody(required = false) DailyUpdateRequestDto request) {
        return ResponseEntity.ok(workflowService.resubmitUpdate(parseUuid(id, "Daily Update ID"), request));
    }

    @PostMapping("/{id}/review")
    public ResponseEntity<DailyUpdateResponseDto> reviewDailyUpdate(
            @PathVariable("id") String id,
            @RequestBody ReviewActionRequestDto request) {
        return ResponseEntity.ok(workflowService.reviewUpdate(parseUuid(id, "Daily Update ID"), request));
    }

    @PostMapping("/{id}/clarification")
    public ResponseEntity<DailyUpdateResponseDto> requestClarification(
            @PathVariable("id") String id,
            @RequestBody ClarificationRequestDto request) {
        return ResponseEntity.ok(workflowService.requestClarification(parseUuid(id, "Daily Update ID"), request));
    }

    @PostMapping("/{id}/comments")
    public ResponseEntity<CommentDto> addComment(
            @PathVariable("id") String id,
            @RequestBody CommentRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(workflowService.addComment(parseUuid(id, "Daily Update ID"), request));
    }

    @GetMapping("/{id}/history")
    public ResponseEntity<UpdateHistoryResponseDto> getHistory(@PathVariable("id") String id) {
        return ResponseEntity.ok(workflowService.getUpdateHistory(parseUuid(id, "Daily Update ID")));
    }

    // --- Blockers Endpoints ---

    @PatchMapping("/blockers/{blockerId}")
    public ResponseEntity<BlockerDto> updateBlockerStatus(
            @PathVariable("blockerId") String blockerId,
            @RequestBody BlockerStatusUpdateRequestDto request) {
        return ResponseEntity.ok(workflowService.updateBlockerStatus(parseUuid(blockerId, "Blocker ID"), request));
    }

    @PostMapping("/blockers/{blockerId}/escalate")
    public ResponseEntity<BlockerDto> escalateBlocker(
            @PathVariable("blockerId") String blockerId,
            @RequestBody(required = false) Map<String, String> body) {
        String note = body != null ? body.get("comment") : null;
        return ResponseEntity.ok(workflowService.escalateBlocker(parseUuid(blockerId, "Blocker ID"), note));
    }

    // --- Reporting Policy Endpoints ---

    @GetMapping("/policies")
    public ResponseEntity<DailyUpdatePolicyDto> getPolicy(
            @RequestParam(value = "projectId", required = false) String projectId) {
        UUID parsedProjectId = projectId != null && !projectId.isBlank() ? parseUuid(projectId, "Project ID") : null;
        return ResponseEntity.ok(policyService.getPolicyDto(accessService.requireAuthenticatedContext(), parsedProjectId));
    }

    @PutMapping("/policies")
    public ResponseEntity<DailyUpdatePolicyDto> updatePolicy(@RequestBody DailyUpdatePolicyDto request) {
        return ResponseEntity.ok(policyService.updatePolicy(accessService.requireAuthenticatedContext(), request));
    }

    private UUID parseUuid(String raw, String field) {
        try {
            return UUID.fromString(raw.trim());
        } catch (Exception ex) {
            throw new BadRequestException("Invalid " + field + " format");
        }
    }
}
