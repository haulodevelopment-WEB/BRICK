-- Phase 1a: Add workspace working hours columns to workspace_settings
-- so PUT /api/me/workspace-settings can persist workspaceName, timezone, and working hours.
ALTER TABLE workspace_settings
    ADD COLUMN IF NOT EXISTS working_hours_start VARCHAR(5) NOT NULL DEFAULT '09:00',
    ADD COLUMN IF NOT EXISTS working_hours_end VARCHAR(5) NOT NULL DEFAULT '18:00';
