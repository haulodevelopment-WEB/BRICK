-- Phase 4b: Optional personal daily check-in preferences
ALTER TABLE user_preferences
    ADD COLUMN IF NOT EXISTS daily_checkin_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS daily_checkin_reminder_time VARCHAR(5) NOT NULL DEFAULT '17:00';
