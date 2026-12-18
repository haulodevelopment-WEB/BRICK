package com.brick.inbox.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "brick.scheduler.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class DeadlineReminderScheduler {

    private final DeadlineReminderService deadlineReminderService;

    @Scheduled(fixedDelay = 60000)
    public void runReminderSweep() {
        try {
            int sent = deadlineReminderService.processDueReminders();
            if (sent > 0) {
                log.debug("Dispatched {} scheduled deadline reminders", sent);
            }
        } catch (Exception ex) {
            log.warn("Deadline reminder sweep skipped due to error: {}", ex.getMessage());
        }
    }
}
