-- Phase 4a: Manual Time Log start/end times and Today dashboard preferences
ALTER TABLE time_entries
    ADD COLUMN IF NOT EXISTS start_time TIME,
    ADD COLUMN IF NOT EXISTS end_time TIME;

ALTER TABLE user_preferences
    ADD COLUMN IF NOT EXISTS review_nudge_days INTEGER NOT NULL DEFAULT 3,
    ADD COLUMN IF NOT EXISTS welcome_checklist_dismissed BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS weekly_review_dismissed_week VARCHAR(10);

CREATE INDEX IF NOT EXISTS idx_time_entries_user_date
    ON time_entries (organization_id, user_id, entry_date);
