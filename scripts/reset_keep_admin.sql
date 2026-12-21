-- ==============================================================================
-- BRICK — Reset Workspace Data While Preserving Only the Configured Admin User
-- Usage:
--   PGOPTIONS="-c brick.admin_email=<admin-email>" psql -h <host> -U <user> -d <db> -f scripts/reset_keep_admin.sql
-- Safe, dependency-ordered cleanup inside an explicit transaction.
-- ==============================================================================
BEGIN;

DO $$
DECLARE
    v_admin_email   TEXT := LOWER(TRIM(COALESCE(NULLIF(current_setting('brick.admin_email', true), ''), '')));
    v_admin_user_id UUID;
    v_admin_org_id  UUID;
BEGIN
    IF v_admin_email = '' THEN
        RAISE EXCEPTION 'Aborting reset: brick.admin_email setting is required (e.g. PGOPTIONS="-c brick.admin_email=you@example.com").';
    END IF;

    SELECT id INTO v_admin_user_id
    FROM users
    WHERE LOWER(email) = v_admin_email
    LIMIT 1;

    IF v_admin_user_id IS NULL THEN
        RAISE EXCEPTION 'Aborting reset: required user % was not found in users.', v_admin_email;
    END IF;

    SELECT organization_id INTO v_admin_org_id
    FROM organization_memberships
    WHERE user_id = v_admin_user_id
      AND status = 'ACTIVE'
    ORDER BY created_at ASC
    LIMIT 1;

    IF v_admin_org_id IS NULL THEN
        RAISE EXCEPTION 'Aborting reset: % does not have an active organization membership.', v_admin_email;
    END IF;

    -- 1. Meetings & Comments domain
    DELETE FROM meeting_reschedule_requests;
    DELETE FROM meeting_reminders;
    DELETE FROM meeting_agenda_items;
    DELETE FROM meeting_attachments;
    DELETE FROM meeting_activity;
    DELETE FROM meeting_invitation_history;
    DELETE FROM meeting_comment_recipients;
    DELETE FROM meeting_comments;
    DELETE FROM meeting_mentions;
    DELETE FROM meeting_participants;
    DELETE FROM meetings;

    -- 2. Personal Inbox & Messages domain
    DELETE FROM personal_message_attachments;
    DELETE FROM personal_message_request_history;
    DELETE FROM personal_message_requests;
    DELETE FROM personal_messages;
    DELETE FROM personal_conversation_members;
    DELETE FROM personal_conversations;

    -- 3. Inbox, Deadlines & Notifications domain
    DELETE FROM inbox_action_history;
    DELETE FROM inbox_items;
    DELETE FROM inbox_actions;
    DELETE FROM inbox_follows;
    DELETE FROM inbox_mutes;
    DELETE FROM inbox_preferences;
    DELETE FROM deadline_reminders;
    DELETE FROM notifications;

    -- 4. Calendar & External Sync domain
    DELETE FROM calendar_sync_logs;
    DELETE FROM calendar_event_sync;
    DELETE FROM calendar_sync_state;
    DELETE FROM calendar_sync_settings;
    DELETE FROM external_calendars;
    DELETE FROM calendar_oauth_states;
    DELETE FROM calendar_integrations;
    DELETE FROM calendar_provider_configs;
    DELETE FROM calendar_commitments;
    DELETE FROM calendar_needs_scheduling;
    DELETE FROM calendar_sources;
    DELETE FROM calendar_team_availability;
    DELETE FROM calendar_events;

    -- 5. Tasks, Daily Updates, Projects & Activity domain
    DELETE FROM task_linked_documents;
    DELETE FROM task_subtasks;
    DELETE FROM tasks;
    DELETE FROM daily_updates;
    DELETE FROM activity_events;
    DELETE FROM audit_logs;
    DELETE FROM user_pinned_projects;
    DELETE FROM project_document_collaborators;
    DELETE FROM project_documents;
    DELETE FROM project_decisions;
    DELETE FROM project_specifications;
    DELETE FROM project_members;
    DELETE FROM project_milestones;
    DELETE FROM project_team_assignments;
    DELETE FROM projects;
    DELETE FROM attendance_records;

    -- 6. Teams, Invitations, Employee HR & Departments domain
    DELETE FROM team_transfers;
    DELETE FROM team_activity;
    DELETE FROM team_lead_assignments;
    DELETE FROM team_permissions;
    DELETE FROM team_members;
    DELETE FROM teams;
    DELETE FROM invitations;
    DELETE FROM employee_transfers;
    DELETE FROM employee_shared_documents;
    DELETE FROM employee_collaborations;
    DELETE FROM employee_responsibilities;
    DELETE FROM department_activity;
    DELETE FROM department_head_assignments;
    DELETE FROM department_members;

    -- Break circular FKs before clearing departments & non-admin employees
    UPDATE departments
       SET head_employee_id = NULL,
           assistant_department_head_id = NULL,
           reporting_manager_id = NULL,
           parent_department_id = NULL;
    UPDATE employees
       SET department_id = NULL,
           reporting_manager_id = NULL;

    DELETE FROM departments;

    -- 7. Workspace settings & verification tokens
    DELETE FROM workspace_role_permissions;
    DELETE FROM workspace_security_policies;
    DELETE FROM workspace_integrations;
    DELETE FROM workspace_settings;
    DELETE FROM workspace_roles;

    -- 8. Keep ONLY configured admin identity, own employee record, and primary org
    DELETE FROM employees
     WHERE user_id IS DISTINCT FROM v_admin_user_id
       AND LOWER(email) <> v_admin_email;

    UPDATE employees
       SET department_id = NULL,
           department_name = 'Unassigned',
           reporting_manager_id = NULL
     WHERE user_id = v_admin_user_id
        OR LOWER(email) = v_admin_email;

    DELETE FROM organization_memberships
     WHERE user_id <> v_admin_user_id
        OR organization_id <> v_admin_org_id;

    DELETE FROM user_profiles
     WHERE user_id <> v_admin_user_id;

    DELETE FROM legal_acceptances
     WHERE user_id <> v_admin_user_id;

    DELETE FROM users
     WHERE id <> v_admin_user_id;

    DELETE FROM organization_addresses
     WHERE organization_id <> v_admin_org_id;

    DELETE FROM organizations
     WHERE id <> v_admin_org_id;
END $$;

COMMIT;
