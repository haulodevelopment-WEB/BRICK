-- Phase 3: Checklists module (standalone recurring routines, history runs, 30-day soft delete)
-- plus user_preferences.welcome_checklist_dismissed for GET/POST /api/checklists/welcome.
ALTER TABLE user_preferences
    ADD COLUMN IF NOT EXISTS welcome_checklist_dismissed BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE checklists (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    owner_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(200) NOT NULL,
    description VARCHAR(1000),
    project_id UUID REFERENCES projects(id) ON DELETE SET NULL,
    recurrence VARCHAR(20) NOT NULL DEFAULT 'NONE' CHECK (recurrence IN ('NONE','DAILY','WEEKLY','MONTHLY')),
    pinned BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','ARCHIVED')),
    last_reset_date DATE,
    deleted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_checklists_owner_list ON checklists (organization_id, owner_user_id, deleted_at, status, pinned);
CREATE INDEX idx_checklists_project ON checklists (project_id) WHERE project_id IS NOT NULL;
CREATE INDEX idx_checklists_deleted_at ON checklists (deleted_at) WHERE deleted_at IS NOT NULL;
CREATE INDEX idx_checklists_recurring ON checklists (recurrence, status, last_reset_date) WHERE deleted_at IS NULL AND recurrence <> 'NONE';

CREATE TABLE checklist_items (
    id UUID PRIMARY KEY,
    checklist_id UUID NOT NULL REFERENCES checklists(id) ON DELETE CASCADE,
    text VARCHAR(300) NOT NULL,
    done BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    due_date DATE,
    converted_task_id UUID REFERENCES tasks(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_checklist_items_list ON checklist_items (checklist_id, sort_order);

CREATE TABLE checklist_runs (
    id UUID PRIMARY KEY,
    checklist_id UUID NOT NULL REFERENCES checklists(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    owner_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    run_date DATE NOT NULL,
    total_items INTEGER NOT NULL,
    completed_items INTEGER NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_checklist_runs_day UNIQUE (checklist_id, run_date)
);
CREATE INDEX idx_checklist_runs_owner ON checklist_runs (organization_id, owner_user_id, run_date DESC);
