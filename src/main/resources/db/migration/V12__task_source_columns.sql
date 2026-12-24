-- Phase 1b: Add task source tracking columns for checklist/note/meeting/check-in origin links.
ALTER TABLE tasks
    ADD COLUMN IF NOT EXISTS source_type VARCHAR(30),
    ADD COLUMN IF NOT EXISTS source_id UUID;

CREATE INDEX IF NOT EXISTS idx_tasks_source ON tasks (organization_id, source_type, source_id);
