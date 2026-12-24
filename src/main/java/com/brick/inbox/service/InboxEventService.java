package com.brick.inbox.service;

import com.brick.inbox.entity.*;
import com.brick.inbox.repository.*;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.project.entity.Project;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.user.entity.User;
import com.brick.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class InboxEventService {

    private final OrganizationRepository organizationRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final InboxItemRepository inboxItemRepository;
    private final InboxActionRepository inboxActionRepository;
    private final InboxActionHistoryRepository inboxActionHistoryRepository;
    private final InboxMuteRepository inboxMuteRepository;
    private final InboxFollowRepository inboxFollowRepository;
    private final InboxPreferenceRepository inboxPreferenceRepository;
    private final OrganizationAccessService accessService;
    private final InboxDtoMapper mapper;
    private final InboxSseService sseService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onInboxNotificationEvent(InboxNotificationEvent event) {
        if (event == null || event.organizationId() == null || event.title() == null || event.title().isBlank()) {
            return;
        }
        Optional<Organization> orgOpt = organizationRepository.findById(event.organizationId());
        if (orgOpt.isEmpty()) {
            return;
        }
        Organization org = orgOpt.get();
        if ("PERSONAL".equalsIgnoreCase(org.getAccountType()) && isSuppressedForPersonal(event)) {
            log.debug("Suppressed collaborative notification '{}' for PERSONAL workspace {}", event.notificationType(), org.getId());
            return;
        }
        User actor = event.actorUserId() != null ? userRepository.findById(event.actorUserId()).orElse(null) : null;
        Project project = event.projectId() != null ? projectRepository.findByIdAndOrganizationId(event.projectId(), org.getId()).orElse(null) : null;

        Set<UUID> targets = resolveRecipients(org, project, event);
        if (targets.isEmpty()) {
            return;
        }

        UUID eventId = event.eventId() != null ? event.eventId() : UUID.randomUUID();
        String notificationType = nonBlankOrDefault(event.notificationType(), "UPDATE").toUpperCase(Locale.ROOT);
        String structuredCategory = nonBlankOrDefault(event.structuredCategory(), "SYSTEM").toUpperCase(Locale.ROOT);
        String inboxSection = nonBlankOrDefault(event.inboxSection(), "UPDATES").toUpperCase(Locale.ROOT);
        String itemType = nonBlankOrDefault(event.itemType(), "UPDATE").toUpperCase(Locale.ROOT);
        String priority = nonBlankOrDefault(event.priority(), "NORMAL").toUpperCase(Locale.ROOT);
        UUID threadId = event.threadId() != null
                ? event.threadId()
                : (event.entityId() != null ? event.entityId() : (project != null ? project.getId() : eventId));
        String actorName = actor != null && actor.getFullName() != null
                ? actor.getFullName()
                : nonBlankOrDefault(event.actorName(), "Workspace Member");
        String actorInitials = mapper.computeInitials(actorName);
        Instant now = Instant.now();

        for (UUID recipientId : targets) {
            if (recipientId == null) continue;
            // Verify user still active in organization
            Optional<OrganizationMembership> memberOpt = membershipRepository.findByOrganizationIdAndUserId(org.getId(), recipientId);
            if (memberOpt.isEmpty() || memberOpt.get().getStatus() != MembershipStatus.ACTIVE) {
                continue;
            }
            Optional<User> recipientOpt = userRepository.findById(recipientId);
            if (recipientOpt.isEmpty()) continue;
            User recipient = recipientOpt.get();

            // Deduplication check
            if (inboxItemRepository.existsByOrganizationIdAndUserIdAndEventIdAndNotificationType(
                    org.getId(), recipientId, eventId, notificationType)) {
                continue;
            }

            // Thread mute suppression (SYSTEM alerts are mandatory and never suppressed)
            boolean isMandatorySystem = "SYSTEM".equalsIgnoreCase(structuredCategory);
            if (!isMandatorySystem && isThreadMuted(org.getId(), recipientId, threadId, now)) {
                continue;
            }

            // Notification preference check
            if (!isAllowedByPreferences(org.getId(), recipientId, structuredCategory, notificationType)) {
                continue;
            }

            boolean isFollower = event.entityType() != null && event.entityId() != null
                    && inboxFollowRepository.findByOrganizationIdAndUserIdAndEntityTypeAndEntityId(
                            org.getId(), recipientId, event.entityType().toUpperCase(Locale.ROOT), event.entityId()).isPresent();

            // Save InboxItem first so PostgreSQL FK inbox_actions_inbox_item_id_fkey is satisfied
            InboxItem item = InboxItem.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .user(recipient)
                    .eventId(eventId)
                    .notificationType(notificationType)
                    .structuredCategory(structuredCategory)
                    .inboxSection(inboxSection)
                    .section("NEEDS_ACTION".equalsIgnoreCase(inboxSection) ? "ATTENTION_QUEUE" : "REGISTER_TODAY")
                    .category(inboxSection)
                    .filterType("MENTION".equalsIgnoreCase(itemType) ? "MENTIONS" : (isFollower ? "FOLLOWING" : "ALL"))
                    .itemType(itemType)
                    .priority(priority)
                    .actorUser(actor)
                    .entityType(event.entityType())
                    .entityId(event.entityId())
                    .threadId(threadId)
                    .inboxAction(null)
                    .title(truncate(event.title(), 255))
                    .subtitle(truncate(event.subtitle(), 255))
                    .quote(event.quote())
                    .description(event.description())
                    .projectTitle(truncate(event.projectTitle() != null ? event.projectTitle() : (project != null ? project.getName() : null), 255))
                    .project(project)
                    .requesterName(truncate(actorName, 100))
                    .requesterInitials(actorInitials)
                    .supportingDocTitle(truncate(event.supportingDocTitle(), 255))
                    .supportingDocId(event.supportingDocId())
                    .dueDateStr(truncate(event.dueDateStr(), 50))
                    .actionLabel(nonBlankOrDefault(event.actionLabel(), "NEEDS_ACTION".equalsIgnoreCase(inboxSection) ? "Take Action" : "View"))
                    .actionUrl(truncate(event.actionUrl(), 255))
                    .isRead(false)
                    .isArchived(false)
                    .isSnoozed(false)
                    .isMuted(false)
                    .sortOrder("NEEDS_ACTION".equalsIgnoreCase(inboxSection) ? 0 : 10)
                    .build();

            item = inboxItemRepository.saveAndFlush(item);

            if (event.createAction() && "NEEDS_ACTION".equalsIgnoreCase(inboxSection)) {
                InboxAction action = InboxAction.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .inboxItemId(item.getId())
                        .actionType(nonBlankOrDefault(event.actionType(), "REVIEW").toUpperCase(Locale.ROOT))
                        .status("PENDING")
                        .title(truncate(event.title(), 255))
                        .description(event.description())
                        .assignedToUser(recipient)
                        .requestedByUser(actor)
                        .relatedEntityType(event.entityType())
                        .relatedEntityId(event.entityId())
                        .dueAt(event.dueAt())
                        .build();
                action = inboxActionRepository.saveAndFlush(action);

                inboxActionHistoryRepository.save(InboxActionHistory.builder()
                        .organization(org)
                        .inboxAction(action)
                        .actorUser(actor)
                        .actionName("CREATED")
                        .previousStatus(null)
                        .newStatus("PENDING")
                        .comment("Action assigned via " + notificationType)
                        .build());

                item.setInboxAction(action);
                item = inboxItemRepository.saveAndFlush(item);
            }

            sseService.notifyUser(org.getId(), recipientId, "inbox-item-created",
                    Map.of("itemId", item.getId().toString(), "section", inboxSection));
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onActionCompleted(InboxActionCompletedEvent event) {
        if (event == null || event.requesterUserId() == null) {
            return;
        }
        if (event.requesterUserId().equals(event.actorUserId())) {
            return;
        }
        String label = switch (event.decision()) {
            case "APPROVED" -> "approved";
            case "REJECTED" -> "rejected";
            default -> "requested changes on";
        };
        String commentPart = event.comment() != null && !event.comment().isBlank()
                ? " Comment: " + event.comment().trim()
                : "";
        InboxNotificationEvent notifyEvent = new InboxNotificationEvent(
                event.eventId() != null ? event.eventId() : UUID.randomUUID(),
                event.organizationId(),
                List.of(event.requesterUserId()),
                event.actorUserId(),
                event.actorName(),
                "ACTION_" + event.decision(),
                resolveCategoryFromEntity(event.entityType()),
                "UPDATES",
                "UPDATE",
                "NORMAL",
                event.actorName() + " " + label + ": " + event.actionTitle(),
                "Action " + event.decision().replace("_", " ").toLowerCase(Locale.ROOT),
                event.comment(),
                event.actorName() + " " + label + " \"" + event.actionTitle() + "\"." + commentPart,
                null,
                null,
                event.entityType(),
                event.entityId(),
                event.actionId(),
                null,
                null,
                null,
                "View Inbox",
                "/pages/inbox/inbox.html",
                false,
                null,
                null
        );
        onInboxNotificationEvent(notifyEvent);
    }

    private Set<UUID> resolveRecipients(Organization org, Project project, InboxNotificationEvent event) {
        UUID orgId = org.getId();
        LinkedHashSet<UUID> recipients = new LinkedHashSet<>();
        if (event.recipientUserIds() != null) {
            recipients.addAll(event.recipientUserIds());
        }
        // Add followers of the entity (filtering out followers who lack access to confidential projects)
        if (event.entityType() != null && event.entityId() != null) {
            List<InboxFollow> followers = inboxFollowRepository.findByOrganizationIdAndEntityTypeAndEntityId(
                    orgId, event.entityType().toUpperCase(Locale.ROOT), event.entityId());
            for (InboxFollow f : followers) {
                User followerUser = f.getUser();
                if (project != null) {
                    boolean canView = accessService.findContextForUser(org, followerUser)
                            .map(c -> accessService.canViewProject(c, project))
                            .orElse(false);
                    if (!canView) {
                        continue;
                    }
                }
                recipients.add(followerUser.getId());
            }
        }
        // Only explicit targets and authorized followers receive notifications (no Owner/Admin org-wide broadcast)
        // Exclude actor from receiving notifications for routine updates they initiated
        if (!event.createAction() && event.actorUserId() != null) {
            recipients.remove(event.actorUserId());
        }
        return recipients;
    }

    public static boolean isSuppressedForPersonal(InboxNotificationEvent event) {
        if (event == null) return false;
        String itemType = nonBlankOrDefault(event.itemType(), "").toUpperCase(Locale.ROOT);
        String nType = nonBlankOrDefault(event.notificationType(), "").toUpperCase(Locale.ROOT);
        String actionType = nonBlankOrDefault(event.actionType(), "").toUpperCase(Locale.ROOT);
        String category = nonBlankOrDefault(event.structuredCategory(), "").toUpperCase(Locale.ROOT);

        if ("MENTION".equals(itemType) || nType.contains("MENTION") || "MENTIONS".equals(category)) {
            return true;
        }
        if ("APPROVAL".equals(itemType) || "APPROVAL".equals(actionType) || nType.contains("APPROVAL") || "APPROVALS".equals(category)) {
            return true;
        }
        if (nType.contains("ACCESS_REQUEST") || nType.contains("ACCESS_GRANT") || "ACCESS_REQUEST".equals(actionType)) {
            return true;
        }
        if (nType.contains("REVIEW_REQUESTED") || nType.contains("DAILY_UPDATE_REVIEW")
                || nType.contains("CLARIFICATION") || "REVIEW".equals(actionType)) {
            return true;
        }
        return false;
    }

    private boolean isThreadMuted(UUID orgId, UUID userId, UUID threadId, Instant now) {
        if (threadId == null) return false;
        Optional<InboxMute> muteOpt = inboxMuteRepository.findByOrganizationIdAndUserIdAndThreadId(orgId, userId, threadId);
        if (muteOpt.isEmpty()) return false;
        Instant until = muteOpt.get().getMutedUntil();
        return until == null || until.isAfter(now);
    }

    private boolean isAllowedByPreferences(UUID orgId, UUID userId, String structuredCategory, String notificationType) {
        Optional<InboxPreference> prefOpt = inboxPreferenceRepository.findByUserIdAndOrganizationId(userId, orgId);
        if (prefOpt.isEmpty()) {
            return true;
        }
        InboxPreference p = prefOpt.get();
        if ("SYSTEM".equalsIgnoreCase(structuredCategory)) {
            return true; // Mandatory security/system notifications cannot be disabled
        }
        if (!p.isInAppEnabled()) {
            return false;
        }
        if ("MENTION".equalsIgnoreCase(notificationType) && !p.isNotifyMentions()) {
            return false;
        }
        return switch (structuredCategory.toUpperCase(Locale.ROOT)) {
            case "TASKS" -> p.isNotifyTasks() && p.isNotifyAssignments();
            case "PROJECTS" -> p.isNotifyProjects();
            case "COMMENTS" -> p.isNotifyComments();
            case "TEAMS" -> p.isNotifyTeams();
            case "DEPARTMENTS" -> p.isNotifyDepartments();
            case "EMPLOYEES" -> p.isNotifyEmployees();
            case "DOCUMENTS" -> p.isNotifyDocuments();
            case "APPROVALS" -> p.isNotifyApprovals() && p.isNotifyDecisions();
            case "DEADLINES" -> p.isNotifyDeadlines();
            case "MILESTONES" -> p.isNotifyMilestones();
            case "CALENDAR" -> p.isNotifyCalendar();
            default -> true;
        };
    }

    private String resolveCategoryFromEntity(String entityType) {
        if (entityType == null) return "APPROVALS";
        return switch (entityType.toUpperCase(Locale.ROOT)) {
            case "TASK" -> "TASKS";
            case "PROJECT", "PROJECT_DECISION" -> "PROJECTS";
            case "TEAM" -> "TEAMS";
            case "DEPARTMENT" -> "DEPARTMENTS";
            case "EMPLOYEE", "INVITATION" -> "EMPLOYEES";
            case "DOCUMENT" -> "DOCUMENTS";
            default -> "APPROVALS";
        };
    }

    private static String nonBlankOrDefault(String val, String fallback) {
        return (val != null && !val.isBlank()) ? val.trim() : fallback;
    }

    private String truncate(String val, int max) {
        if (val == null) return null;
        return val.length() <= max ? val : val.substring(0, max);
    }
}
