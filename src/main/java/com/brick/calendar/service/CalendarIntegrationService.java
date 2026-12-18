package com.brick.calendar.service;

import com.brick.calendar.dto.*;
import com.brick.calendar.entity.*;
import com.brick.calendar.enums.CalendarProvider;
import com.brick.calendar.enums.IntegrationConnectionStatus;
import com.brick.calendar.enums.SyncDirection;
import com.brick.calendar.repository.*;
import com.brick.common.exception.BadRequestException;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class CalendarIntegrationService {

    private final OrganizationAccessService accessService;
    private final GoogleOAuthService oauthService;
    private final CalendarIntegrationRepository integrationRepository;
    private final ExternalCalendarRepository externalCalendarRepository;
    private final CalendarSyncSettingsRepository syncSettingsRepository;
    private final CalendarEventSyncRepository eventSyncRepository;
    private final CalendarSyncLogRepository syncLogRepository;
    private final CalendarSourceRepository calendarSourceRepository;

    @Transactional(readOnly = true)
    public List<CalendarIntegrationDto> listIntegrations() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Optional<CalendarIntegration> googleOpt = integrationRepository
                .findByOrganizationIdAndUserIdAndProvider(ctx.organization().getId(), ctx.user().getId(), CalendarProvider.GOOGLE);

        boolean oauthConfigured = oauthService.getOAuthAppConfigStatus().isConfigured();
        CalendarIntegrationDto googleDto;
        if (googleOpt.isPresent()) {
            CalendarIntegration gi = googleOpt.get();
            List<ExternalCalendarDto> calendars = externalCalendarRepository
                    .findByIntegrationIdOrderByIsPrimaryDescCalendarNameAsc(gi.getId())
                    .stream().map(this::toExternalCalendarDto).toList();
            CalendarSyncSettingsDto settingsDto = syncSettingsRepository.findByIntegrationId(gi.getId())
                    .map(this::toSettingsDto)
                    .orElseGet(this::defaultSettingsDto);
            googleDto = CalendarIntegrationDto.builder()
                    .id(gi.getId().toString())
                    .provider("GOOGLE")
                    .displayName("Google Calendar")
                    .accountEmail(gi.getAccountEmail())
                    .connectionStatus(gi.getConnectionStatus().name())
                    .available(true)
                    .recommended(true)
                    .oauthConfigured(oauthConfigured)
                    .connectedAt(gi.getConnectedAt())
                    .lastSyncedAt(gi.getLastSyncedAt())
                    .lastError(gi.getLastError())
                    .calendars(calendars)
                    .settings(settingsDto)
                    .build();
        } else {
            googleDto = CalendarIntegrationDto.builder()
                    .provider("GOOGLE")
                    .displayName("Google Calendar")
                    .connectionStatus(IntegrationConnectionStatus.DISCONNECTED.name())
                    .available(true)
                    .recommended(true)
                    .oauthConfigured(oauthConfigured)
                    .calendars(List.of())
                    .settings(defaultSettingsDto())
                    .build();
        }

        CalendarIntegrationDto outlookDto = CalendarIntegrationDto.builder()
                .provider("MICROSOFT")
                .displayName("Microsoft Outlook")
                .connectionStatus("COMING_LATER")
                .available(false)
                .recommended(false)
                .oauthConfigured(false)
                .calendars(List.of())
                .build();

        CalendarIntegrationDto appleDto = CalendarIntegrationDto.builder()
                .provider("APPLE")
                .displayName("Apple Calendar")
                .connectionStatus("COMING_LATER")
                .available(false)
                .recommended(false)
                .oauthConfigured(false)
                .calendars(List.of())
                .build();

        return List.of(googleDto, outlookDto, appleDto);
    }

    @Transactional
    public List<ExternalCalendarDto> listGoogleCalendars(boolean refreshFromRemote) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        CalendarIntegration integration = requireGoogleIntegration(ctx);
        if (refreshFromRemote && integration.getConnectionStatus() == IntegrationConnectionStatus.CONNECTED) {
            String token = oauthService.getValidAccessToken(integration);
            return oauthService.syncExternalCalendarsList(integration, token)
                    .stream().map(this::toExternalCalendarDto).toList();
        }
        return externalCalendarRepository
                .findByIntegrationIdOrderByIsPrimaryDescCalendarNameAsc(integration.getId())
                .stream().map(this::toExternalCalendarDto).toList();
    }

    @Transactional
    public List<ExternalCalendarDto> selectGoogleCalendars(SelectExternalCalendarsRequestDto request) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        CalendarIntegration integration = requireGoogleIntegration(ctx);

        List<ExternalCalendar> existing = externalCalendarRepository
                .findByIntegrationIdOrderByIsPrimaryDescCalendarNameAsc(integration.getId());
        if (existing.isEmpty()) {
            throw new BadRequestException("No Google calendars discovered yet; connect Google Calendar first");
        }

        Map<String, SelectExternalCalendarsRequestDto.CalendarSelectionItem> updatesById = new HashMap<>();
        if (request != null && request.getCalendars() != null) {
            for (var item : request.getCalendars()) {
                if (item.getExternalCalendarId() != null) {
                    updatesById.put(item.getExternalCalendarId(), item);
                }
            }
        }

        String publishCalId = request != null ? request.getPublishCalendarId() : null;
        for (ExternalCalendar cal : existing) {
            var item = updatesById.get(cal.getExternalCalendarId());
            if (item != null) {
                if (item.getSelected() != null) cal.setSelected(item.getSelected());
                if (item.getVisible() != null) cal.setVisible(item.getVisible());
                if (item.getSyncEnabled() != null) cal.setSyncEnabled(item.getSyncEnabled());
                if (item.getColorHex() != null && !item.getColorHex().isBlank()) cal.setColorHex(item.getColorHex().trim());
            }
            if (publishCalId != null && !publishCalId.isBlank()) {
                boolean isTarget = publishCalId.equals(cal.getExternalCalendarId());
                cal.setPublishTarget(isTarget);
                if (isTarget) {
                    cal.setSelected(true);
                    cal.setSyncEnabled(true);
                }
            }
            externalCalendarRepository.save(cal);
        }

        calendarSourceRepository.findByOrganizationIdAndCode(ctx.organization().getId(), "google")
                .ifPresent(src -> {
                    boolean anyVisibleForUser = existing.stream().anyMatch(c -> c.isSelected() && c.isVisible());
                    boolean anyVisibleInOrg = anyVisibleForUser || integrationRepository
                            .findByOrganizationIdAndConnectionStatus(ctx.organization().getId(), IntegrationConnectionStatus.CONNECTED)
                            .stream()
                            .filter(gi -> !Objects.equals(gi.getId(), integration.getId()))
                            .anyMatch(gi -> externalCalendarRepository.findByIntegrationIdOrderByIsPrimaryDescCalendarNameAsc(gi.getId())
                                    .stream().anyMatch(c -> c.isSelected() && c.isVisible()));
                    src.setIsActive(anyVisibleInOrg);
                    existing.stream().filter(ExternalCalendar::isPublishTarget).findFirst()
                            .ifPresent(target -> src.setColorDot(target.getColorHex()));
                    calendarSourceRepository.save(src);
                });

        return externalCalendarRepository
                .findByIntegrationIdOrderByIsPrimaryDescCalendarNameAsc(integration.getId())
                .stream().map(this::toExternalCalendarDto).toList();
    }

    @Transactional(readOnly = true)
    public CalendarSyncSettingsDto getSyncSettings() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        return integrationRepository
                .findByOrganizationIdAndUserIdAndProvider(ctx.organization().getId(), ctx.user().getId(), CalendarProvider.GOOGLE)
                .flatMap(gi -> syncSettingsRepository.findByIntegrationId(gi.getId()))
                .map(this::toSettingsDto)
                .orElseGet(this::defaultSettingsDto);
    }

    @Transactional
    public CalendarSyncSettingsDto updateSyncSettings(UpdateCalendarSyncSettingsRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        CalendarIntegration integration = requireGoogleIntegration(ctx);
        CalendarSyncSettings settings = syncSettingsRepository.findByIntegrationId(integration.getId())
                .orElseGet(() -> CalendarSyncSettings.builder()
                        .id(UUID.randomUUID())
                        .integration(integration)
                        .build());

        if (req.getSyncProjects() != null) settings.setSyncProjects(req.getSyncProjects());
        if (req.getSyncTasks() != null) settings.setSyncTasks(req.getSyncTasks());
        if (req.getSyncMilestones() != null) settings.setSyncMilestones(req.getSyncMilestones());
        if (req.getSyncMeetings() != null) settings.setSyncMeetings(req.getSyncMeetings());
        if (req.getSyncPersonalEvents() != null) settings.setSyncPersonalEvents(req.getSyncPersonalEvents());
        if (req.getSyncLeave() != null) settings.setSyncLeave(req.getSyncLeave());
        if (req.getSyncTeamEvents() != null) settings.setSyncTeamEvents(req.getSyncTeamEvents());
        if (req.getSyncDeletions() != null) settings.setSyncDeletions(req.getSyncDeletions());
        if (req.getMinimalDescriptions() != null) settings.setMinimalDescriptions(req.getMinimalDescriptions());
        if (req.getAutoSyncEnabled() != null) settings.setAutoSyncEnabled(req.getAutoSyncEnabled());
        if (req.getSyncDirection() != null && !req.getSyncDirection().isBlank()) {
            try {
                settings.setSyncDirection(SyncDirection.valueOf(req.getSyncDirection().trim().toUpperCase()));
            } catch (IllegalArgumentException e) {
                throw new BadRequestException("Invalid sync direction: " + req.getSyncDirection());
            }
        }
        return toSettingsDto(syncSettingsRepository.save(settings));
    }

    @Transactional(readOnly = true)
    public CalendarSyncStatusDto getSyncStatus() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Optional<CalendarIntegration> googleOpt = integrationRepository
                .findByOrganizationIdAndUserIdAndProvider(ctx.organization().getId(), ctx.user().getId(), CalendarProvider.GOOGLE);
        if (googleOpt.isEmpty()) {
            return CalendarSyncStatusDto.builder()
                    .connectionStatus(IntegrationConnectionStatus.DISCONNECTED.name())
                    .syncDirection(SyncDirection.PUSH.name())
                    .recentLogs(List.of())
                    .build();
        }
        CalendarIntegration gi = googleOpt.get();
        String direction = syncSettingsRepository.findByIntegrationId(gi.getId())
                .map(s -> s.getSyncDirection().name())
                .orElse(SyncDirection.PUSH.name());
        long mappedCount = eventSyncRepository.countByIntegrationId(gi.getId());
        int selectedCals = externalCalendarRepository.findByIntegrationIdAndIsSelectedTrue(gi.getId()).size();
        List<CalendarSyncLogDto> logs = syncLogRepository.findTop30ByIntegrationIdOrderByCreatedAtDesc(gi.getId())
                .stream()
                .map(l -> CalendarSyncLogDto.builder()
                        .id(l.getId().toString())
                        .operation(l.getOperation())
                        .brickEntityType(l.getBrickEntityType() != null ? l.getBrickEntityType().name() : null)
                        .brickEntityId(l.getBrickEntityId() != null ? l.getBrickEntityId().toString() : null)
                        .externalEventId(l.getExternalEventId())
                        .status(l.getStatus().name())
                        .errorMessage(l.getErrorMessage())
                        .attemptCount(l.getAttemptCount())
                        .createdAt(l.getCreatedAt())
                        .build())
                .toList();

        return CalendarSyncStatusDto.builder()
                .connectionStatus(gi.getConnectionStatus().name())
                .accountEmail(gi.getAccountEmail())
                .syncDirection(direction)
                .lastSyncedAt(gi.getLastSyncedAt())
                .lastError(gi.getLastError())
                .totalMappedEvents(mappedCount)
                .selectedCalendarsCount(selectedCals)
                .recentLogs(logs)
                .build();
    }

    public CalendarIntegration requireGoogleIntegration(AccessContext ctx) {
        return integrationRepository
                .findByOrganizationIdAndUserIdAndProvider(ctx.organization().getId(), ctx.user().getId(), CalendarProvider.GOOGLE)
                .orElseThrow(() -> new BadRequestException("Google Calendar is not connected for this user"));
    }

    private ExternalCalendarDto toExternalCalendarDto(ExternalCalendar cal) {
        return ExternalCalendarDto.builder()
                .id(cal.getId().toString())
                .externalCalendarId(cal.getExternalCalendarId())
                .calendarName(cal.getCalendarName())
                .calendarTimezone(cal.getCalendarTimezone())
                .colorHex(cal.getColorHex())
                .primary(cal.isPrimary())
                .selected(cal.isSelected())
                .publishTarget(cal.isPublishTarget())
                .syncEnabled(cal.isSyncEnabled())
                .visible(cal.isVisible())
                .build();
    }

    private CalendarSyncSettingsDto toSettingsDto(CalendarSyncSettings s) {
        return CalendarSyncSettingsDto.builder()
                .syncProjects(s.isSyncProjects())
                .syncTasks(s.isSyncTasks())
                .syncMilestones(s.isSyncMilestones())
                .syncMeetings(s.isSyncMeetings())
                .syncPersonalEvents(s.isSyncPersonalEvents())
                .syncLeave(s.isSyncLeave())
                .syncTeamEvents(s.isSyncTeamEvents())
                .syncDirection(s.getSyncDirection().name())
                .syncDeletions(s.isSyncDeletions())
                .minimalDescriptions(s.isMinimalDescriptions())
                .autoSyncEnabled(s.isAutoSyncEnabled())
                .updatedAt(s.getUpdatedAt())
                .build();
    }

    private CalendarSyncSettingsDto defaultSettingsDto() {
        return CalendarSyncSettingsDto.builder()
                .syncProjects(true)
                .syncTasks(true)
                .syncMilestones(true)
                .syncMeetings(true)
                .syncPersonalEvents(false)
                .syncLeave(false)
                .syncTeamEvents(true)
                .syncDirection(SyncDirection.PUSH.name())
                .syncDeletions(false)
                .minimalDescriptions(true)
                .autoSyncEnabled(true)
                .build();
    }
}
