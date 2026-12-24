-- Phase 5: Privacy flag for personal daily check-ins surviving PERSONAL -> ORGANIZATION conversion
-- + DB-level deduplication index for multi-instance daily check-in reminders.
ALTER TABLE daily_updates
    ADD COLUMN IF NOT EXISTS personal_checkin BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX IF NOT EXISTS idx_daily_updates_personal_checkin
    ON daily_updates (organization_id, user_id, update_date DESC)
    WHERE personal_checkin = TRUE;

CREATE UNIQUE INDEX IF NOT EXISTS uq_inbox_items_checkin_dedupe
    ON inbox_items (organization_id, user_id, event_id, notification_type)
    WHERE notification_type = 'DAILY_CHECKIN_REMINDER' AND event_id IS NOT NULL;
