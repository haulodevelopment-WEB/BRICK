package com.brick.project.activity.service;

import com.brick.activity.entity.ActivityEvent;
import com.brick.activity.entity.ActivityEventType;
import com.brick.activity.repository.ActivityEventRepository;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.project.activity.entity.ProjectActivityMention;
import com.brick.project.activity.repository.ProjectActivityMentionRepository;
import com.brick.project.entity.Project;
import com.brick.user.entity.User;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProjectActivityRecorder {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final Set<ActivityEventType> IMPORTANT_EVENT_TYPES = EnumSet.of(
            ActivityEventType.PROJECT_CREATED,
            ActivityEventType.PROJECT_DEADLINE_CHANGED,
            ActivityEventType.PROJECT_ON_HOLD,
            ActivityEventType.PROJECT_COMPLETED,
            ActivityEventType.PROJECT_ARCHIVED,
            ActivityEventType.PROJECT_LEAD_CHANGED,
            ActivityEventType.PROJECT_MEMBER_ADDED,
            ActivityEventType.PROJECT_MEMBER_REMOVED,
            ActivityEventType.MILESTONE_COMPLETED,
            ActivityEventType.MILESTONE_DELAYED,
            ActivityEventType.TASK_OVERDUE,
            ActivityEventType.TASK_REASSIGNED,
            ActivityEventType.TASK_BLOCKED,
            ActivityEventType.DECISION_RECORDED,
            ActivityEventType.APPROVAL_GRANTED,
            ActivityEventType.APPROVAL_REJECTED,
            ActivityEventType.DOCUMENT_APPROVED,
            ActivityEventType.DOCUMENT_REJECTED
    );

    private final ActivityEventRepository activityEventRepository;
    private final ProjectActivityMentionRepository mentionRepository;
    private final OrganizationMembershipRepository membershipRepository;

    @Data
    @Builder
    public static class RecordRequest {
        private Organization organization;
        private Project project;
        private User actor;
        private ActivityEventType eventType;
        private String category;
        private String categoryKey;
        private String entityType;
        private UUID entityId;
        private String targetCode;
        private String title;
        private String description;
        private String actionText;
        private String targetTitle;
        private String subMeta;
        private String infoText;
        private String quotePreview;
        private String badgeType;
        private String dotColor;
        private String iconType;
        private String iconBgClass;
        private String actionLabel;
        private String actionType;
        private String actionTargetId;
        private String statusFrom;
        private String statusTo;
        private Object oldValue;
        private Object newValue;
        private Map<String, Object> metadata;
        private Boolean importantOverride;
        private String visibilityScope;
        private List<UUID> mentionedUserIds;
        private String mentionScanText;
    }

    @Transactional
    public ActivityEvent record(RecordRequest req) {
        if (req == null || req.getOrganization() == null || req.getEventType() == null) {
            return null;
        }

        String normalizedCategory = resolveCategory(req.getCategory(), req.getEventType());
        String categoryKey = resolveCategoryKey(req.getCategoryKey(), normalizedCategory, req.getEventType());
        boolean important = req.getImportantOverride() != null
                ? req.getImportantOverride()
                : IMPORTANT_EVENT_TYPES.contains(req.getEventType());

        List<User> mentionedUsers = resolveMentionedUsers(
                req.getOrganization().getId(),
                req.getMentionedUserIds(),
                req.getMentionScanText());
        boolean hasMention = !mentionedUsers.isEmpty() || req.getEventType() == ActivityEventType.MENTION_CREATED;

        ActivityEvent event = ActivityEvent.builder()
                .id(UUID.randomUUID())
                .organization(req.getOrganization())
                .project(req.getProject())
                .actor(req.getActor())
                .eventType(req.getEventType())
                .category(normalizedCategory)
                .categoryKey(categoryKey)
                .entityType(req.getEntityType() != null ? req.getEntityType() : (req.getProject() != null ? "PROJECT" : "ACTIVITY"))
                .entityId(req.getEntityId() != null ? req.getEntityId() : (req.getProject() != null ? req.getProject().getId() : null))
                .targetCode(req.getTargetCode())
                .title(req.getTitle() != null ? req.getTitle() : req.getEventType().name())
                .description(truncate(req.getDescription(), 500))
                .actionText(truncate(req.getActionText(), 100))
                .targetTitle(truncate(req.getTargetTitle(), 255))
                .subMeta(truncate(req.getSubMeta(), 255))
                .infoText(truncate(req.getInfoText(), 500))
                .quotePreview(req.getQuotePreview())
                .badgeType(req.getBadgeType() != null ? req.getBadgeType() : normalizedCategory)
                .dotColor(req.getDotColor() != null ? req.getDotColor() : defaultDotColor(normalizedCategory, important))
                .iconType(req.getIconType() != null ? req.getIconType() : defaultIconType(normalizedCategory))
                .iconBgClass(req.getIconBgClass() != null ? req.getIconBgClass() : defaultIconBg(normalizedCategory))
                .actionLabel(req.getActionLabel() != null ? req.getActionLabel() : defaultActionLabel(req.getActionType()))
                .actionType(req.getActionType() != null ? req.getActionType() : defaultActionType(normalizedCategory))
                .actionTargetId(req.getActionTargetId() != null ? req.getActionTargetId()
                        : (req.getEntityId() != null ? req.getEntityId().toString() : null))
                .statusFrom(req.getStatusFrom())
                .statusTo(req.getStatusTo())
                .oldValue(toJson(req.getOldValue()))
                .newValue(toJson(req.getNewValue()))
                .metadataJson(toJson(req.getMetadata()))
                .isImportant(important)
                .isMention(hasMention)
                .visibilityScope(req.getVisibilityScope() != null ? req.getVisibilityScope() : "PROJECT")
                .eventTimestamp(Instant.now())
                .build();

        event = activityEventRepository.save(event);

        if (req.getProject() != null && !mentionedUsers.isEmpty()) {
            for (User target : mentionedUsers) {
                if (req.getActor() != null && Objects.equals(req.getActor().getId(), target.getId())) {
                    continue;
                }
                mentionRepository.save(ProjectActivityMention.builder()
                        .id(UUID.randomUUID())
                        .organization(req.getOrganization())
                        .project(req.getProject())
                        .activityEvent(event)
                        .mentionedUser(target)
                        .isRead(false)
                        .createdAt(Instant.now())
                        .build());
            }
        }
        return event;
    }

    private List<User> resolveMentionedUsers(UUID orgId, List<UUID> explicitIds, String textToScan) {
        Map<UUID, User> resolved = new LinkedHashMap<>();
        List<OrganizationMembership> activeMembers = membershipRepository.findByOrganizationIdAndStatusWithUser(
                orgId, MembershipStatus.ACTIVE);
        Map<UUID, User> memberById = new HashMap<>();
        for (OrganizationMembership m : activeMembers) {
            if (m.getUser() != null) {
                memberById.put(m.getUser().getId(), m.getUser());
            }
        }

        if (explicitIds != null) {
            for (UUID uid : explicitIds) {
                User u = memberById.get(uid);
                if (u != null) {
                    resolved.put(uid, u);
                }
            }
        }

        if (textToScan != null && textToScan.contains("@")) {
            String lower = textToScan.toLowerCase(Locale.ROOT);
            for (User u : memberById.values()) {
                String email = u.getEmail() != null ? u.getEmail().toLowerCase(Locale.ROOT) : "";
                String full = u.getFullName() != null ? u.getFullName().toLowerCase(Locale.ROOT).trim() : "";
                String first = full.contains(" ") ? full.substring(0, full.indexOf(' ')) : full;
                if ((!email.isBlank() && lower.contains("@" + email))
                        || (!full.isBlank() && lower.contains("@" + full))
                        || (first.length() >= 3 && lower.contains("@" + first))) {
                    resolved.put(u.getId(), u);
                }
            }
        }
        return new ArrayList<>(resolved.values());
    }

    private static String resolveCategory(String explicit, ActivityEventType type) {
        if (explicit != null && !explicit.isBlank()) {
            return explicit.trim().toUpperCase(Locale.ROOT);
        }
        return switch (type) {
            case PROJECT_DEADLINE_CHANGED -> "DEADLINE";
            case PROJECT_STATUS_CHANGED, PROJECT_COMPLETED, PROJECT_ON_HOLD, PROJECT_ARCHIVED -> "STATUS";
            case PROJECT_LEAD_CHANGED, PROJECT_MEMBER_ADDED, PROJECT_MEMBER_REMOVED, EMPLOYEE_JOINED, MEMBER_JOINED -> "EMPLOYEE";
            case PROJECT_CREATED, PROJECT_UPDATED, PROJECT_TEAM_ASSIGNED -> "PROJECT";
            case MILESTONE_CREATED, MILESTONE_UPDATED, MILESTONE_COMPLETED, MILESTONE_DELAYED -> "MILESTONE";
            case TASK_ASSIGNED, TASK_REASSIGNED -> "ASSIGNMENT";
            case TASK_BLOCKED -> "BLOCKER";
            case TASK_CREATED, TASK_EDITED, TASK_STATUS_CHANGED, TASK_COMPLETED, TASK_REOPENED, TASK_OVERDUE, TASK_MOVED -> "TASK";
            case DOCUMENT_UPLOADED, DOCUMENT_EDITED, DOCUMENT_APPROVED, DOCUMENT_REJECTED -> "DOCUMENT";
            case DECISION_RECORDED, APPROVAL_REQUESTED, APPROVAL_GRANTED, APPROVAL_REJECTED -> "APPROVAL";
            case COMMENT_ADDED -> "COMMENT";
            case MENTION_CREATED -> "MENTION";
            case MEETING_SCHEDULED, MEETING_UPDATED, MEETING_CANCELLED, CALENDAR_EVENT_CREATED, CALENDAR_EVENT_UPDATED, CALENDAR_EVENT_DELETED -> "MEETING";
            case TIME_LOGGED -> "TIME_TRACKING";
            default -> "PROJECT";
        };
    }

    private static String resolveCategoryKey(String explicitKey, String category, ActivityEventType type) {
        if (explicitKey != null && !explicitKey.isBlank()) {
            return explicitKey.trim().toLowerCase(Locale.ROOT);
        }
        return switch (category) {
            case "MILESTONE" -> "milestones";
            case "APPROVAL" -> "decisions";
            case "DOCUMENT" -> "documents";
            case "COMMENT" -> "comments";
            case "MENTION" -> "mentions";
            case "DEADLINE" -> "deadlines";
            case "EMPLOYEE" -> "team";
            case "MEETING" -> "meetings";
            case "TIME_TRACKING" -> "time";
            default -> (type.name().startsWith("TASK_") || "TASK".equals(category) || "ASSIGNMENT".equals(category) || "BLOCKER".equals(category))
                    ? "tasks" : "project";
        };
    }

    private static String defaultDotColor(String category, boolean important) {
        if (important && ("DEADLINE".equals(category) || "BLOCKER".equals(category))) return "amber";
        return switch (category) {
            case "MILESTONE", "APPROVAL" -> "lime";
            case "DEADLINE", "BLOCKER" -> "amber";
            case "COMMENT", "MENTION" -> "purple";
            case "DOCUMENT" -> "blue";
            default -> "blue";
        };
    }

    private static String defaultIconType(String category) {
        return switch (category) {
            case "MILESTONE" -> "flag";
            case "COMMENT", "MENTION" -> "comment";
            case "DOCUMENT" -> "document";
            case "APPROVAL" -> "decision";
            default -> "check-circle";
        };
    }

    private static String defaultIconBg(String category) {
        return switch (category) {
            case "MILESTONE" -> "icon-bg-lime";
            case "COMMENT", "MENTION" -> "icon-bg-purple";
            case "DEADLINE", "BLOCKER", "APPROVAL" -> "icon-bg-amber";
            default -> "icon-bg-blue";
        };
    }

    private static String defaultActionType(String category) {
        return switch (category) {
            case "TASK", "ASSIGNMENT", "BLOCKER", "TIME_TRACKING" -> "task";
            case "DOCUMENT", "COMMENT", "MENTION" -> "document";
            case "MILESTONE" -> "milestone";
            case "APPROVAL" -> "decision";
            default -> "overview";
        };
    }

    private static String defaultActionLabel(String actionType) {
        if ("task".equals(actionType)) return "View task";
        if ("document".equals(actionType)) return "View document";
        if ("milestone".equals(actionType)) return "View milestone";
        if ("decision".equals(actionType)) return "View decision";
        return "View details";
    }

    private static String toJson(Object value) {
        if (value == null) return null;
        if (value instanceof String s) return s;
        try {
            return MAPPER.writeValueAsString(value);
        } catch (Exception e) {
            log.debug("Could not serialize activity JSON payload: {}", e.getMessage());
            return String.valueOf(value);
        }
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }
}
