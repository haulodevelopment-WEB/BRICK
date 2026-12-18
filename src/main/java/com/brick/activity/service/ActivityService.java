package com.brick.activity.service;

import com.brick.activity.dto.ActivityPageDataDto;
import com.brick.activity.entity.ActivityEvent;
import com.brick.activity.entity.ActivityEventType;
import com.brick.activity.repository.ActivityEventRepository;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.dashboard.dto.ActivityItemDto;
import com.brick.organization.entity.Organization;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.user.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

@SuppressWarnings("unused")
@Service
@Slf4j
@RequiredArgsConstructor
public class ActivityService {

    private final ActivityEventRepository activityEventRepository;
    private final OrganizationAccessService accessService;

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")
            .withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter DATE_LABEL_FMT = DateTimeFormatter.ofPattern("d MMM")
            .withZone(ZoneId.systemDefault());

    @Transactional
    public ActivityEvent recordEvent(
            Organization organization,
            User actor,
            ActivityEventType eventType,
            String entityType,
            UUID entityId,
            String title,
            String description) {
        return recordEvent(
                organization,
                actor,
                eventType,
                entityType,
                entityId,
                title,
                description,
                null,
                null,
                null,
                null,
                null,
                null,
                null);
    }

    @Transactional
    public ActivityEvent recordEvent(
            Organization organization,
            User actor,
            ActivityEventType eventType,
            String entityType,
            UUID entityId,
            String title,
            String description,
            String actionText,
            String targetTitle,
            String subMeta,
            String infoText,
            String quotePreview,
            String badgeType,
            String dotColor) {
        ActivityEvent event = ActivityEvent.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .actor(actor)
                .eventType(eventType)
                .entityType(entityType)
                .entityId(entityId)
                .title(title)
                .description(description)
                .actionText(actionText)
                .targetTitle(targetTitle)
                .subMeta(subMeta)
                .infoText(infoText)
                .quotePreview(quotePreview)
                .badgeType(badgeType)
                .dotColor(dotColor)
                .eventTimestamp(Instant.now())
                .build();

        log.debug("Recording activity event: {} for org: {}", eventType, organization.getId());
        return activityEventRepository.save(event);
    }

    @Transactional
    public ActivityPageDataDto getActivityPageData(String range, LocalDate startDate, LocalDate endDate, String type,
            String query) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();

        String rangeNorm = (range != null && !range.isBlank()) ? range.trim().toLowerCase() : "all";
        LocalDate today = LocalDate.now();

        Instant start = null;
        Instant end = null;

        switch (rangeNorm) {
            case "today" -> {
                start = today.atStartOfDay(ZoneId.systemDefault()).toInstant();
                end = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant();
            }
            case "yesterday" -> {
                LocalDate yesterday = today.minusDays(1);
                start = yesterday.atStartOfDay(ZoneId.systemDefault()).toInstant();
                end = today.atStartOfDay(ZoneId.systemDefault()).toInstant();
            }
            case "last_week" -> {
                start = today.minusDays(7).atStartOfDay(ZoneId.systemDefault()).toInstant();
                end = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant();
            }
            case "custom" -> {
                if (startDate != null) {
                    start = startDate.atStartOfDay(ZoneId.systemDefault()).toInstant();
                }
                if (endDate != null) {
                    end = endDate.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant();
                }
            }
            default -> { /* all time: no time bounds */ }
        }

        List<ActivityEvent> events;
        PageRequest pageLimit = PageRequest.of(0, 500);
        if (start != null && end != null) {
            events = activityEventRepository.findFilteredByOrganizationId(organization.getId(), start, end, pageLimit);
        } else if (start != null) {
            events = activityEventRepository.findFilteredByOrganizationId(organization.getId(), start,
                    Instant.now().plusSeconds(86400), pageLimit);
        } else if (end != null) {
            events = activityEventRepository.findFilteredByOrganizationId(organization.getId(), Instant.EPOCH, end, pageLimit);
        } else {
            events = activityEventRepository.findAllByOrganizationIdWithDetails(organization.getId(), pageLimit);
        }

        // Enforce strict hierarchy & project visibility
        events = events.stream()
                .filter(e -> accessService.canViewActivityEvent(ctx, e))
                .toList();

        // Apply type filter if provided
        if (type != null && !type.isBlank() && !"all".equalsIgnoreCase(type.trim())) {
            String typeNorm = type.trim().toUpperCase();
            events = events.stream().filter(e -> matchesTypeFilter(e, typeNorm)).toList();
        }

        // Apply text query if provided
        if (query != null && !query.isBlank()) {
            String q = query.trim().toLowerCase();
            events = events.stream().filter(e -> matchesTextQuery(e, q)).toList();
        }

        List<ActivityItemDto> items = new ArrayList<>();
        int completedCount = 0;
        int documentCount = 0;
        int assignedCount = 0;
        int commentCount = 0;

        for (ActivityEvent event : events) {
            ActivityItemDto dto = toActivityItemDto(event, today);
            items.add(dto);

            String badge = dto.getBadgeType();
            if ("COMPLETED".equalsIgnoreCase(badge))
                completedCount++;
            else if ("DOCUMENT".equalsIgnoreCase(badge))
                documentCount++;
            else if ("ASSIGNED".equalsIgnoreCase(badge))
                assignedCount++;
            else if ("COMMENT".equalsIgnoreCase(badge))
                commentCount++;
        }

        DateTimeFormatter breadcrumbFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy");
        String formattedDate = today.format(breadcrumbFmt);

        return ActivityPageDataDto.builder()
                .workspaceBreadcrumb("YOUR WORKSPACE / MOVEMENTS / AUDIT LOG")
                .currentDateLabel("LATEST MOVEMENTS / " + formattedDate.toUpperCase())
                .totalCount(items.size())
                .completedCount(completedCount)
                .documentCount(documentCount)
                .assignedCount(assignedCount)
                .commentCount(commentCount)
                .selectedRange(rangeNorm)
                .activities(items)
                .build();
    }

    @Transactional(readOnly = true)
    public ActivityItemDto getActivityById(String id) {
        if (id == null || id.isBlank()) {
            throw new BadRequestException("Activity ID is required");
        }
        UUID uuid;
        try {
            uuid = UUID.fromString(id.trim().replace("act-", ""));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid activity ID format: " + id);
        }

        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization organization = ctx.organization();
        ActivityEvent event = activityEventRepository.findById(uuid)
                .orElseThrow(() -> new ResourceNotFoundException("Activity event not found: " + id));

        if (!event.getOrganization().getId().equals(organization.getId())) {
            throw new BadRequestException("Activity event does not belong to the active organization");
        }
        if (!accessService.canViewActivityEvent(ctx, event)) {
            throw new ForbiddenException("You do not have access to this activity record");
        }

        return toActivityItemDto(event, LocalDate.now());
    }

    private boolean matchesTypeFilter(ActivityEvent event, String filterType) {
        if (event.getBadgeType() != null && !event.getBadgeType().isBlank()) {
            return event.getBadgeType().equalsIgnoreCase(filterType);
        }
        return switch (filterType) {
            case "COMPLETED" -> event.getEventType() == ActivityEventType.TASK_COMPLETED;
            case "DOCUMENT" -> event.getEventType() == ActivityEventType.PROJECT_UPDATED
                    || event.getEventType() == ActivityEventType.PROJECT_CREATED
                    || event.getEventType() == ActivityEventType.DAILY_UPDATE_POSTED;
            case "ASSIGNED" -> event.getEventType() == ActivityEventType.TASK_ASSIGNED;
            case "COMMENT" -> event.getEventType() == ActivityEventType.TASK_CREATED
                    || event.getEventType() == ActivityEventType.TASK_STATUS_CHANGED;
            default -> true;
        };
    }

    private boolean matchesTextQuery(ActivityEvent event, String q) {
        if (event.getTitle() != null && event.getTitle().toLowerCase().contains(q))
            return true;
        if (event.getDescription() != null && event.getDescription().toLowerCase().contains(q))
            return true;
        if (event.getTargetTitle() != null && event.getTargetTitle().toLowerCase().contains(q))
            return true;
        if (event.getActionText() != null && event.getActionText().toLowerCase().contains(q))
            return true;
        if (event.getSubMeta() != null && event.getSubMeta().toLowerCase().contains(q))
            return true;
        if (event.getInfoText() != null && event.getInfoText().toLowerCase().contains(q))
            return true;
        if (event.getQuotePreview() != null && event.getQuotePreview().toLowerCase().contains(q))
            return true;
        if (event.getBadgeType() != null && event.getBadgeType().toLowerCase().contains(q))
            return true;
        if (event.getActor() != null && event.getActor().getFullName() != null
                && event.getActor().getFullName().toLowerCase().contains(q))
            return true;
        return event.getProject() != null && event.getProject().getName() != null
                && event.getProject().getName().toLowerCase().contains(q);
    }

    private ActivityItemDto toActivityItemDto(ActivityEvent event, LocalDate today) {
        Instant ts = event.getEventTimestamp() != null ? event.getEventTimestamp() : Instant.now();
        LocalDate eventDate = ts.atZone(ZoneId.systemDefault()).toLocalDate();

        String dayLabel;
        if (eventDate.equals(today)) {
            dayLabel = "TODAY";
        } else if (eventDate.equals(today.minusDays(1))) {
            dayLabel = "YESTERDAY";
        } else {
            dayLabel = DATE_LABEL_FMT.format(ts).toUpperCase();
        }

        String author = event.getActor() != null ? event.getActor().getFullName() : "System";
        String dot = event.getDotColor();
        String badge = event.getBadgeType();
        String actionText = event.getActionText();
        String targetTitle = event.getTargetTitle();
        String subMeta = event.getSubMeta();
        String infoText = event.getInfoText();
        String quotePreview = event.getQuotePreview();

        if (dot == null || dot.isBlank())
            dot = "purple";
        if (badge == null || badge.isBlank())
            badge = event.getEventType() != null ? event.getEventType().name() : "ACTIVITY";
        if (actionText == null || actionText.isBlank())
            actionText = event.getTitle() != null ? event.getTitle() : "updated";
        if (targetTitle == null || targetTitle.isBlank())
            targetTitle = event.getDescription() != null ? event.getDescription() : "Activity item";
        if (subMeta == null || subMeta.isBlank()) {
            subMeta = event.getProject() != null ? event.getProject().getName() + " / Team" : "Workspace / General";
        }

        return ActivityItemDto.builder()
                .id(event.getId().toString())
                .time(TIME_FMT.format(ts))
                .dayLabel(dayLabel)
                .dotColor(dot)
                .badgeType(badge)
                .author(author)
                .actionText(actionText)
                .targetTitle(targetTitle)
                .subMeta(subMeta)
                .quotePreview(quotePreview)
                .infoText(infoText)
                .build();
    }

    private Organization resolveCurrentOrganization() {
        return accessService.requireAuthenticatedContext().organization();
    }

    private User resolveCurrentUser(Organization org) {
        return accessService.requireAuthenticatedContext().user();
    }
}
