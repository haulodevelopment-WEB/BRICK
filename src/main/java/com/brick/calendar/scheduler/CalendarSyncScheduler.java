package com.brick.calendar.scheduler;

import com.brick.calendar.entity.CalendarIntegration;
import com.brick.calendar.entity.CalendarSyncSettings;
import com.brick.calendar.enums.IntegrationConnectionStatus;
import com.brick.calendar.repository.CalendarIntegrationRepository;
import com.brick.calendar.repository.CalendarSyncSettingsRepository;
import com.brick.calendar.service.CalendarSyncService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class CalendarSyncScheduler {

    private final CalendarIntegrationRepository integrationRepository;
    private final CalendarSyncSettingsRepository syncSettingsRepository;
    private final CalendarSyncService syncService;

    @Scheduled(fixedDelayString = "300000", initialDelayString = "120000")
    public void reconcileConnectedCalendars() {
        List<CalendarIntegration> active = integrationRepository
                .findByConnectionStatus(IntegrationConnectionStatus.CONNECTED);
        for (CalendarIntegration integration : active) {
            try {
                CalendarSyncSettings settings = syncSettingsRepository
                        .findByIntegrationId(integration.getId())
                        .orElse(null);
                if (settings != null && !settings.isAutoSyncEnabled()) {
                    continue;
                }
                syncService.syncIntegrationById(integration.getId(), false);
            } catch (Exception ex) {
                log.warn("Scheduled Google Calendar reconciliation failed for integration {}: {}",
                        integration.getId(), ex.getMessage());
            }
        }
    }
}
