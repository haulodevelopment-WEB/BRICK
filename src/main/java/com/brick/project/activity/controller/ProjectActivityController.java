package com.brick.project.activity.controller;

import com.brick.common.exception.BadRequestException;
import com.brick.project.activity.dto.ProjectActivityJournalDto.*;
import com.brick.project.activity.service.ProjectActivityService;
import com.brick.project.activity.service.ProjectActivityService.FeedFilterQuery;
import com.brick.project.dto.ProjectItemDto;
import com.brick.project.service.ProjectService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/projects/{projectId}")
@RequiredArgsConstructor
public class ProjectActivityController {

    private final ProjectActivityService projectActivityService;
    private final ProjectService projectService;

    @GetMapping("/activities")
    public ResponseEntity<ProjectActivityFeedResponseDto> getActivities(
            @PathVariable("projectId") String projectId,
            @RequestParam(value = "tab", required = false, defaultValue = "ALL") String tab,
            @RequestParam(value = "q", required = false) String q,
            @RequestParam(value = "dateRange", required = false) String dateRange,
            @RequestParam(value = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(value = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(value = "actorUserId", required = false) UUID actorUserId,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "activityType", required = false) String activityType,
            @RequestParam(value = "importance", required = false) String importance,
            @RequestParam(value = "targetType", required = false) String targetType,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "sort", required = false, defaultValue = "LATEST") String sort,
            @RequestParam(value = "cursor", required = false) String cursor,
            @RequestParam(value = "size", required = false, defaultValue = "30") int size
    ) {
        return ResponseEntity.ok(projectActivityService.getActivitiesFeed(
                parseUuid(projectId, "Project ID"),
                new FeedFilterQuery(tab, q, dateRange, from, to, actorUserId, category, activityType,
                        importance, targetType, status, sort, cursor, size)));
    }

    @GetMapping("/activities/important")
    public ResponseEntity<ProjectActivityFeedResponseDto> getImportantActivities(
            @PathVariable("projectId") String projectId,
            @RequestParam(value = "q", required = false) String q,
            @RequestParam(value = "dateRange", required = false) String dateRange,
            @RequestParam(value = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(value = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(value = "sort", required = false, defaultValue = "LATEST") String sort,
            @RequestParam(value = "cursor", required = false) String cursor,
            @RequestParam(value = "size", required = false, defaultValue = "30") int size
    ) {
        return ResponseEntity.ok(projectActivityService.getActivitiesFeed(
                parseUuid(projectId, "Project ID"),
                new FeedFilterQuery("IMPORTANT", q, dateRange, from, to, null, null, null, null, null, null, sort, cursor, size)));
    }

    @GetMapping("/activities/mentions")
    public ResponseEntity<ProjectActivityFeedResponseDto> getMentionActivities(
            @PathVariable("projectId") String projectId,
            @RequestParam(value = "q", required = false) String q,
            @RequestParam(value = "dateRange", required = false) String dateRange,
            @RequestParam(value = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(value = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(value = "sort", required = false, defaultValue = "LATEST") String sort,
            @RequestParam(value = "cursor", required = false) String cursor,
            @RequestParam(value = "size", required = false, defaultValue = "30") int size
    ) {
        return ResponseEntity.ok(projectActivityService.getActivitiesFeed(
                parseUuid(projectId, "Project ID"),
                new FeedFilterQuery("MENTIONS", q, dateRange, from, to, null, null, null, null, null, null, sort, cursor, size)));
    }

    @GetMapping("/activities/summary")
    public ResponseEntity<LastVisitSummaryDto> getLastVisitSummary(@PathVariable("projectId") String projectId) {
        return ResponseEntity.ok(projectActivityService.getLastVisitSummary(parseUuid(projectId, "Project ID")));
    }

    @GetMapping("/activities/filters")
    public ResponseEntity<ActivityFilterOptionsDto> getFilterOptions(@PathVariable("projectId") String projectId) {
        return ResponseEntity.ok(projectActivityService.getFilterOptions(parseUuid(projectId, "Project ID")));
    }

    @GetMapping("/activities/{activityId}")
    public ResponseEntity<ActivityDetailResponseDto> getActivityDetail(
            @PathVariable("projectId") String projectId,
            @PathVariable("activityId") String activityId) {
        return ResponseEntity.ok(projectActivityService.getActivityDetail(
                parseUuid(projectId, "Project ID"),
                parseUuid(activityId, "Activity ID")));
    }

    @PostMapping("/activities/{activityId}/comments")
    public ResponseEntity<ActivityCommentDto> addComment(
            @PathVariable("projectId") String projectId,
            @PathVariable("activityId") String activityId,
            @RequestBody AddActivityCommentRequestDto req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(projectActivityService.addActivityComment(
                parseUuid(projectId, "Project ID"),
                parseUuid(activityId, "Activity ID"),
                req));
    }

    @PutMapping("/activities/{activityId}/importance")
    public ResponseEntity<ActivityJournalItemDto> updateImportance(
            @PathVariable("projectId") String projectId,
            @PathVariable("activityId") String activityId,
            @RequestBody(required = false) UpdateImportanceRequestDto req) {
        return ResponseEntity.ok(projectActivityService.updateImportance(
                parseUuid(projectId, "Project ID"),
                parseUuid(activityId, "Activity ID"),
                req));
    }

    @PutMapping("/activities/read-cursor")
    public ResponseEntity<LastVisitSummaryDto> updateReadCursor(
            @PathVariable("projectId") String projectId,
            @RequestBody(required = false) UpdateReadCursorRequestDto req) {
        return ResponseEntity.ok(projectActivityService.updateReadCursor(
                parseUuid(projectId, "Project ID"), req));
    }

    @GetMapping("/activities/export")
    public ResponseEntity<byte[]> exportActivities(
            @PathVariable("projectId") String projectId,
            @RequestParam(value = "format", defaultValue = "csv") String format,
            @RequestParam(value = "tab", required = false, defaultValue = "ALL") String tab,
            @RequestParam(value = "q", required = false) String q,
            @RequestParam(value = "dateRange", required = false) String dateRange,
            @RequestParam(value = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(value = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(value = "actorUserId", required = false) UUID actorUserId,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "sort", required = false, defaultValue = "LATEST") String sort
    ) {
        UUID pid = parseUuid(projectId, "Project ID");
        byte[] bytes = projectActivityService.exportActivities(
                pid,
                new FeedFilterQuery(tab, q, dateRange, from, to, actorUserId, category, null, null, null, null, sort, null, 500),
                format);
        boolean isPdf = "pdf".equalsIgnoreCase(format);
        String ext = isPdf ? "pdf" : "csv";
        String mediaType = isPdf ? "application/pdf" : "text/csv; charset=UTF-8";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"project-activity-" + pid.toString().substring(0, 8) + "." + ext + "\"")
                .contentType(MediaType.parseMediaType(mediaType))
                .body(bytes);
    }

    @PatchMapping("/deadline")
    public ResponseEntity<ProjectItemDto> updateProjectDeadline(
            @PathVariable("projectId") String projectId,
            @RequestBody UpdateProjectDeadlineRequestDto req) {
        return ResponseEntity.ok(projectService.updateProjectDeadline(
                parseUuid(projectId, "Project ID"), req != null ? req.getDueDate() : null, req != null ? req.getReason() : null));
    }

    private UUID parseUuid(String raw, String fieldLabel) {
        try {
            return UUID.fromString(raw.trim());
        } catch (Exception e) {
            throw new BadRequestException("Invalid " + fieldLabel + ": " + raw);
        }
    }
}
