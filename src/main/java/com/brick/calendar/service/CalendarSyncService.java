package com.brick.calendar.service;

import com.brick.attendance.entity.AttendanceRecord;
import com.brick.attendance.entity.AttendanceStatus;
import com.brick.attendance.repository.AttendanceRecordRepository;
import com.brick.calendar.dto.CalendarSyncResultDto;
import com.brick.calendar.dto.GoogleCalendarQuickLinkDto;
import com.brick.calendar.entity.*;
import com.brick.calendar.enums.*;
import com.brick.calendar.repository.*;
import com.brick.calendar.service.GoogleCalendarApiClient.*;
import com.brick.common.exception.BadRequestException;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.Organization;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectMilestone;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectMilestoneRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.task.entity.Task;
import com.brick.task.repository.TaskRepository;
import com.brick.user.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class CalendarSyncService {

    private final OrganizationAccessService accessService;
    private final GoogleOAuthService oauthService;
    private final GoogleCalendarApiClient apiClient;
    private final CalendarEventMapper eventMapper;
    private final CalendarIntegrationRepository integrationRepository;
    private final CalendarSyncSettingsRepository syncSettingsRepository;
    private final ExternalCalendarRepository externalCalendarRepository;
    private final CalendarEventSyncRepository eventSyncRepository;
    private final CalendarSyncLogRepository syncLogRepository;
    private final CalendarSyncStateRepository syncStateRepository;
    private final CalendarEventRepository calendarEventRepository;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final ProjectMilestoneRepository milestoneRepository;
    private final AttendanceRecordRepository attendanceRepository;

    @Transactional
    public CalendarSyncResultDto syncCurrentUserGoogleCalendar() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        CalendarIntegration integration = integrationRepository
                .findByOrganizationIdAndUserIdAndProvider(ctx.organization().getId(), ctx.user().getId(), CalendarProvider.GOOGLE)
                .orElseThrow(() -> new BadRequestException("Google Calendar is not connected"));
        return syncIntegration(integration, false);
    }

    @Transactional
    public CalendarSyncResultDto syncIntegrationById(UUID integrationId, boolean forceFullPull) {
        CalendarIntegration integration = integrationRepository.findById(integrationId)
                .orElseThrow(() -> new BadRequestException("Google Calendar integration not found: " + integrationId));
        return syncIntegration(integration, forceFullPull);
    }

    @Transactional
    public CalendarSyncResultDto syncIntegration(CalendarIntegration integration, boolean forceFullPull) {
        if (integration.getConnectionStatus() != IntegrationConnectionStatus.CONNECTED) {
            throw new BadRequestException("Google Calendar integration is not active");
        }

        Organization org = integration.getOrganization();
        User user = integration.getUser();
        Optional<AccessContext> userCtxOpt = accessService.findContextForUser(org, user);
        if (userCtxOpt.isEmpty()) {
            // Employee offboarded / removed from org: disable integration automatically
            integration.setConnectionStatus(IntegrationConnectionStatus.DISCONNECTED);
            integration.setDisconnectedAt(Instant.now());
            integration.setAccessTokenEncrypted(null);
            integration.setRefreshTokenEncrypted(null);
            integration.setLastError("Integration disabled because membership is no longer active");
            integrationRepository.save(integration);
            return CalendarSyncResultDto.builder()
                    .syncedAt(Instant.now())
                    .message("Integration disabled due to inactive organization membership")
                    .build();
        }

        AccessContext userCtx = userCtxOpt.get();
        CalendarSyncSettings settings = syncSettingsRepository.findByIntegrationId(integration.getId())
                .orElseGet(() -> syncSettingsRepository.save(CalendarSyncSettings.builder()
                        .id(UUID.randomUUID())
                        .integration(integration)
                        .build()));

        String accessToken = oauthService.getValidAccessToken(integration);
        ExternalCalendar targetCal = resolvePublishTargetCalendar(integration);

        SyncStats stats = new SyncStats();

        if (settings.getSyncDirection() == SyncDirection.PUSH
                || settings.getSyncDirection() == SyncDirection.BIDIRECTIONAL) {
            if (targetCal != null) {
                pushAllAuthorizedEntities(integration, userCtx, settings, targetCal, accessToken, stats);
            }
        }

        if (settings.getSyncDirection() == SyncDirection.PULL
                || settings.getSyncDirection() == SyncDirection.BIDIRECTIONAL) {
            pullSelectedCalendars(integration, settings, accessToken, forceFullPull, stats);
        }

        Instant now = Instant.now();
        integration.setLastSyncedAt(now);
        integration.setLastError(stats.lastError);
        integrationRepository.save(integration);

        return CalendarSyncResultDto.builder()
                .createdCount(stats.created)
                .updatedCount(stats.updated)
                .deletedCount(stats.deleted)
                .importedCount(stats.imported)
                .skippedCount(stats.skipped)
                .failedCount(stats.failed)
                .syncedAt(now)
                .message("Synchronization completed")
                .build();
    }

    /**
     * Builds pre-filled Google Calendar web template links across all authorized BRICK modules
     * (Projects, Tasks, Milestones, Meetings/Team/Personal Events, Approved Leave) without requiring OAuth credentials.
     */
    @Transactional(readOnly = true)
    public List<GoogleCalendarQuickLinkDto> getGoogleCalendarQuickLinks(String timeZone, String typeFilter) {
        AccessContext userCtx = accessService.requireAuthenticatedContext();
        UUID orgId = userCtx.organization().getId();
        String tz = resolveEffectiveTimeZone(timeZone);
        String filter = typeFilter != null ? typeFilter.trim().toUpperCase(Locale.ROOT) : "ALL";

        List<GoogleCalendarQuickLinkDto> items = new ArrayList<>();

        if (matchesQuickFilter(filter, "MEETING", "TEAM_EVENT", "PERSONAL_EVENT", "DEPARTMENT_EVENT")) {
            for (CalendarEvent ce : calendarEventRepository.findByOrganizationIdOrderByEventDateAscStartTimeAsc(orgId)) {
                if (ce.isExternalEvent() || ce.getEventDate() == null) continue;
                SyncEntityType type = classifyCalendarEvent(ce);
                if (!matchesQuickFilter(filter, type.name())) continue;
                if (ce.getUser() != null && !Objects.equals(ce.getUser().getId(), userCtx.user().getId())
                        && "personal".equalsIgnoreCase(ce.getCategory())) {
                    continue;
                }
                GoogleEventPayload payload = eventMapper.mapCalendarEvent(ce, type, tz, false);
                if (payload == null) continue;
                String timeLabel = ce.isAllDay()
                        ? "All day"
                        : ((ce.getStartTime() != null ? ce.getStartTime() : "09:00")
                                + " – "
                                + (ce.getEndTime() != null ? ce.getEndTime() : "10:00"));
                items.add(GoogleCalendarQuickLinkDto.builder()
                        .entityType(type.name())
                        .entityId(ce.getId().toString())
                        .title(payload.summary())
                        .dateLabel(ce.getEventDate().toString())
                        .timeLabel(timeLabel)
                        .allDay(ce.isAllDay())
                        .subtitle(ce.getProject() != null && !ce.getProject().isBlank() ? ce.getProject() : "Meeting")
                        .googleCalendarUrl(eventMapper.buildGoogleCalendarWebUrl(payload))
                        .brickUrl(payload.sourceUrl())
                        .build());
            }
        }

        if (matchesQuickFilter(filter, "PROJECT")) {
            for (Project p : projectRepository.findByOrganizationIdWithDetails(orgId)) {
                if (!accessService.canViewProject(userCtx, p)) continue;
                if (p.getStatus() == ProjectStatus.CANCELLED) continue;
                LocalDate date = p.getDueDate() != null ? p.getDueDate() : p.getStartDate();
                if (date == null) continue;
                GoogleEventPayload payload = eventMapper.mapProject(p, tz, false);
                if (payload == null) continue;
                items.add(GoogleCalendarQuickLinkDto.builder()
                        .entityType("PROJECT")
                        .entityId(p.getId().toString())
                        .title(payload.summary())
                        .dateLabel(date.toString())
                        .timeLabel("All day")
                        .allDay(true)
                        .subtitle(p.getProjectCode() != null && !p.getProjectCode().isBlank() ? p.getProjectCode() : "Project")
                        .googleCalendarUrl(eventMapper.buildGoogleCalendarWebUrl(payload))
                        .brickUrl(payload.sourceUrl())
                        .build());
            }
        }

        if (matchesQuickFilter(filter, "MILESTONE")) {
            for (ProjectMilestone m : milestoneRepository.findByOrganizationIdOrderByDueDateAsc(orgId)) {
                if (m.getProject() != null && !accessService.canViewProject(userCtx, m.getProject())) continue;
                if (m.getDueDate() == null) continue;
                GoogleEventPayload payload = eventMapper.mapMilestone(m, tz, false);
                if (payload == null) continue;
                items.add(GoogleCalendarQuickLinkDto.builder()
                        .entityType("MILESTONE")
                        .entityId(m.getId().toString())
                        .title(payload.summary())
                        .dateLabel(m.getDueDate().toString())
                        .timeLabel("All day")
                        .allDay(true)
                        .subtitle(m.getProject() != null ? m.getProject().getName() : "Milestone")
                        .googleCalendarUrl(eventMapper.buildGoogleCalendarWebUrl(payload))
                        .brickUrl(payload.sourceUrl())
                        .build());
            }
        }

        if (matchesQuickFilter(filter, "TASK")) {
            for (Task t : taskRepository.findByOrganizationId(orgId)) {
                if (!canUserSyncTask(userCtx, t)) continue;
                LocalDate date = t.getDueDate() != null ? t.getDueDate() : t.getStartDate();
                if (date == null) continue;
                GoogleEventPayload payload = eventMapper.mapTask(t, tz, false);
                if (payload == null) continue;
                items.add(GoogleCalendarQuickLinkDto.builder()
                        .entityType("TASK")
                        .entityId(t.getId().toString())
                        .title(payload.summary())
                        .dateLabel(date.toString())
                        .timeLabel("All day")
                        .allDay(true)
                        .subtitle(t.getProject() != null ? t.getProject().getName() : "Task")
                        .googleCalendarUrl(eventMapper.buildGoogleCalendarWebUrl(payload))
                        .brickUrl(payload.sourceUrl())
                        .build());
            }
        }

        if (matchesQuickFilter(filter, "LEAVE")) {
            for (AttendanceRecord leave : attendanceRepository.findByOrganizationIdAndEmployeeIdAndStatus(
                    orgId, userCtx.user().getId(), AttendanceStatus.ON_LEAVE)) {
                if (leave.getAttendanceDate() == null) continue;
                GoogleEventPayload payload = eventMapper.mapLeave(leave, tz);
                if (payload == null) continue;
                items.add(GoogleCalendarQuickLinkDto.builder()
                        .entityType("LEAVE")
                        .entityId(leave.getId().toString())
                        .title(payload.summary())
                        .dateLabel(leave.getAttendanceDate().toString())
                        .timeLabel("All day")
                        .allDay(true)
                        .subtitle("Approved Leave")
                        .googleCalendarUrl(eventMapper.buildGoogleCalendarWebUrl(payload))
                        .brickUrl(payload.sourceUrl())
                        .build());
            }
        }

        items.sort(Comparator.comparing(GoogleCalendarQuickLinkDto::getDateLabel)
                .thenComparing(GoogleCalendarQuickLinkDto::getTitle, String.CASE_INSENSITIVE_ORDER));
        return items;
    }

    private boolean matchesQuickFilter(String filter, String... acceptedTypes) {
        if ("ALL".equals(filter) || filter.isBlank()) {
            return true;
        }
        if ("MEETING".equals(filter)) {
            for (String t : acceptedTypes) {
                if ("MEETING".equals(t) || "TEAM_EVENT".equals(t) || "PERSONAL_EVENT".equals(t) || "DEPARTMENT_EVENT".equals(t)) {
                    return true;
                }
            }
        }
        for (String t : acceptedTypes) {
            if (filter.equals(t)) {
                return true;
            }
        }
        return false;
    }

    private String resolveEffectiveTimeZone(String timeZone) {
        if (timeZone != null && !timeZone.isBlank()) {
            try {
                return ZoneId.of(timeZone.trim()).getId();
            } catch (Exception ignored) {}
        }
        return ZoneId.systemDefault().getId();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onDomainSyncEvent(CalendarSyncDomainEvent event) {
        if (event == null || event.organizationId() == null || event.entityType() == null || event.entityId() == null) {
            return;
        }
        List<CalendarIntegration> activeIntegrations = integrationRepository
                .findByOrganizationIdAndConnectionStatus(event.organizationId(), IntegrationConnectionStatus.CONNECTED);
        if (activeIntegrations.isEmpty()) {
            return;
        }

        for (CalendarIntegration integration : activeIntegrations) {
            try {
                CalendarSyncSettings settings = syncSettingsRepository.findByIntegrationId(integration.getId()).orElse(null);
                if (settings == null || !settings.isAutoSyncEnabled()) {
                    continue;
                }
                if (settings.getSyncDirection() == SyncDirection.PULL) {
                    continue;
                }
                if (!isEntityTypeEnabled(settings, event.entityType())) {
                    continue;
                }
                Optional<AccessContext> ctxOpt = accessService.findContextForUser(integration.getOrganization(), integration.getUser());
                if (ctxOpt.isEmpty()) {
                    continue;
                }
                ExternalCalendar targetCal = resolvePublishTargetCalendar(integration);
                if (targetCal == null) {
                    continue;
                }
                String token = oauthService.getValidAccessToken(integration);
                SyncStats stats = new SyncStats();
                if (event.deleted()) {
                    handleEntityDeletion(integration, settings, event.entityType(), event.entityId(), targetCal, token, stats);
                } else {
                    pushSingleEntityById(integration, ctxOpt.get(), settings, event.entityType(), event.entityId(), targetCal, token, stats);
                }
                integration.setLastSyncedAt(Instant.now());
                integrationRepository.save(integration);
            } catch (Exception ex) {
                log.warn("Auto-sync skipped/failed for integration {}: {}", integration.getId(), ex.getMessage());
                recordLog(integration, "AUTO_SYNC", event.entityType(), event.entityId(), null, SyncStatus.FAILED, ex.getMessage());
            }
        }
    }

    @Transactional
    public void handleWebhookNotification(String channelId, String resourceId, String channelToken, String resourceState) {
        if (channelId == null || channelId.isBlank()) {
            throw new BadRequestException("Missing X-Goog-Channel-ID header");
        }
        CalendarSyncState state = syncStateRepository.findByChannelId(channelId)
                .orElseThrow(() -> new BadRequestException("Unknown Google Calendar webhook channel: " + channelId));

        if (state.getChannelToken() == null || state.getChannelToken().isBlank()
                || channelToken == null || !Objects.equals(state.getChannelToken(), channelToken)) {
            throw new BadRequestException("Invalid webhook verification token");
        }
        if (state.getChannelResourceId() != null && !state.getChannelResourceId().isBlank()
                && !Objects.equals(state.getChannelResourceId(), resourceId)) {
            throw new BadRequestException("Invalid webhook resource ID");
        }
        if (state.getChannelExpiresAt() != null && state.getChannelExpiresAt().isBefore(Instant.now())) {
            throw new BadRequestException("Google Calendar webhook channel expired");
        }
        if ("sync".equalsIgnoreCase(resourceState)) {
            return;
        }
        CalendarIntegration integration = state.getIntegration();
        if (integration.getConnectionStatus() != IntegrationConnectionStatus.CONNECTED) {
            return;
        }
        CalendarSyncSettings settings = syncSettingsRepository.findByIntegrationId(integration.getId()).orElse(null);
        if (settings == null || settings.getSyncDirection() == SyncDirection.PUSH) {
            return;
        }
        String accessToken = oauthService.getValidAccessToken(integration);
        ExternalCalendar cal = externalCalendarRepository
                .findByIntegrationIdAndExternalCalendarId(integration.getId(), state.getExternalCalendarId())
                .orElse(null);
        if (cal != null) {
            SyncStats stats = new SyncStats();
            pullCalendarIncremental(integration, cal, accessToken, false, stats);
            integration.setLastSyncedAt(Instant.now());
            integrationRepository.save(integration);
        }
    }

    private void pushAllAuthorizedEntities(
            CalendarIntegration integration,
            AccessContext userCtx,
            CalendarSyncSettings settings,
            ExternalCalendar targetCal,
            String accessToken,
            SyncStats stats) {
        UUID orgId = userCtx.organization().getId();
        String tz = targetCal.getCalendarTimezone();

        if (settings.isSyncProjects()) {
            for (Project p : projectRepository.findByOrganizationIdWithDetails(orgId)) {
                if (!accessService.canViewProject(userCtx, p)) continue;
                if (p.getStatus() == ProjectStatus.CANCELLED) {
                    handleEntityDeletion(integration, settings, SyncEntityType.PROJECT, p.getId(), targetCal, accessToken, stats);
                    continue;
                }
                if (p.getDueDate() == null && p.getStartDate() == null) continue;
                GoogleEventPayload payload = eventMapper.mapProject(p, tz, settings.isMinimalDescriptions());
                upsertExternalEvent(integration, SyncEntityType.PROJECT, p.getId(), targetCal, accessToken, payload, stats);
            }
        }

        if (settings.isSyncTasks()) {
            for (Task t : taskRepository.findByOrganizationId(orgId)) {
                if (!canUserSyncTask(userCtx, t)) continue;
                if (t.getDueDate() == null && t.getStartDate() == null) continue;
                GoogleEventPayload payload = eventMapper.mapTask(t, tz, settings.isMinimalDescriptions());
                upsertExternalEvent(integration, SyncEntityType.TASK, t.getId(), targetCal, accessToken, payload, stats);
            }
        }

        if (settings.isSyncMilestones()) {
            for (ProjectMilestone m : milestoneRepository.findByOrganizationIdOrderByDueDateAsc(orgId)) {
                if (m.getProject() != null && !accessService.canViewProject(userCtx, m.getProject())) continue;
                if (m.getDueDate() == null) continue;
                GoogleEventPayload payload = eventMapper.mapMilestone(m, tz, settings.isMinimalDescriptions());
                upsertExternalEvent(integration, SyncEntityType.MILESTONE, m.getId(), targetCal, accessToken, payload, stats);
            }
        }

        if (settings.isSyncMeetings() || settings.isSyncTeamEvents() || settings.isSyncPersonalEvents()) {
            for (CalendarEvent ce : calendarEventRepository.findByOrganizationIdOrderByEventDateAscStartTimeAsc(orgId)) {
                if (ce.isExternalEvent()) continue; // Never echo imported external Google events back to Google
                SyncEntityType type = classifyCalendarEvent(ce);
                if (!isEntityTypeEnabled(settings, type)) continue;
                if (ce.getUser() != null && !Objects.equals(ce.getUser().getId(), userCtx.user().getId())
                        && "personal".equalsIgnoreCase(ce.getCategory())) {
                    continue;
                }
                GoogleEventPayload payload = eventMapper.mapCalendarEvent(ce, type, tz, settings.isMinimalDescriptions());
                upsertExternalEvent(integration, type, ce.getId(), targetCal, accessToken, payload, stats);
            }
        }

        if (settings.isSyncLeave()) {
            for (AttendanceRecord leave : attendanceRepository.findByOrganizationIdAndEmployeeIdAndStatus(
                    orgId, userCtx.user().getId(), AttendanceStatus.ON_LEAVE)) {
                GoogleEventPayload payload = eventMapper.mapLeave(leave, tz);
                upsertExternalEvent(integration, SyncEntityType.LEAVE, leave.getId(), targetCal, accessToken, payload, stats);
            }
        }
    }

    private void pushSingleEntityById(
            CalendarIntegration integration,
            AccessContext userCtx,
            CalendarSyncSettings settings,
            SyncEntityType entityType,
            UUID entityId,
            ExternalCalendar targetCal,
            String accessToken,
            SyncStats stats) {
        String tz = targetCal.getCalendarTimezone();
        switch (entityType) {
            case PROJECT -> projectRepository.findByIdAndOrganizationId(entityId, userCtx.organization().getId())
                    .ifPresent(p -> {
                        if (!accessService.canViewProject(userCtx, p)) return;
                        if (p.getStatus() == ProjectStatus.CANCELLED) {
                            handleEntityDeletion(integration, settings, SyncEntityType.PROJECT, p.getId(), targetCal, accessToken, stats);
                            return;
                        }
                        if (p.getDueDate() == null && p.getStartDate() == null) return;
                        upsertExternalEvent(integration, SyncEntityType.PROJECT, p.getId(), targetCal, accessToken,
                                eventMapper.mapProject(p, tz, settings.isMinimalDescriptions()), stats);
                    });
            case TASK -> taskRepository.findById(entityId)
                    .filter(t -> t.getOrganization() != null && Objects.equals(t.getOrganization().getId(), userCtx.organization().getId()))
                    .ifPresent(t -> {
                        if (!canUserSyncTask(userCtx, t)) return;
                        if (t.getDueDate() == null && t.getStartDate() == null) return;
                        upsertExternalEvent(integration, SyncEntityType.TASK, t.getId(), targetCal, accessToken,
                                eventMapper.mapTask(t, tz, settings.isMinimalDescriptions()), stats);
                    });
            case MILESTONE -> milestoneRepository.findById(entityId)
                    .filter(m -> m.getOrganization() != null && Objects.equals(m.getOrganization().getId(), userCtx.organization().getId()))
                    .ifPresent(m -> {
                        if (m.getProject() != null && !accessService.canViewProject(userCtx, m.getProject())) return;
                        if (m.getDueDate() == null) return;
                        upsertExternalEvent(integration, SyncEntityType.MILESTONE, m.getId(), targetCal, accessToken,
                                eventMapper.mapMilestone(m, tz, settings.isMinimalDescriptions()), stats);
                    });
            case MEETING, TEAM_EVENT, PERSONAL_EVENT, DEPARTMENT_EVENT -> calendarEventRepository
                    .findByIdAndOrganizationId(entityId, userCtx.organization().getId())
                    .filter(ce -> !ce.isExternalEvent())
                    .ifPresent(ce -> {
                        SyncEntityType classified = classifyCalendarEvent(ce);
                        if (!isEntityTypeEnabled(settings, classified)) {
                            return;
                        }
                        if ("personal".equalsIgnoreCase(ce.getCategory()) && ce.getUser() != null
                                && !Objects.equals(ce.getUser().getId(), userCtx.user().getId())) {
                            return;
                        }
                        reconcileCategorySyncMapping(integration, entityId, classified, targetCal.getExternalCalendarId());
                        upsertExternalEvent(integration, classified, ce.getId(), targetCal, accessToken,
                                eventMapper.mapCalendarEvent(ce, classified, tz, settings.isMinimalDescriptions()), stats);
                    });
            default -> { /* unsupported or non-push entity */ }
        }
    }

    private void upsertExternalEvent(
            CalendarIntegration integration,
            SyncEntityType entityType,
            UUID entityId,
            ExternalCalendar targetCal,
            String accessToken,
            GoogleEventPayload payload,
            SyncStats stats) {
        if (payload == null) {
            stats.skipped++;
            return;
        }
        String hash = eventMapper.computePayloadHash(payload);
        Optional<CalendarEventSync> existingOpt = eventSyncRepository
                .findByIntegrationIdAndBrickEntityTypeAndBrickEntityIdAndExternalCalendarId(
                        integration.getId(), entityType, entityId, targetCal.getExternalCalendarId());

        if (existingOpt.isPresent()) {
            CalendarEventSync existing = existingOpt.get();
            if (Objects.equals(existing.getPayloadHash(), hash) && existing.getSyncStatus() == SyncStatus.SYNCED) {
                stats.skipped++;
                return;
            }
            try {
                GoogleEventResponse updated = apiClient.updateEvent(
                        accessToken, targetCal.getExternalCalendarId(), existing.getExternalEventId(), payload);
                existing.setPayloadHash(hash);
                existing.setEtag(updated.etag());
                existing.setLastSyncedAt(Instant.now());
                existing.setLastModifiedSource(SyncSource.BRICK);
                existing.setSyncStatus(SyncStatus.SYNCED);
                existing.setLastError(null);
                eventSyncRepository.save(existing);
                stats.updated++;
                recordLog(integration, "UPDATE_GOOGLE_EVENT", entityType, entityId, existing.getExternalEventId(), SyncStatus.SYNCED, null);
            } catch (Exception e) {
                existing.setSyncStatus(SyncStatus.FAILED);
                existing.setLastError(truncate(e.getMessage(), 480));
                eventSyncRepository.save(existing);
                stats.failed++;
                stats.lastError = existing.getLastError();
                recordLog(integration, "UPDATE_GOOGLE_EVENT", entityType, entityId, existing.getExternalEventId(), SyncStatus.FAILED, existing.getLastError());
            }
        } else {
            try {
                GoogleEventResponse created = apiClient.createEvent(accessToken, targetCal.getExternalCalendarId(), payload);
                CalendarEventSync syncRecord = CalendarEventSync.builder()
                        .id(UUID.randomUUID())
                        .organization(integration.getOrganization())
                        .user(integration.getUser())
                        .integration(integration)
                        .brickEntityType(entityType)
                        .brickEntityId(entityId)
                        .externalCalendarId(targetCal.getExternalCalendarId())
                        .externalEventId(created.id())
                        .syncDirection(SyncDirection.PUSH)
                        .lastSyncedAt(Instant.now())
                        .lastModifiedSource(SyncSource.BRICK)
                        .syncStatus(SyncStatus.SYNCED)
                        .etag(created.etag())
                        .payloadHash(hash)
                        .build();
                eventSyncRepository.save(syncRecord);
                stats.created++;
                recordLog(integration, "CREATE_GOOGLE_EVENT", entityType, entityId, created.id(), SyncStatus.SYNCED, null);
            } catch (Exception e) {
                stats.failed++;
                stats.lastError = truncate(e.getMessage(), 480);
                recordLog(integration, "CREATE_GOOGLE_EVENT", entityType, entityId, null, SyncStatus.FAILED, stats.lastError);
            }
        }
    }

    private void handleEntityDeletion(
            CalendarIntegration integration,
            CalendarSyncSettings settings,
            SyncEntityType entityType,
            UUID entityId,
            ExternalCalendar targetCal,
            String accessToken,
            SyncStats stats) {
        List<CalendarEventSync> mappings = new ArrayList<>(eventSyncRepository
                .findByIntegrationIdAndBrickEntityTypeAndBrickEntityId(integration.getId(), entityType, entityId));
        if (entityType == SyncEntityType.MEETING || entityType == SyncEntityType.PERSONAL_EVENT
                || entityType == SyncEntityType.TEAM_EVENT || entityType == SyncEntityType.DEPARTMENT_EVENT) {
            for (SyncEntityType alt : List.of(SyncEntityType.MEETING, SyncEntityType.PERSONAL_EVENT,
                    SyncEntityType.TEAM_EVENT, SyncEntityType.DEPARTMENT_EVENT)) {
                if (alt != entityType) {
                    mappings.addAll(eventSyncRepository.findByIntegrationIdAndBrickEntityTypeAndBrickEntityId(
                            integration.getId(), alt, entityId));
                }
            }
        }
        if (mappings.isEmpty()) return;

        for (CalendarEventSync mapping : mappings) {
            if (!settings.isSyncDeletions()) {
                // Preserve Google event by default per spec
                mapping.setSyncStatus(SyncStatus.SKIPPED);
                eventSyncRepository.save(mapping);
                stats.skipped++;
                continue;
            }
            try {
                apiClient.deleteEvent(accessToken, mapping.getExternalCalendarId(), mapping.getExternalEventId());
                eventSyncRepository.delete(mapping);
                stats.deleted++;
                recordLog(integration, "DELETE_GOOGLE_EVENT", entityType, entityId, mapping.getExternalEventId(), SyncStatus.SYNCED, null);
            } catch (Exception e) {
                stats.failed++;
                stats.lastError = truncate(e.getMessage(), 480);
                recordLog(integration, "DELETE_GOOGLE_EVENT", entityType, entityId, mapping.getExternalEventId(), SyncStatus.FAILED, stats.lastError);
            }
        }
    }

    private void pullSelectedCalendars(
            CalendarIntegration integration,
            CalendarSyncSettings settings,
            String accessToken,
            boolean forceFullPull,
            SyncStats stats) {
        List<ExternalCalendar> selectedCalendars = externalCalendarRepository.findByIntegrationIdAndIsSelectedTrue(integration.getId());
        for (ExternalCalendar cal : selectedCalendars) {
            if (!cal.isSyncEnabled()) continue;
            pullCalendarIncremental(integration, cal, accessToken, forceFullPull, stats);
        }
    }

    private void pullCalendarIncremental(
            CalendarIntegration integration,
            ExternalCalendar cal,
            String accessToken,
            boolean forceFullPull,
            SyncStats stats) {
        CalendarSyncState state = syncStateRepository
                .findByIntegrationIdAndExternalCalendarId(integration.getId(), cal.getExternalCalendarId())
                .orElseGet(() -> CalendarSyncState.builder()
                        .id(UUID.randomUUID())
                        .integration(integration)
                        .externalCalendarId(cal.getExternalCalendarId())
                        .build());

        String syncToken = forceFullPull ? null : state.getSyncToken();
        Instant windowMin = syncToken == null ? Instant.now().minus(30, ChronoUnit.DAYS) : null;
        Instant windowMax = syncToken == null ? Instant.now().plus(180, ChronoUnit.DAYS) : null;
        String pageToken = null;
        String lastNextSyncToken = null;
        boolean expiredRetried = false;

        do {
            GoogleEventsListResult result;
            try {
                result = pageToken == null
                        ? apiClient.listEvents(accessToken, cal.getExternalCalendarId(), syncToken, windowMin, windowMax)
                        : apiClient.listEventsPaged(accessToken, cal.getExternalCalendarId(), syncToken, windowMin, windowMax, pageToken);
            } catch (SyncTokenExpiredException expired) {
                if (expiredRetried) {
                    throw expired;
                }
                expiredRetried = true;
                syncToken = null;
                pageToken = null;
                windowMin = Instant.now().minus(30, ChronoUnit.DAYS);
                windowMax = Instant.now().plus(180, ChronoUnit.DAYS);
                state.setSyncToken(null);
                syncStateRepository.save(state);
                continue;
            }

            if (result != null && result.items() != null) {
                for (GoogleEventResponse ext : result.items()) {
                    if (ext.id() == null || ext.id().isBlank()) continue;
                    // Skip events published by BRICK to prevent duplicate echo loops
                    if (ext.extendedPrivateProperties() != null
                            && "true".equalsIgnoreCase(ext.extendedPrivateProperties().get("brickManaged"))) {
                        stats.skipped++;
                        continue;
                    }
                    if (eventSyncRepository.findByIntegrationIdAndExternalCalendarIdAndExternalEventId(
                            integration.getId(), cal.getExternalCalendarId(), ext.id()).isPresent()) {
                        stats.skipped++;
                        continue;
                    }

                    Optional<CalendarEvent> existingLocal = calendarEventRepository
                            .findByOrganizationIdAndExternalProviderAndExternalCalendarIdAndExternalEventId(
                                    integration.getOrganization().getId(), "GOOGLE", cal.getExternalCalendarId(), ext.id());

                    if ("cancelled".equalsIgnoreCase(ext.status())) {
                        existingLocal.ifPresent(calendarEventRepository::delete);
                        stats.deleted++;
                        continue;
                    }

                    CalendarEvent target = existingLocal.orElseGet(() -> CalendarEvent.builder()
                            .id(UUID.randomUUID())
                            .organization(integration.getOrganization())
                            .user(integration.getUser())
                            .build());

                    if (existingLocal.isPresent() && Objects.equals(target.getExternalEtag(), ext.etag())) {
                        stats.skipped++;
                        continue;
                    }

                    eventMapper.applyGoogleEventToLocal(ext, target, cal.getExternalCalendarId(), cal.getCalendarTimezone());
                    calendarEventRepository.save(target);
                    stats.imported++;
                    recordLog(integration, "IMPORT_GOOGLE_EVENT", null, target.getId(), ext.id(), SyncStatus.SYNCED, null);
                }
            }

            pageToken = result != null ? result.nextPageToken() : null;
            if (result != null && result.nextSyncToken() != null && !result.nextSyncToken().isBlank()) {
                lastNextSyncToken = result.nextSyncToken();
            }
        } while (pageToken != null && !pageToken.isBlank());

        if (lastNextSyncToken != null && !lastNextSyncToken.isBlank()) {
            state.setSyncToken(lastNextSyncToken);
        }
        state.setLastIncrementalSyncAt(Instant.now());
        syncStateRepository.save(state);
    }

    private void reconcileCategorySyncMapping(
            CalendarIntegration integration, UUID entityId, SyncEntityType newType, String externalCalId) {
        if (eventSyncRepository.findByIntegrationIdAndBrickEntityTypeAndBrickEntityIdAndExternalCalendarId(
                integration.getId(), newType, entityId, externalCalId).isPresent()) {
            return;
        }
        for (SyncEntityType alt : List.of(SyncEntityType.MEETING, SyncEntityType.PERSONAL_EVENT,
                SyncEntityType.TEAM_EVENT, SyncEntityType.DEPARTMENT_EVENT)) {
            if (alt == newType) continue;
            Optional<CalendarEventSync> oldMapping = eventSyncRepository
                    .findByIntegrationIdAndBrickEntityTypeAndBrickEntityIdAndExternalCalendarId(
                            integration.getId(), alt, entityId, externalCalId);
            if (oldMapping.isPresent()) {
                CalendarEventSync m = oldMapping.get();
                m.setBrickEntityType(newType);
                eventSyncRepository.save(m);
                return;
            }
        }
    }

    private ExternalCalendar resolvePublishTargetCalendar(CalendarIntegration integration) {
        return externalCalendarRepository.findFirstByIntegrationIdAndIsPublishTargetTrue(integration.getId())
                .or(() -> externalCalendarRepository.findByIntegrationIdAndIsSelectedTrue(integration.getId()).stream().findFirst())
                .or(() -> externalCalendarRepository.findByIntegrationIdOrderByIsPrimaryDescCalendarNameAsc(integration.getId()).stream().findFirst())
                .orElse(null);
    }

    private boolean isEntityTypeEnabled(CalendarSyncSettings s, SyncEntityType type) {
        return switch (type) {
            case PROJECT -> s.isSyncProjects();
            case TASK -> s.isSyncTasks();
            case MILESTONE -> s.isSyncMilestones();
            case MEETING -> s.isSyncMeetings();
            case PERSONAL_EVENT -> s.isSyncPersonalEvents();
            case TEAM_EVENT, DEPARTMENT_EVENT -> s.isSyncTeamEvents();
            case LEAVE -> s.isSyncLeave();
            default -> false;
        };
    }

    private SyncEntityType classifyCalendarEvent(CalendarEvent ce) {
        String cat = ce.getCategory() != null ? ce.getCategory().toLowerCase() : "meeting";
        if (cat.contains("personal")) return SyncEntityType.PERSONAL_EVENT;
        if (cat.contains("team")) return SyncEntityType.TEAM_EVENT;
        if (cat.contains("department")) return SyncEntityType.DEPARTMENT_EVENT;
        return SyncEntityType.MEETING;
    }

    private boolean canUserSyncTask(AccessContext ctx, Task t) {
        if (ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN || ctx.role() == MembershipRole.MANAGER) {
            return true;
        }
        UUID uid = ctx.user().getId();
        if ((t.getAssignee() != null && Objects.equals(t.getAssignee().getId(), uid))
                || (t.getCreator() != null && Objects.equals(t.getCreator().getId(), uid))) {
            return true;
        }
        return t.getProject() != null && accessService.canViewProject(ctx, t.getProject());
    }

    private void recordLog(
            CalendarIntegration integration,
            String op,
            SyncEntityType type,
            UUID entityId,
            String externalEventId,
            SyncStatus status,
            String error) {
        syncLogRepository.save(CalendarSyncLog.builder()
                .id(UUID.randomUUID())
                .organization(integration.getOrganization())
                .integration(integration)
                .operation(op)
                .brickEntityType(type)
                .brickEntityId(entityId)
                .externalEventId(externalEventId)
                .status(status)
                .errorMessage(truncate(error, 480))
                .attemptCount(1)
                .build());
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() > max ? s.substring(0, max) : s;
    }

    private static final class SyncStats {
        int created;
        int updated;
        int deleted;
        int imported;
        int skipped;
        int failed;
        String lastError;
    }
}
