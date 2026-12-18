package com.brick.inbox.controller;

import com.brick.common.exception.ForbiddenException;
import com.brick.inbox.dto.*;
import com.brick.inbox.service.*;
import com.brick.organization.entity.MembershipRole;
import com.brick.security.OrganizationAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/inbox")
@RequiredArgsConstructor
public class InboxController {

    private final OrganizationAccessService accessService;
    private final InboxService inboxService;
    private final InboxActionService actionService;
    private final InboxControlService controlService;
    private final InboxSseService sseService;
    private final DeadlineReminderService deadlineReminderService;

    @GetMapping("/deadlines")
    public ResponseEntity<DeadlinesOverviewDto> getDeadlinesOverview(
            @RequestParam(name = "entityType", defaultValue = "ALL") String entityType,
            @RequestParam(name = "departmentId", required = false) UUID departmentId,
            @RequestParam(name = "teamId", required = false) UUID teamId,
            @RequestParam(name = "assigneeId", required = false) UUID assigneeId,
            @RequestParam(name = "priority", defaultValue = "ALL") String priority,
            @RequestParam(name = "startDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(name = "endDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(name = "statusGroup", defaultValue = "ALL") String statusGroup) {
        return ResponseEntity.ok(deadlineReminderService.getDeadlinesOverview(
                entityType, departmentId, teamId, assigneeId, priority, startDate, endDate, statusGroup));
    }

    @PostMapping("/deadlines/process")
    public ResponseEntity<Map<String, Object>> processDueRemindersNow() {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        if (ctx.role() != MembershipRole.OWNER && ctx.role() != MembershipRole.ADMIN) {
            throw new ForbiddenException("Only organization Owners or Admins can manually process due reminders");
        }
        int processed = deadlineReminderService.processDueReminders(ctx.organization().getId());
        return ResponseEntity.ok(Map.of("dispatchedCount", processed));
    }

    @GetMapping
    public ResponseEntity<InboxResponseDto> getInbox(
            @RequestParam(name = "tab", defaultValue = "ALL") String tab,
            @RequestParam(name = "filter", defaultValue = "ALL") String filter,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "priority", required = false) String priority,
            @RequestParam(name = "sort", defaultValue = "newest") String sort,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "25") int size,
            @RequestParam(name = "activeItemId", required = false) UUID activeItemId) {
        return ResponseEntity.ok(inboxService.getInbox(tab, filter, q, category, priority, sort, page, size, activeItemId));
    }

    @GetMapping("/summary")
    public ResponseEntity<InboxCountsDto> getSummary() {
        return ResponseEntity.ok(inboxService.getSummaryCounts());
    }

    @GetMapping("/notifications")
    public ResponseEntity<InboxResponseDto> getNotifications(
            @RequestParam(name = "tab", defaultValue = "ALL") String tab,
            @RequestParam(name = "filter", defaultValue = "ALL") String filter,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "priority", required = false) String priority,
            @RequestParam(name = "sort", defaultValue = "newest") String sort,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "25") int size,
            @RequestParam(name = "activeItemId", required = false) UUID activeItemId) {
        return ResponseEntity.ok(inboxService.getInbox(tab, filter, q, category, priority, sort, page, size, activeItemId));
    }

    @GetMapping("/search")
    public ResponseEntity<InboxResponseDto> searchNotifications(
            @RequestParam(name = "q", defaultValue = "") String q,
            @RequestParam(name = "tab", defaultValue = "ALL") String tab,
            @RequestParam(name = "filter", defaultValue = "ALL") String filter,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "priority", required = false) String priority,
            @RequestParam(name = "sort", defaultValue = "newest") String sort,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "25") int size) {
        return ResponseEntity.ok(inboxService.getInbox(tab, filter, q, category, priority, sort, page, size, null));
    }

    @GetMapping("/notifications/{id}")
    public ResponseEntity<InboxItemDto> getNotificationDetail(@PathVariable UUID id) {
        return ResponseEntity.ok(inboxService.getNotificationDetail(id));
    }

    @PostMapping
    public ResponseEntity<InboxItemDto> createInboxItem(@RequestBody CreateInboxItemRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(inboxService.createInboxItem(request));
    }

    @PutMapping("/{id}/read")
    public ResponseEntity<InboxItemDto> markReadPut(@PathVariable UUID id) {
        return ResponseEntity.ok(inboxService.markAsRead(id));
    }

    @PatchMapping("/notifications/{id}/read")
    public ResponseEntity<InboxItemDto> markRead(@PathVariable UUID id) {
        return ResponseEntity.ok(inboxService.markAsRead(id));
    }

    @PatchMapping("/notifications/{id}/unread")
    public ResponseEntity<InboxItemDto> markUnread(@PathVariable UUID id) {
        return ResponseEntity.ok(inboxService.markAsUnread(id));
    }

    @PostMapping("/mark-all-read")
    public ResponseEntity<Map<String, Object>> markAllReadPost(
            @RequestParam(name = "tab", defaultValue = "ALL") String tab,
            @RequestParam(name = "filter", defaultValue = "ALL") String filter,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "priority", required = false) String priority) {
        int updated = inboxService.markAllAsRead(tab, filter, q, category, priority);
        return ResponseEntity.ok(Map.of(
                "updatedCount", updated,
                "message", updated + " notifications marked as read"
        ));
    }

    @PatchMapping("/notifications/read-all")
    public ResponseEntity<Map<String, Object>> markAllRead(
            @RequestParam(name = "tab", defaultValue = "ALL") String tab,
            @RequestParam(name = "filter", defaultValue = "ALL") String filter,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "priority", required = false) String priority) {
        return markAllReadPost(tab, filter, q, category, priority);
    }

    @PutMapping("/{id}/archive")
    public ResponseEntity<InboxItemDto> toggleArchive(@PathVariable UUID id) {
        return ResponseEntity.ok(inboxService.toggleArchive(id));
    }

    @PatchMapping("/notifications/{id}/archive")
    public ResponseEntity<InboxItemDto> archiveNotification(@PathVariable UUID id) {
        return ResponseEntity.ok(inboxService.setArchived(id, true));
    }

    @PatchMapping("/notifications/{id}/restore")
    public ResponseEntity<InboxItemDto> restoreNotification(@PathVariable UUID id) {
        return ResponseEntity.ok(inboxService.setArchived(id, false));
    }

    @PostMapping("/notifications/archive-read")
    public ResponseEntity<Map<String, Object>> archiveAllRead() {
        int archived = inboxService.archiveAllRead();
        return ResponseEntity.ok(Map.of(
                "updatedCount", archived,
                "message", archived + " read notifications archived"
        ));
    }

    @PutMapping("/{id}/snooze")
    public ResponseEntity<InboxItemDto> toggleOrSnoozePut(
            @PathVariable UUID id,
            @RequestBody(required = false) InboxSnoozeRequestDto request) {
        return ResponseEntity.ok(controlService.snoozeNotification(id, request));
    }

    @PostMapping("/notifications/{id}/snooze")
    public ResponseEntity<InboxItemDto> snoozeNotification(
            @PathVariable UUID id,
            @RequestBody(required = false) InboxSnoozeRequestDto request) {
        return ResponseEntity.ok(controlService.snoozeNotification(id, request));
    }

    @DeleteMapping("/notifications/{id}/snooze")
    public ResponseEntity<InboxItemDto> unsnoozeNotification(@PathVariable UUID id) {
        return ResponseEntity.ok(controlService.unsnoozeNotification(id));
    }

    @PutMapping("/{id}/mute")
    public ResponseEntity<InboxItemDto> toggleMute(@PathVariable UUID id) {
        return ResponseEntity.ok(controlService.toggleItemMute(id));
    }

    @PostMapping("/threads/{threadId}/mute")
    public ResponseEntity<InboxMuteDto> muteThread(
            @PathVariable UUID threadId,
            @RequestBody(required = false) InboxMuteRequestDto request) {
        return ResponseEntity.ok(controlService.muteThread(threadId, request));
    }

    @DeleteMapping("/threads/{threadId}/mute")
    public ResponseEntity<Void> unmuteThread(@PathVariable UUID threadId) {
        controlService.unmuteThread(threadId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/follows")
    public ResponseEntity<List<InboxFollowDto>> listFollows() {
        return ResponseEntity.ok(controlService.listFollows());
    }

    @GetMapping("/follows/{entityType}/{entityId}")
    public ResponseEntity<Map<String, Boolean>> isFollowing(
            @PathVariable String entityType,
            @PathVariable UUID entityId) {
        return ResponseEntity.ok(Map.of("following", controlService.isFollowing(entityType, entityId)));
    }

    @PostMapping("/follows")
    public ResponseEntity<InboxFollowDto> followEntity(@RequestBody InboxFollowRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(controlService.followEntity(request));
    }

    @DeleteMapping("/follows/{entityType}/{entityId}")
    public ResponseEntity<Void> unfollowEntity(
            @PathVariable String entityType,
            @PathVariable UUID entityId) {
        controlService.unfollowEntity(entityType, entityId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/actions")
    public ResponseEntity<List<InboxActionDto>> listActions(
            @RequestParam(name = "status", defaultValue = "PENDING") String status,
            @RequestParam(name = "actionType", required = false) String actionType,
            @RequestParam(name = "priority", required = false) String priority,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "sort", defaultValue = "due") String sort) {
        return ResponseEntity.ok(actionService.listActions(status, actionType, priority, q, sort));
    }

    @GetMapping("/actions/{id}")
    public ResponseEntity<InboxActionDto> getActionDetail(@PathVariable UUID id) {
        return ResponseEntity.ok(actionService.getActionDetail(id));
    }

    @PostMapping("/actions/{id}/approve")
    public ResponseEntity<InboxActionDto> approveAction(
            @PathVariable UUID id,
            @RequestBody(required = false) InboxActionDecisionRequestDto body) {
        return ResponseEntity.ok(actionService.approve(id, body != null ? body.getComment() : null));
    }

    @PostMapping("/actions/{id}/reject")
    public ResponseEntity<InboxActionDto> rejectAction(
            @PathVariable UUID id,
            @RequestBody(required = false) InboxActionDecisionRequestDto body) {
        return ResponseEntity.ok(actionService.reject(id, body != null ? body.getComment() : null));
    }

    @PostMapping("/actions/{id}/request-changes")
    public ResponseEntity<InboxActionDto> requestChangesAction(
            @PathVariable UUID id,
            @RequestBody(required = false) InboxActionDecisionRequestDto body) {
        return ResponseEntity.ok(actionService.requestChanges(id, body != null ? body.getComment() : null));
    }

    @PostMapping("/{id}/action")
    public ResponseEntity<InboxItemDto> executeItemAction(
            @PathVariable UUID id,
            @RequestBody(required = false) InboxActionDecisionRequestDto body) {
        String action = body != null && body.getAction() != null ? body.getAction() : "APPROVED";
        String comment = body != null ? body.getComment() : null;
        return ResponseEntity.ok(actionService.executeItemAction(id, action, comment));
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream() {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        return sseService.subscribe(ctx.organization().getId(), ctx.user().getId());
    }
}
