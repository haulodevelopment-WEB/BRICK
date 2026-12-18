# BRICK — Database & Migration Audit (`V1`–`V48`)

**Total Migrations:** 48 (`V1__init_schema.sql` through `V48__drop_attendance_checkin_checkout.sql`)  
**Total Tables Created:** 135 unique `CREATE TABLE` statements (no duplicate table names).

---

## 1. Key Findings

| # | Severity | Migration / File | Finding | Recommended Action |
|---|---|---|---|---|
| 1 | **HIGH** | `src/test/resources/application-test.yaml:14,19` | `mvn test` runs on H2 (`ddl-auto: create-drop`, `flyway.enabled: false`). All 48 PostgreSQL Flyway migrations are untested by the test suite. | Add a Flyway/PostgreSQL integration verification profile (e.g. Testcontainers) to validate `V1`–`V48` against Hibernate entities. |
| 2 | **MEDIUM** | `V10`, `V15`, `V22`, `V30`, `V37`, `V38`, `V45` | **Table Overlap:** `notifications` (`V10`) overlaps `inbox_items` (`V15`/`V22`); legacy `workspace_roles`/`workspace_role_permissions`/`role_permissions` coexist with V38 `org_roles` (`V45`); `user_security_events` (`V30`) overlaps `user_login_events`/`user_login_failures` (`V37`). | Plan staged retirement of legacy `notifications` & pre-V38 RBAC tables after migrating remaining readers. |
| 3 | **MEDIUM** | `V4:19`, `V10:20,24`, `V15:26`, `V1:70`, `V25:46,62,79`, `V29:110` | **Missing FKs & Indexes:** `notifications.project_id`, `notifications.supporting_doc_id`, `inbox_items.supporting_doc_id`, and `calendar_events.project` (`VARCHAR(100)`) lack FKs; `notifications` lacks a `recipient_id`-leading index; `tasks.creator_id`, `personal_messages.sender_user_id`, `meeting_comments.author_user_id` lack FK indexes. | Add a forward-only migration (`V49`) creating missing indexes on FK columns. |
| 4 | **MEDIUM** | `V1`, `V2` vs `V4`–`V47` | **Inconsistent `ON DELETE` Actions:** `V1` and `V2` use `ON DELETE RESTRICT` on `organization_id`, whereas `V4`–`V47` use `ON DELETE CASCADE`. | Document tenant deletion constraints or normalize via future migration if org deletion is supported. |
| 5 | **MEDIUM** | `V1`, `V2`, `V8`, `V43` | **Missing `CHECK` Constraints & Denormalized Drift:** `tasks.status/priority`, `projects.status/health/priority/visibility_scope`, `project_milestones.status`, `project_decisions.status`, `daily_updates.status` lack `CHECK` constraints. `activity_events`, `daily_updates`, `inbox_items`, `departments`, and `projects` carry legacy+modern overlapping columns. | Add `CHECK` constraints carefully in a forward migration after validating existing rows. |
| 6 | **MEDIUM** | `src/main/resources/application.yaml:31` | `spring.flyway.baseline-on-migrate: true` can silently skip `V1` if pointed at a non-empty DB without `flyway_schema_history`. | Set `baseline-on-migrate: false` for managed environments. |
| 7 | **MEDIUM** | `pom.xml:18, 50-52, 110-120` | `spring-boot-admin-starter-server` (`4.1.2`) is declared but `@EnableAdminServer` is unused anywhere in `src/main/java`. | Remove unused dependency from `pom.xml`. |
| 8 | **LOW** | `V12:50`, `V16:76-77`, `V21:57`, `V26:46`, `V30:157`, `V41:46`, `V43:28-32` | Redundant explicit `CREATE INDEX` statements duplicating `UNIQUE` constraints or earlier single-column indexes (`idx_projects_org_dept`, `idx_projects_org_team`). | Drop redundant indexes in a cleanup migration. |


---

## Stage 4 Update (2026-12-14)
- **Added Migration `V49__saved_searches.sql`:** Creates `saved_searches` table (`organization_id`, `user_id`, `name`, `query`, `category`, `hit_count`, `created_at`, `updated_at`) with index `idx_saved_searches_org_user`.
- **Sequential Integrity:** Verified `V1` through `V49` (49 migrations, 0 gaps).
- **PostgreSQL / Testcontainers Verification Status:** **Blocked** — Docker is not installed for Testcontainers, and local PostgreSQL 19 on `localhost:5432` requires credentials (`fe_sendauth: no password supplied`) not configured in this session. Full H2 integration suite (232 tests) passed.
