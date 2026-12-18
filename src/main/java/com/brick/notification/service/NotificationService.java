package com.brick.notification.service;

import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.inbox.service.InboxNotificationEvent;
import com.brick.notification.dto.CreateNotificationRequestDto;
import com.brick.notification.dto.NotificationCountsDto;
import com.brick.notification.dto.NotificationDto;
import com.brick.notification.dto.NotificationResponseDto;
import com.brick.notification.entity.Notification;
import com.brick.notification.repository.NotificationRepository;
import com.brick.organization.entity.Organization;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.user.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final OrganizationAccessService accessService;

    @Transactional
    public NotificationResponseDto getNotifications(String tab, String filter, UUID activeItemId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        UUID currentUserId = ctx.user().getId();

        List<Notification> allOrgNotifications = notificationRepository
                .findByOrganizationIdOrderBySortOrderAscCreatedAtDesc(organization.getId())
                .stream()
                .filter(n -> isVisibleToUser(n, currentUserId))
                .toList();

        // Calculate counts
        long allCount = allOrgNotifications.stream().filter(n -> !n.isArchived()).count();
        long needsActionCount = allOrgNotifications.stream()
                .filter(n -> !n.isArchived() && "NEEDS_ACTION".equalsIgnoreCase(n.getCategory()))
                .count();
        long updatesCount = allOrgNotifications.stream()
                .filter(n -> !n.isArchived() && "UPDATES".equalsIgnoreCase(n.getCategory()))
                .count();
        long archivedCount = allOrgNotifications.stream().filter(n -> Boolean.TRUE.equals(n.isArchived())).count();
        long unreadCount = allOrgNotifications.stream()
                .filter(n -> !n.isArchived() && !n.isRead())
                .count();
        long mentionsCount = allOrgNotifications.stream()
                .filter(n -> !n.isArchived() && ("MENTIONS".equalsIgnoreCase(n.getFilterType()) || "MENTION".equalsIgnoreCase(n.getItemType())))
                .count();
        long followingCount = allOrgNotifications.stream()
                .filter(n -> !n.isArchived() && "FOLLOWING".equalsIgnoreCase(n.getFilterType()))
                .count();

        NotificationCountsDto counts = NotificationCountsDto.builder()
                .all(allCount)
                .needsAction(needsActionCount)
                .updates(updatesCount)
                .archived(archivedCount)
                .unread(unreadCount)
                .mentions(mentionsCount)
                .following(followingCount)
                .build();

        // Filter list based on selected Tab
        List<Notification> tabFiltered = allOrgNotifications.stream().filter(n -> {
            if ("ARCHIVED".equalsIgnoreCase(tab)) {
                return n.isArchived();
            }
            if (n.isArchived()) {
                return false;
            }
            if ("NEEDS_ACTION".equalsIgnoreCase(tab)) {
                return "NEEDS_ACTION".equalsIgnoreCase(n.getCategory());
            }
            if ("UPDATES".equalsIgnoreCase(tab)) {
                return "UPDATES".equalsIgnoreCase(n.getCategory());
            }
            return true; // "ALL"
        }).collect(Collectors.toList());

        // Apply secondary filter (ALL, UNREAD, MENTIONS, FOLLOWING)
        List<Notification> filteredList = tabFiltered.stream().filter(n -> {
            if (filter == null || filter.isBlank() || "ALL".equalsIgnoreCase(filter)) {
                return true;
            }
            if ("UNREAD".equalsIgnoreCase(filter)) {
                return !n.isRead();
            }
            if ("MENTIONS".equalsIgnoreCase(filter)) {
                return "MENTIONS".equalsIgnoreCase(n.getFilterType()) || "MENTION".equalsIgnoreCase(n.getItemType());
            }
            if ("FOLLOWING".equalsIgnoreCase(filter)) {
                return "FOLLOWING".equalsIgnoreCase(n.getFilterType());
            }
            return true;
        }).collect(Collectors.toList());

        // Group into Sections
        List<NotificationDto> attentionQueue = new ArrayList<>();
        List<NotificationDto> updatesToday = new ArrayList<>();
        List<NotificationDto> updatesEarlier = new ArrayList<>();

        for (Notification n : filteredList) {
            NotificationDto dto = mapToDto(n);
            if ("ATTENTION_QUEUE".equalsIgnoreCase(n.getSection())) {
                attentionQueue.add(dto);
            } else if ("REGISTER_TODAY".equalsIgnoreCase(n.getSection())) {
                updatesToday.add(dto);
            } else {
                updatesEarlier.add(dto);
            }
        }

        // Active item resolution (for Action in Focus)
        NotificationDto activeItem = null;
        if (activeItemId != null) {
            activeItem = allOrgNotifications.stream()
                    .filter(n -> n.getId().equals(activeItemId))
                    .findFirst()
                    .map(this::mapToDto)
                    .orElse(null);
        }
        if (activeItem == null && !attentionQueue.isEmpty()) {
            activeItem = attentionQueue.get(0);
        } else if (activeItem == null && !updatesToday.isEmpty()) {
            activeItem = updatesToday.get(0);
        } else if (activeItem == null && !updatesEarlier.isEmpty()) {
            activeItem = updatesEarlier.get(0);
        }

        return NotificationResponseDto.builder()
                .attentionQueue(attentionQueue)
                .updatesToday(updatesToday)
                .updatesEarlier(updatesEarlier)
                .activeItem(activeItem)
                .counts(counts)
                .build();
    }

    @Transactional
    public NotificationDto markAsRead(UUID id) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Notification notification = findAuthorizedNotification(id, ctx);
        notification.setRead(true);
        notification = notificationRepository.save(notification);
        return mapToDto(notification);
    }

    @Transactional
    public void markAllAsRead() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        List<Notification> unread = notificationRepository
                .findByOrganizationIdAndIsArchivedFalseOrderBySortOrderAscCreatedAtDesc(ctx.organization().getId())
                .stream()
                .filter(n -> isVisibleToUser(n, ctx.user().getId()))
                .filter(n -> !n.isRead())
                .collect(Collectors.toList());

        for (Notification n : unread) {
            n.setRead(true);
        }
        notificationRepository.saveAll(unread);
    }

    @Transactional
    public NotificationDto archive(UUID id) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Notification notification = findAuthorizedNotification(id, ctx);
        notification.setArchived(!notification.isArchived());
        notification = notificationRepository.save(notification);
        return mapToDto(notification);
    }

    @Transactional
    public NotificationDto snooze(UUID id) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Notification notification = findAuthorizedNotification(id, ctx);
        notification.setSnoozed(!notification.isSnoozed());
        notification = notificationRepository.save(notification);
        return mapToDto(notification);
    }

    @Transactional
    public NotificationDto mute(UUID id) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Notification notification = findAuthorizedNotification(id, ctx);
        notification.setMuted(!notification.isMuted());
        notification = notificationRepository.save(notification);
        return mapToDto(notification);
    }

    @Transactional
    public NotificationDto executeAction(UUID id, String action) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Notification notification = findAuthorizedNotification(id, ctx);
        notification.setRead(true);
        if ("APPROVE".equalsIgnoreCase(action) || "ACKNOWLEDGE".equalsIgnoreCase(action)) {
            notification.setArchived(true);
        }
        notification = notificationRepository.save(notification);
        return mapToDto(notification);
    }

    @Transactional
    public NotificationDto createNotification(CreateNotificationRequestDto req) {
        Organization organization = resolveCurrentOrganization();
        User currentUser = resolveCurrentUser(organization);

        Instant now = Instant.now();
        Notification notification = Notification.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .recipient(currentUser)
                .title(req.getTitle() != null ? req.getTitle().trim() : "Notification")
                .subtitle(req.getSubtitle() != null ? req.getSubtitle().trim() : "")
                .quote(req.getQuote() != null ? req.getQuote().trim() : null)
                .description(req.getDescription() != null ? req.getDescription().trim() : "")
                .category(req.getCategory() != null && !req.getCategory().isBlank() ? req.getCategory().trim() : "UPDATES")
                .section(req.getSection() != null && !req.getSection().isBlank() ? req.getSection().trim() : "REGISTER_TODAY")
                .filterType(req.getFilterType() != null && !req.getFilterType().isBlank() ? req.getFilterType().trim() : "ALL")
                .itemType(req.getItemType() != null && !req.getItemType().isBlank() ? req.getItemType().trim() : "UPDATE")
                .projectTitle(req.getProjectTitle() != null ? req.getProjectTitle().trim() : "")
                .requesterName(req.getRequesterName() != null ? req.getRequesterName().trim() : currentUser.getFullName())
                .requesterInitials(req.getRequesterInitials() != null ? req.getRequesterInitials().trim() : "BR")
                .supportingDocTitle(req.getSupportingDocTitle() != null ? req.getSupportingDocTitle().trim() : "")
                .dueDateStr(req.getDueDateStr() != null ? req.getDueDateStr().trim() : "")
                .actionLabel(req.getActionLabel() != null ? req.getActionLabel().trim() : "View")
                .actionUrl(req.getActionUrl() != null ? req.getActionUrl().trim() : "/pages/inbox/inbox.html")
                .isRead(false)
                .isArchived(false)
                .sortOrder(0)
                .createdAt(now)
                .updatedAt(now)
                .build();

        notification = notificationRepository.save(notification);
        return mapToDto(notification);
    }

    @Transactional
    public void recordUserNotifications(
            Organization org,
            Collection<User> recipients,
            User actorUser,
            String category,
            String itemType,
            String structuredCategory,
            String title,
            String subtitle,
            String description,
            String projectTitle,
            String entityType,
            UUID entityId,
            String actionUrl) {
        if (org == null || title == null || title.isBlank() || recipients == null || recipients.isEmpty()) {
            return;
        }
        UUID actorId = actorUser != null ? actorUser.getId() : null;
        Map<UUID, User> targetMap = new LinkedHashMap<>();
        for (User u : recipients) {
            if (u != null && u.getId() != null && !Objects.equals(u.getId(), actorId)) {
                targetMap.putIfAbsent(u.getId(), u);
            }
        }
        if (targetMap.isEmpty()) {
            return;
        }

        Instant now = Instant.now();
        String actorName = actorUser != null && actorUser.getFullName() != null
                ? actorUser.getFullName() : "Workspace Member";
        String initials = computeInitials(actorName);
        String resolvedCat = category != null && !category.isBlank() ? category : "UPDATES";
        String resolvedType = itemType != null && !itemType.isBlank() ? itemType : "UPDATE";
        String resolvedStructured = structuredCategory != null && !structuredCategory.isBlank()
                ? structuredCategory.toUpperCase(Locale.ROOT)
                : resolveOrgStructuredCategory(resolvedType, title, actionUrl);
        String truncatedTitle = title.length() > 255 ? title.substring(0, 255) : title;
        String truncatedSub = subtitle != null && subtitle.length() > 255 ? subtitle.substring(0, 255) : subtitle;
        String resolvedProjectTitle = projectTitle != null ? projectTitle : "Organization";
        String resolvedUrl = actionUrl != null ? actionUrl : "/pages/inbox/inbox.html";

        List<Notification> rows = new ArrayList<>();
        for (User recipient : targetMap.values()) {
            rows.add(Notification.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .recipient(recipient)
                    .section("REGISTER_TODAY")
                    .category(resolvedCat)
                    .filterType("ALL")
                    .itemType(resolvedType)
                    .title(truncatedTitle)
                    .subtitle(truncatedSub)
                    .description(description != null ? description : "")
                    .projectTitle(resolvedProjectTitle)
                    .requesterName(actorName)
                    .requesterInitials(initials)
                    .actionLabel("View")
                    .actionUrl(resolvedUrl)
                    .isRead(false)
                    .isArchived(false)
                    .sortOrder(0)
                    .createdAt(now)
                    .updatedAt(now)
                    .build());
        }
        notificationRepository.saveAll(rows);

        eventPublisher.publishEvent(new InboxNotificationEvent(
                UUID.randomUUID(),
                org.getId(),
                new ArrayList<>(targetMap.keySet()),
                actorId,
                actorName,
                resolvedType.toUpperCase(Locale.ROOT),
                resolvedStructured,
                "NEEDS_ACTION".equalsIgnoreCase(resolvedCat) ? "NEEDS_ACTION" : "UPDATES",
                resolvedType,
                "NORMAL",
                truncatedTitle,
                truncatedSub,
                null,
                description != null ? description : "",
                resolvedProjectTitle,
                null,
                entityType != null ? entityType : resolvedStructured,
                entityId != null ? entityId : org.getId(),
                entityId != null ? entityId : org.getId(),
                null,
                null,
                null,
                "View",
                resolvedUrl,
                "NEEDS_ACTION".equalsIgnoreCase(resolvedCat),
                "REQUEST",
                null
        ));
    }

    @Transactional
    public void recordOrgNotification(
            Organization org,
            User actorUser,
            String category,
            String itemType,
            String title,
            String subtitle,
            String description,
            String actionUrl) {
        // Org-wide Inbox broadcasts are suppressed; only targeted user notifications are delivered.
    }

    private String resolveOrgStructuredCategory(String itemType, String title, String actionUrl) {
        String hint = ((itemType != null ? itemType : "") + " " + (title != null ? title : "") + " " + (actionUrl != null ? actionUrl : ""))
                .toUpperCase(Locale.ROOT);
        if (hint.contains("TEAM")) return "TEAMS";
        if (hint.contains("DEPARTMENT") || hint.contains("DEPT")) return "DEPARTMENTS";
        if (hint.contains("EMPLOYEE") || hint.contains("INVIT") || hint.contains("MEMBER")) return "EMPLOYEES";
        return "SYSTEM";
    }

    private String computeInitials(String name) {
        if (name == null || name.isBlank()) {
            return "BR";
        }
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase(Locale.ROOT);
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase(Locale.ROOT);
    }

    private NotificationDto mapToDto(Notification n) {
        return NotificationDto.builder()
                .id(n.getId())
                .section(n.getSection())
                .category(n.getCategory())
                .filterType(n.getFilterType())
                .itemType(n.getItemType())
                .title(n.getTitle())
                .subtitle(n.getSubtitle())
                .quote(n.getQuote())
                .description(n.getDescription())
                .projectTitle(n.getProjectTitle())
                .projectId(n.getProjectId())
                .requesterName(n.getRequesterName())
                .requesterInitials(n.getRequesterInitials())
                .supportingDocTitle(n.getSupportingDocTitle())
                .supportingDocId(n.getSupportingDocId())
                .dueDateStr(n.getDueDateStr())
                .actionLabel(n.getActionLabel())
                .actionUrl(n.getActionUrl())
                .isRead(n.isRead())
                .isArchived(n.isArchived())
                .isSnoozed(n.isSnoozed())
                .isMuted(n.isMuted())
                .sortOrder(n.getSortOrder())
                .timeAgo(formatTimeAgo(n.getCreatedAt()))
                .createdAt(n.getCreatedAt())
                .build();
    }

    private String formatTimeAgo(Instant time) {
        if (time == null) return "";
        long minutes = ChronoUnit.MINUTES.between(time, Instant.now());
        if (minutes < 1) return "Just now";
        if (minutes < 60) return minutes + " minutes ago";
        long hours = ChronoUnit.HOURS.between(time, Instant.now());
        if (hours < 24) return hours + (hours == 1 ? " hour ago" : " hours ago");
        long days = ChronoUnit.DAYS.between(time, Instant.now());
        if (days == 1) return "Yesterday";
        return days + " days ago";
    }

    private boolean isVisibleToUser(Notification n, UUID userId) {
        return n.getRecipient() != null && Objects.equals(n.getRecipient().getId(), userId);
    }

    private Notification findAuthorizedNotification(UUID id, AccessContext ctx) {
        Notification notification = notificationRepository.findByIdAndOrganizationId(id, ctx.organization().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + id));
        if (!isVisibleToUser(notification, ctx.user().getId())) {
            throw new ForbiddenException("You do not have access to this notification");
        }
        return notification;
    }

    private Organization resolveCurrentOrganization() {
        return accessService.requireAuthenticatedContext().organization();
    }

    private User resolveCurrentUser(Organization org) {
        return accessService.requireAuthenticatedContext().user();
    }
}
