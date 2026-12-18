package com.brick.inbox.service;

import com.brick.activity.entity.ActivityEventType;
import com.brick.activity.service.AuditLogService;
import com.brick.project.activity.service.ProjectActivityRecorder;
import com.brick.project.activity.service.ProjectActivityRecorder.RecordRequest;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ConflictException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.inbox.dto.InboxActionDto;
import com.brick.inbox.dto.InboxItemDto;
import com.brick.inbox.entity.InboxAction;
import com.brick.inbox.entity.InboxActionHistory;
import com.brick.inbox.entity.InboxItem;
import com.brick.inbox.entity.PersonalMessageRequestHistory;
import com.brick.inbox.repository.InboxActionHistoryRepository;
import com.brick.inbox.repository.InboxActionRepository;
import com.brick.inbox.repository.InboxItemRepository;
import com.brick.inbox.repository.PersonalMessageRequestHistoryRepository;
import com.brick.inbox.repository.PersonalMessageRequestRepository;
import com.brick.meeting.dto.ReviewRescheduleRequestDto;
import com.brick.meeting.entity.MeetingRescheduleRequest;
import com.brick.meeting.repository.MeetingRescheduleRequestRepository;
import com.brick.meeting.service.MeetingResponseService;
import com.brick.organization.entity.MembershipRole;
import com.brick.project.entity.DecisionStatus;
import com.brick.project.repository.ProjectDecisionRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.profile.overview.service.TaskHistoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class InboxActionService {

    private final OrganizationAccessService accessService;
    private final InboxActionRepository actionRepository;
    private final InboxActionHistoryRepository historyRepository;
    private final InboxItemRepository inboxItemRepository;
    private final TaskRepository taskRepository;
    private final ProjectDecisionRepository projectDecisionRepository;
    private final PersonalMessageRequestRepository personalRequestRepository;
    private final PersonalMessageRequestHistoryRepository personalRequestHistoryRepository;
    private final AuditLogService auditLogService;
    private final ApplicationEventPublisher eventPublisher;
    private final InboxDtoMapper mapper;
    private final InboxSseService sseService;
    private final InboxService inboxService;
    private final ObjectProvider<MeetingResponseService> meetingResponseServiceProvider;
    private final MeetingRescheduleRequestRepository meetingRescheduleRepository;
    private final TaskHistoryService taskHistoryService;
    private final ProjectActivityRecorder projectActivityRecorder;

    @Transactional(readOnly = true)
    public List<InboxActionDto> listActions(String status, String actionType, String priority, String q, String sort) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        boolean isAdmin = ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN;

        String desiredStatus = status != null && !status.isBlank() ? status.trim().toUpperCase(Locale.ROOT) : "PENDING";
        String desiredPriority = priority != null && !priority.isBlank() && !"ALL".equalsIgnoreCase(priority)
                ? priority.trim().toUpperCase(Locale.ROOT) : null;
        String needle = q != null && !q.isBlank() ? q.trim().toLowerCase(Locale.ROOT) : null;

        List<InboxAction> all = actionRepository.findAllActiveByOrganization(orgId);
        List<InboxActionDto> results = new ArrayList<>();

        for (InboxAction a : all) {
            boolean assignedToUser = a.getAssignedToUser() != null && a.getAssignedToUser().getId().equals(userId);
            if (!assignedToUser) {
                continue;
            }
            if (!"ALL".equals(desiredStatus) && !desiredStatus.equalsIgnoreCase(a.getStatus())) {
                continue;
            }
            if (actionType != null && !actionType.isBlank() && !"ALL".equalsIgnoreCase(actionType)
                    && !actionType.equalsIgnoreCase(a.getActionType())) {
                continue;
            }
            if (desiredPriority != null) {
                boolean matchesPriority = inboxItemRepository.findByInboxActionIdAndOrganizationId(a.getId(), orgId).stream()
                        .anyMatch(item -> desiredPriority.equalsIgnoreCase(item.getPriority()));
                if (!matchesPriority) {
                    continue;
                }
            }
            if (needle != null) {
                String title = a.getTitle() != null ? a.getTitle().toLowerCase(Locale.ROOT) : "";
                String desc = a.getDescription() != null ? a.getDescription().toLowerCase(Locale.ROOT) : "";
                String reqName = a.getRequestedByUser() != null && a.getRequestedByUser().getFullName() != null
                        ? a.getRequestedByUser().getFullName().toLowerCase(Locale.ROOT) : "";
                if (!title.contains(needle) && !desc.contains(needle) && !reqName.contains(needle)) {
                    continue;
                }
            }
            boolean canAct = assignedToUser || isAdmin;
            List<InboxActionHistory> history = historyRepository.findHistoryForAction(a.getId(), orgId);
            results.add(mapper.mapAction(a, history, canAct));
        }

        if ("NEWEST".equalsIgnoreCase(sort)) {
            results.sort(Comparator.comparing(InboxActionDto::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())));
        } else if ("OLDEST".equalsIgnoreCase(sort)) {
            results.sort(Comparator.comparing(InboxActionDto::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder())));
        }
        return results;
    }

    @Transactional(readOnly = true)
    public InboxActionDto getActionDetail(UUID actionId) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        InboxAction action = actionRepository.findActiveByIdAndOrg(actionId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Inbox action not found: " + actionId));
        boolean isAssigned = action.getAssignedToUser() != null && action.getAssignedToUser().getId().equals(ctx.user().getId());
        boolean isRequester = action.getRequestedByUser() != null && action.getRequestedByUser().getId().equals(ctx.user().getId());
        boolean isAdmin = ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN;

        if (!isAssigned && !isRequester && !isAdmin) {
            throw new ForbiddenException("You do not have permission to view this action.");
        }
        List<InboxActionHistory> history = historyRepository.findHistoryForAction(actionId, orgId);
        return mapper.mapAction(action, history, isAssigned || isAdmin);
    }

    @Transactional
    public InboxActionDto approve(UUID actionId, String comment) {
        return decideAction(actionId, "APPROVED", comment);
    }

    @Transactional
    public InboxActionDto reject(UUID actionId, String comment) {
        if (comment == null || comment.isBlank()) {
            throw new BadRequestException("A reason or comment is required when rejecting an action.");
        }
        return decideAction(actionId, "REJECTED", comment);
    }

    @Transactional
    public InboxActionDto requestChanges(UUID actionId, String comment) {
        if (comment == null || comment.isBlank()) {
            throw new BadRequestException("Details describing the requested changes are required.");
        }
        return decideAction(actionId, "CHANGES_REQUESTED", comment);
    }

    /**
     * Unified item-level action execution: updates authoritative InboxAction if linked,
     * moves item from NEEDS_ACTION -> UPDATES history without archiving, and preserves structuredCategory.
     */
    @Transactional
    public InboxItemDto executeItemAction(UUID inboxItemId, String rawDecision, String comment) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        InboxItem item = inboxService.requireUserOwnedItem(inboxItemId, ctx.organization().getId(), ctx.user().getId());

        String normalized = normalizeDecision(rawDecision);
        if ("VIEW".equals(normalized) || "ACK".equals(normalized) || "ACKNOWLEDGE".equals(normalized)) {
            item.setRead(true);
            item.setReadAt(Instant.now());
            if (item.getInboxAction() == null || !"PENDING".equalsIgnoreCase(item.getInboxAction().getStatus())) {
                item.setInboxSection("UPDATES");
                item.setCategory("UPDATES");
                item.setSection("REGISTER_TODAY");
            }
            inboxItemRepository.save(item);
            return inboxService.getNotificationDetail(item.getId());
        }

        if (item.getInboxAction() != null) {
            decideAction(item.getInboxAction().getId(), normalized, comment);
            return inboxService.getNotificationDetail(item.getId());
        }

        // Non-linked legacy manual NEEDS_ACTION item: preserve structuredCategory, move to UPDATES history (never auto-archive)
        if (!"NEEDS_ACTION".equalsIgnoreCase(mapper.resolveInboxSection(item))) {
            throw new ConflictException("This inbox item has already been resolved and no longer requires action.");
        }
        item.setRead(true);
        item.setReadAt(Instant.now());
        item.setInboxSection("UPDATES");
        item.setCategory("UPDATES");
        item.setSection("REGISTER_TODAY");
        item.setSubtitle("Resolved (" + normalized + ")");
        inboxItemRepository.save(item);
        sseService.notifyUser(ctx.organization().getId(), ctx.user().getId(), "inbox-updated",
                Map.of("itemId", item.getId().toString(), "action", normalized));
        return inboxService.getNotificationDetail(item.getId());
    }

    @Transactional
    public InboxActionDto decideAction(UUID actionId, String targetStatus, String comment) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();

        // 1. Acquire row-level lock + validate PENDING state atomically
        InboxAction action = actionRepository.findByIdAndOrgForUpdate(actionId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Inbox action not found: " + actionId));

        if (!"PENDING".equalsIgnoreCase(action.getStatus())) {
            throw new ConflictException("Action has already been resolved with status: " + action.getStatus());
        }

        // 2. Validate authorization (only assigned recipient or org OWNER/ADMIN)
        boolean isAssigned = action.getAssignedToUser() != null && action.getAssignedToUser().getId().equals(ctx.user().getId());
        boolean isAdmin = ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN;
        if (!isAssigned && !isAdmin) {
            throw new ForbiddenException("Only the assigned recipient or workspace administrator can act on this request.");
        }

        String previousStatus = action.getStatus();
        Instant now = Instant.now();

        // 3. Update underlying business record atomically inside the same transaction
        updateUnderlyingBusinessEntity(action, orgId, targetStatus, ctx.user(), comment);

        // 4. Update InboxAction status & metadata
        action.setStatus(targetStatus);
        action.setCompletedAt(now);
        action.setCompletedByUser(ctx.user());
        action.setDecisionComment(comment);
        action = actionRepository.save(action);

        // 5. Insert immutable InboxActionHistory row
        InboxActionHistory historyRow = InboxActionHistory.builder()
                .organization(ctx.organization())
                .inboxAction(action)
                .actorUser(ctx.user())
                .actionName(targetStatus)
                .previousStatus(previousStatus)
                .newStatus(targetStatus)
                .comment(comment)
                .build();
        historyRepository.save(historyRow);

        // 6. Move linked InboxItem(s) from NEEDS_ACTION -> UPDATES history without archiving & preserve structuredCategory
        List<InboxItem> linkedItems = inboxItemRepository.findByInboxActionIdAndOrganizationId(action.getId(), orgId);
        for (InboxItem item : linkedItems) {
            item.setRead(true);
            item.setReadAt(now);
            item.setArchived(false);
            item.setInboxSection("UPDATES");
            item.setCategory("UPDATES");
            item.setSection("REGISTER_TODAY");
            item.setSubtitle(buildDecisionSubtitle(targetStatus, ctx.user().getFullName()));
        }
        if (!linkedItems.isEmpty()) {
            inboxItemRepository.saveAll(linkedItems);
        }

        // 7. Record audit log entry
        auditLogService.record(
                ctx.organization(),
                ctx.user(),
                ctx.role(),
                "INBOX_ACTION_" + targetStatus,
                "INBOX_ACTION",
                action.getId(),
                Map.of("status", previousStatus),
                Map.of("status", targetStatus, "comment", comment != null ? comment : ""),
                comment
        );

        // 8. Notify requester AFTER COMMIT
        UUID requesterId = action.getRequestedByUser() != null ? action.getRequestedByUser().getId() : null;
        eventPublisher.publishEvent(new InboxActionCompletedEvent(
                UUID.randomUUID(),
                orgId,
                action.getId(),
                ctx.user().getId(),
                ctx.user().getFullName(),
                requesterId,
                targetStatus,
                action.getTitle(),
                comment,
                action.getRelatedEntityType(),
                action.getRelatedEntityId()
        ));

        sseService.notifyUser(orgId, ctx.user().getId(), "inbox-action-completed",
                Map.of("actionId", action.getId().toString(), "status", targetStatus));

        List<InboxActionHistory> fullHistory = historyRepository.findHistoryForAction(action.getId(), orgId);
        return mapper.mapAction(action, fullHistory, false);
    }

    @Transactional
    public void cancelPendingActionsForEntity(UUID orgId, String entityType, UUID entityId, String reason) {
        if (orgId == null || entityType == null || entityId == null) {
            return;
        }
        List<InboxAction> pending = actionRepository
                .findByOrganizationIdAndRelatedEntityTypeAndRelatedEntityIdAndStatusAndDeletedAtIsNull(
                        orgId, entityType.toUpperCase(Locale.ROOT), entityId, "PENDING");
        Instant now = Instant.now();
        for (InboxAction action : pending) {
            action.setStatus("CANCELLED");
            action.setCompletedAt(now);
            action.setDecisionComment(reason);
            actionRepository.save(action);

            historyRepository.save(InboxActionHistory.builder()
                    .organization(action.getOrganization())
                    .inboxAction(action)
                    .actionName("CANCELLED")
                    .previousStatus("PENDING")
                    .newStatus("CANCELLED")
                    .comment(reason)
                    .build());

            List<InboxItem> linkedItems = inboxItemRepository.findByInboxActionIdAndOrganizationId(action.getId(), orgId);
            for (InboxItem item : linkedItems) {
                item.setInboxSection("UPDATES");
                item.setCategory("UPDATES");
                item.setSection("REGISTER_TODAY");
                item.setSubtitle("Request withdrawn / cancelled");
            }
            if (!linkedItems.isEmpty()) {
                inboxItemRepository.saveAll(linkedItems);
            }
            if (action.getAssignedToUser() != null) {
                sseService.notifyUser(orgId, action.getAssignedToUser().getId(), "inbox-updated",
                        Map.of("actionId", action.getId().toString(), "status", "CANCELLED"));
            }
        }
    }

    private void updateUnderlyingBusinessEntity(
            InboxAction action, UUID orgId, String targetStatus, com.brick.user.entity.User actor, String comment) {
        if (action.getRelatedEntityType() == null || action.getRelatedEntityId() == null) {
            return;
        }
        String entityType = action.getRelatedEntityType().toUpperCase(Locale.ROOT);
        UUID entityId = action.getRelatedEntityId();

        if ("PERSONAL_CONVERSATION".equals(entityType)) {
            personalRequestRepository.findByInboxActionIdAndOrganizationId(action.getId(), orgId)
                    .flatMap(r -> personalRequestRepository.findByIdAndOrgForUpdate(r.getId(), orgId))
                    .ifPresent(pReq -> {
                        String prev = pReq.getStatus();
                        String mapped = switch (targetStatus) {
                            case "APPROVED" -> "COMPLETED";
                            case "REJECTED" -> "REJECTED";
                            case "CHANGES_REQUESTED" -> "CHANGES_REQUESTED";
                            default -> targetStatus;
                        };
                        if ("COMPLETED".equals(prev) || "REJECTED".equals(prev) || "CANCELLED".equals(prev)) {
                            throw new ConflictException("Linked personal request has already reached terminal status: " + prev);
                        }
                        pReq.setStatus(mapped);
                        if ("COMPLETED".equals(mapped) || "REJECTED".equals(mapped)) {
                            pReq.setCompletedAt(Instant.now());
                            pReq.setCompletedByUser(actor);
                        } else {
                            pReq.setCompletedAt(null);
                            pReq.setCompletedByUser(null);
                        }
                        personalRequestRepository.save(pReq);
                        personalRequestHistoryRepository.save(PersonalMessageRequestHistory.builder()
                                .organization(action.getOrganization())
                                .request(pReq)
                                .actorUser(actor)
                                .previousStatus(prev)
                                .newStatus(mapped)
                                .comment(comment)
                                .build());
                    });
            return;
        }

        if ("MEETING".equals(entityType)) {
            meetingResponseServiceProvider.getObject()
                    .syncParticipantDecisionFromInboxAction(orgId, entityId, actor, targetStatus, comment);
            return;
        }
        if ("MEETING_RESCHEDULE".equals(entityType)) {
            MeetingRescheduleRequest rr = meetingRescheduleRepository.findById(entityId)
                    .filter(req -> Objects.equals(req.getOrganization().getId(), orgId))
                    .orElse(null);
            if (rr != null) {
                meetingResponseServiceProvider.getObject().reviewRescheduleRequest(
                        rr.getMeeting().getId(),
                        rr.getId(),
                        ReviewRescheduleRequestDto.builder()
                                .decision("APPROVED".equals(targetStatus) ? "APPROVE" : "DECLINE")
                                .reviewNote(comment)
                                .requireReconfirmation(true)
                                .build());
            }
            return;
        }

        if ("TASK".equals(entityType)) {
            taskRepository.findById(entityId)
                    .filter(task -> task.getOrganization().getId().equals(orgId))
                    .ifPresent(task -> {
                TaskStatus prev = task.getStatus();
                if ("APPROVED".equals(targetStatus)) {
                    task.setStatus(TaskStatus.COMPLETED);
                    task.setCompletedAt(Instant.now());
                } else {
                    task.setStatus(TaskStatus.IN_PROGRESS);
                }
                taskRepository.save(task);
                taskHistoryService.recordStatusTransition(task, prev, task.getStatus(), actor,
                        "Review decision: " + targetStatus);
            });
        } else if ("PROJECT_DECISION".equals(entityType)) {
            projectDecisionRepository.findById(entityId)
                    .filter(d -> d.getOrganization().getId().equals(orgId))
                    .ifPresent(decision -> {
                        if ("APPROVED".equals(targetStatus)) {
                            decision.setStatus(DecisionStatus.APPROVED);
                            decision.setDecidedAt(Instant.now());
                            decision.setIndicatorColor("green");
                        } else if ("REJECTED".equals(targetStatus)) {
                            decision.setStatus(DecisionStatus.REJECTED);
                            decision.setDecidedAt(Instant.now());
                            decision.setIndicatorColor("red");
                        } else {
                            decision.setStatus(DecisionStatus.IN_REVIEW);
                            decision.setIndicatorColor("amber");
                        }
                        projectDecisionRepository.save(decision);
                        ActivityEventType evType = "APPROVED".equals(targetStatus)
                                ? ActivityEventType.APPROVAL_GRANTED
                                : ("REJECTED".equals(targetStatus) ? ActivityEventType.APPROVAL_REJECTED : ActivityEventType.DECISION_RECORDED);
                        projectActivityRecorder.record(RecordRequest.builder()
                                .organization(decision.getOrganization())
                                .project(decision.getProject())
                                .actor(actor)
                                .eventType(evType)
                                .category("APPROVAL")
                                .categoryKey("decisions")
                                .entityType("DECISION")
                                .entityId(decision.getId())
                                .title("APPROVED".equals(targetStatus) ? "Decision approved"
                                        : ("REJECTED".equals(targetStatus) ? "Decision rejected" : "Decision updated"))
                                .description(decision.getTitle())
                                .actionText("reviewed decision")
                                .targetTitle(decision.getTitle())
                                .subMeta(decision.getProject().getName() + " / Decisions")
                                .badgeType("APPROVAL")
                                .dotColor("APPROVED".equals(targetStatus) ? "lime" : "amber")
                                .statusTo(decision.getStatus().name())
                                .newValue(Map.of("Decision Status", decision.getStatus().name()))
                                .importantOverride("APPROVED".equals(targetStatus) || "REJECTED".equals(targetStatus))
                                .actionType("decision")
                                .actionTargetId(decision.getId().toString())
                                .actionLabel("View decision")
                                .build());
                    });
        }
    }

    private String normalizeDecision(String raw) {
        if (raw == null || raw.isBlank()) {
            return "APPROVED";
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "APPROVE", "APPROVED", "COMPLETE", "ACCEPT" -> "APPROVED";
            case "REJECT", "REJECTED", "DECLINE" -> "REJECTED";
            case "REQUEST_CHANGES", "CHANGES_REQUESTED", "REVISE" -> "CHANGES_REQUESTED";
            case "VIEW", "ACK", "ACKNOWLEDGE" -> "VIEW";
            default -> throw new BadRequestException("Unsupported action decision: " + raw);
        };
    }

    private String buildDecisionSubtitle(String status, String actorName) {
        String label = switch (status) {
            case "APPROVED" -> "Approved";
            case "REJECTED" -> "Rejected";
            case "CHANGES_REQUESTED" -> "Changes requested";
            default -> status;
        };
        return label + (actorName != null ? " by " + actorName : "");
    }
}
