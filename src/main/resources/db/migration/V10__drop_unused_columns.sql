ALTER TABLE organizations DROP COLUMN IF EXISTS industry_other;

ALTER TABLE organization_addresses
    DROP COLUMN IF EXISTS billing_address,
    DROP COLUMN IF EXISTS billing_address_line2,
    DROP COLUMN IF EXISTS billing_city,
    DROP COLUMN IF EXISTS billing_state,
    DROP COLUMN IF EXISTS billing_postal_code,
    DROP COLUMN IF EXISTS billing_country;

ALTER TABLE calendar_commitments
    DROP COLUMN IF EXISTS commitment_date,
    DROP COLUMN IF EXISTS display_order;

ALTER TABLE calendar_integrations DROP COLUMN IF EXISTS provider_account_id;
ALTER TABLE calendar_needs_scheduling DROP COLUMN IF EXISTS is_resolved;
ALTER TABLE calendar_team_availability DROP COLUMN IF EXISTS display_order;
ALTER TABLE daily_updates DROP COLUMN IF EXISTS autosave_enabled;
ALTER TABLE daily_update_reminders DROP COLUMN IF EXISTS delivered_at;

ALTER TABLE employee_transfers
    DROP COLUMN IF EXISTS affected_teams_json,
    DROP COLUMN IF EXISTS affected_projects_json,
    DROP COLUMN IF EXISTS approved_by_id;

ALTER TABLE project_milestones DROP COLUMN IF EXISTS planned_start_date;
ALTER TABLE workspace_integrations DROP COLUMN IF EXISTS connection_details;
ALTER TABLE team_transfers DROP COLUMN IF EXISTS consequences_json;
