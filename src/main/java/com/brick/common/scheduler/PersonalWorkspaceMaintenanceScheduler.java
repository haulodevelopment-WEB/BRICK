package com.brick.common.scheduler;

import com.brick.checkin.service.PersonalCheckinService;
import com.brick.checklist.service.ChecklistService;
import com.brick.note.service.NoteService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Shared idempotent maintenance scheduler for personal workspace housekeeping.
 * Phase 2: purges soft-deleted notes older than 30 days.
 * Phase 3: adds recurring checklist reset backstop and 30-day checklist purge.
 */
@Component
@ConditionalOnProperty(name = "brick.scheduler.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class PersonalWorkspaceMaintenanceScheduler {

    private static final int TRASH_RETENTION_DAYS = 30;

    private final NoteService noteService;
    private final ChecklistService checklistService;

    @Autowired(required = false)
    private PersonalCheckinService checkinService;

    @Scheduled(cron = "${brick.maintenance.purge-cron:0 15 3 * * *}")
    public int purgeExpiredTrash() {
        Instant cutoff = Instant.now().minus(TRASH_RETENTION_DAYS, ChronoUnit.DAYS);
        int purgedNotes = noteService.purgeDeletedOlderThan(cutoff);
        int purgedChecklists = checklistService.purgeDeletedOlderThan(cutoff);
        if (purgedNotes > 0 || purgedChecklists > 0) {
            log.info("Purged {} note(s) and {} checklist(s) soft-deleted before {}", purgedNotes, purgedChecklists, cutoff);
        }
        return purgedNotes + purgedChecklists;
    }

    @Scheduled(cron = "${brick.maintenance.checklist-reset-cron:0 5 * * * *}")
    public int runDueChecklistResets() {
        int resetCount = checklistService.resetAllDueRecurringChecklists();
        if (resetCount > 0) {
            log.info("Reset {} recurring checklist(s) via scheduled backstop", resetCount);
        }
        return resetCount;
    }

    @Scheduled(cron = "${brick.maintenance.checkin-reminder-cron:0 * * * * *}")
    public int runDueCheckinReminders() {
        if (checkinService == null) {
            return 0;
        }
        int sent = checkinService.dispatchDueCheckinReminders();
        if (sent > 0) {
            log.info("Dispatched {} personal daily check-in reminder(s)", sent);
        }
        return sent;
    }
}
