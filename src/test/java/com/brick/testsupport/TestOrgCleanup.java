package com.brick.testsupport;

import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Connection;
import java.sql.ResultSet;
import java.util.*;

/**
 * Shared FK-safe cleanup helper for integration tests that create organizations,
 * addresses, memberships, personal workspace modules, or related rows.
 *
 * Works cleanly on both H2 (test profile) and PostgreSQL.
 */
public final class TestOrgCleanup {

    private TestOrgCleanup() {}

    /**
     * Ordered child-to-parent table list matching the schema FK graph.
     * Tables not present in the active schema are skipped automatically.
     */
    private static final List<String> ORG_SCOPED_TABLES = List.of(
            "inbox_items",
            "saved_searches",
            "notifications",
            "meeting_reminders",
            "meeting_mentions",
            "meeting_comments",
            "meeting_attachments",
            "meeting_agenda_items",
            "meeting_activity",
            "meeting_participants",
            "time_entries",
            "timesheets",
            "task_status_history",
            "task_assignments",
            "task_linked_documents",
            "task_subtasks",
            "calendar_commitments",
            "calendar_needs_scheduling",
            "calendar_event_sync",
            "calendar_events",
            "calendar_sync_logs",
            "calendar_team_availability",
            "calendar_sources",
            "calendar_integrations",
            "calendar_oauth_states",
            "calendar_provider_configs",
            "meetings",
            "activity_events",
            "audit_logs",
            "daily_update_attachments",
            "daily_update_blockers",
            "daily_update_comments",
            "daily_update_policies",
            "daily_update_reminders",
            "daily_update_reviews",
            "daily_update_tasks",
            "daily_update_versions",
            "daily_updates",
            "attendance_records",
            "tasks",
            "project_health_snapshots",
            "project_health_configs",
            "project_milestones",
            "project_specifications",
            "project_decisions",
            "checklist_runs",
            "checklists",
            "notes",
            "project_document_collaborators",
            "project_documents",
            "project_members",
            "project_team_assignments",
            "user_pinned_projects",
            "projects",
            "employee_shared_documents",
            "employee_collaborations",
            "employee_responsibilities",
            "reporting_relationships",
            "employee_transfers",
            "team_transfers",
            "team_activity",
            "team_permissions",
            "team_lead_assignments",
            "team_members",
            "department_activity",
            "department_head_assignments",
            "department_members",
            "teams",
            "employees",
            "departments",
            "organization_memberships",
            "workspace_role_permissions",
            "workspace_roles",
            "workspace_security_policies",
            "workspace_integrations",
            "workspace_settings",
            "organization_addresses",
            "legal_acceptances",
            "custom_operational_tiers"
    );

    public static void deleteOrganizations(JdbcTemplate jdbcTemplate, Collection<UUID> orgIds) {
        if (jdbcTemplate == null || orgIds == null || orgIds.isEmpty()) {
            return;
        }
        Set<UUID> uniqueOrgIds = new LinkedHashSet<>();
        for (UUID id : orgIds) {
            if (id != null) uniqueOrgIds.add(id);
        }
        if (uniqueOrgIds.isEmpty()) return;

        Set<String> existingTables = resolveExistingTables(jdbcTemplate);
        Set<UUID> candidateUserIds = new LinkedHashSet<>();

        for (UUID orgId : uniqueOrgIds) {
            if (existingTables.contains("organization_memberships")) {
                List<UUID> users = jdbcTemplate.queryForList(
                        "SELECT user_id FROM organization_memberships WHERE organization_id = ?",
                        UUID.class, orgId);
                for (UUID u : users) {
                    if (u != null) candidateUserIds.add(u);
                }
            }
            for (String table : ORG_SCOPED_TABLES) {
                if (existingTables.contains(table)) {
                    jdbcTemplate.update("DELETE FROM " + table + " WHERE organization_id = ?", orgId);
                }
            }
            if (existingTables.contains("organizations")) {
                jdbcTemplate.update("DELETE FROM organizations WHERE id = ?", orgId);
            }
        }

        // Remove orphaned users who no longer belong to any organization
        for (UUID userId : candidateUserIds) {
            Integer remaining = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM organization_memberships WHERE user_id = ?",
                    Integer.class, userId);
            if (remaining != null && remaining == 0) {
                if (existingTables.contains("user_preferences")) {
                    jdbcTemplate.update("DELETE FROM user_preferences WHERE user_id = ?", userId);
                }
                if (existingTables.contains("user_profiles")) {
                    jdbcTemplate.update("DELETE FROM user_profiles WHERE user_id = ?", userId);
                }
                if (existingTables.contains("users")) {
                    jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
                }
            }
        }
    }

    private static Set<String> resolveExistingTables(JdbcTemplate jdbcTemplate) {
        Set<String> tables = new HashSet<>();
        if (jdbcTemplate.getDataSource() == null) return tables;
        try (Connection conn = jdbcTemplate.getDataSource().getConnection();
             ResultSet rs = conn.getMetaData().getTables(null, null, "%", new String[]{"TABLE"})) {
            while (rs.next()) {
                String name = rs.getString("TABLE_NAME");
                if (name != null) tables.add(name.toLowerCase(Locale.ROOT));
            }
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to inspect database tables for test cleanup", ex);
        }
        return tables;
    }
}
