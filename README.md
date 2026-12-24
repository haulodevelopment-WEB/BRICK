# Brick

<p align="center">
  <img src="Brick%20Minimalist%20Logo.png" alt="Brick Logo" width="320"/>
</p>

> **Brick** — A unified team productivity, project management, and business operations platform designed for modern, multi-unit organizations.

---

## 🚀 Overview

Brick centralizes daily work, people operations, planning, internal knowledge, and executive reporting into one intuitive workspace. Built with strict role-based access control (RBAC) and least-privilege scoping across business units and departments.

### Key Capabilities (MVP / P0)

* **Work Management**:
  * **My Day & Tasks**: Individual daily standup view with prioritized tasks, deadlines, and blockers.
  * **Task Boards & Details**: Interactive board and list views with subtasks, comments, attachments, and blocker escalation.
  * **Projects & Health**: High-level project overviews, outcome tracking, deadline management, and risk indicators.
  * **Daily Updates & Standups**: Automated suggestion of completed task activity with friction-free daily submissions.
  * **Time Tracking**: Live timers and manual time logs with structured manager approval queues.

* **People & Operations**:
  * **Directory & Profiles**: Employee profiles with department, business unit, and reporting manager hierarchies.
  * **Attendance**: Digital check-in/out logging with traceable correction workflows (strictly isolated from billable task time).
  * **Leave Management**: Leave requests, allowance balances, and multi-tier approval queues.

* **Planning & Knowledge**:
  * **Unified Calendar**: Personal, team, and project calendars for milestones and leave schedules.
  * **Notification Center**: Real-time alerts for assignments, mentions, and approvals with data isolation.
  * **Knowledge Hub**: Scoped SOPs, company policies, and onboarding documentation.

* **Management & Oversight**:
  * **Manager Dashboard**: Real-time metrics on blockers, overdue items, missing updates, and project health.
  * **Audit Log & Security**: Comprehensive audit trails for lifecycle events, permission modifications, and data exports.

---

## 🛠️ Tech Stack

* **Backend**: Java 21, Spring Boot
* **Persistence**: Spring Data JPA, PostgreSQL, Flyway Database Migrations
* **Security**: Spring Security (RBAC & Least-Privilege Scoping)
* **Observability**: Spring Boot Actuator, Spring Boot Admin

---

## 📋 Getting Started

### Prerequisites
* Java Development Kit (JDK 21 or 17+)
* PostgreSQL 15+
* Maven 3.9+ (or included `./mvnw`)

### Running the Application

1. **Navigate to the project directory**:
   ```bash
   cd brick
   ```

2. **Configure Local Environment (`.env.local`)**:
   Copy `.env.local.example` to `.env.local` (git-ignored) and set `DB_PASSWORD` (or `start.bat` will prompt for it). For production/default profiles, `BRICK_TOKEN_ENCRYPTION_KEY` is required (startup fails fast if unset); `SESSION_TIMEOUT` defaults to `12h` and `COOKIE_SECURE` defaults to `true` (`false` in `local`).

3. **Build & Run**:
   * **Windows One-Click Launcher** (Starts backend & frontend, monitors health check, and opens Google Chrome automatically):
     ```cmd
     start.bat
     ```
     *(Or simply double-click `start.bat` in File Explorer)*
   * **Manual Maven Run**:
     ```bash
     ./mvnw spring-boot:run
     ```

---

### Registration Flow & Account Types

Brick supports two self-service registration flows at `/pages/login-register/register/register.html` (no OTP/email verification, no country/currency fields):

* **Personal (`PERSONAL`)** — Single-member private workspace (`organizations.account_type = 'PERSONAL'`):
  * **Steps:** Account Type → Account Details & Credentials → Personal Workspace Setup → Preferences (optional) → Review & Create.
  * **Restrictions:** Service layer returns `403` for employee creation/onboarding, departments, teams, custom/assigned roles, permission overrides, ownership transfer, and organization directory/hierarchy. Navigation items for those modules are hidden in the sidebar and workspace tabs. One `PERSONAL` workspace per user.
* **Organization (`ORGANIZATION`)** — Multi-member company workspace:
  * **Steps:** Account Type → Organization Details → Admin Account → Review & Create (workspace name defaults to organization name).
  * **Capabilities:** Full access to departments, teams, employees, roles & permissions, and organization directory (subject to RBAC).
* Self-registered owners land on `/pages/dashboard/dashboard.html` already authenticated (`mustChangePassword = false`, `onboardingProfileRequired = false`).

### Registration API Contract

| Endpoint | Method | Auth | Description |
| :--- | :--- | :--- | :--- |
| `/api/setup/register` | `POST` | Public (CSRF) | Nested registration payload (`accountType`, `account`, `workspace`, optional `preferences`, plus `company` for `ORGANIZATION`, `acceptTerms`, `acceptPrivacy`, `honeypot`, `turnstileToken`). Returns `201` with `{ user, redirectUrl }` and sets the authenticated session. Field errors return `400`/`409` `{ success: false, message, errors: { "<field>": "<msg>" } }`. |
| `/api/setup/email-available?email=` | `GET` | Public | Returns `{ available: boolean }` (case-insensitive check). |
| `/api/setup/password-rules` | `GET` | Public | Returns `{ minLength, maxLength, disallowedPasswords }` matching `PasswordPolicyValidator`. |
| `/api/setup/config` | `GET` | Public | Returns `{ turnstileEnabled, turnstileSiteKey }` (never exposes secret key). |
| `/api/setup/organizations` | `POST` | Authenticated (CSRF) | Creates an additional `ORGANIZATION` workspace for the logged-in user and switches the active session to it. |
| `/api/setup/register-company` | `POST` | Public (CSRF) | **@Deprecated** legacy flat registration endpoint. Retained temporarily for backwards compatibility. |

### Registration Security & Config Properties

`SetupRateLimitFilter` rate-limits `POST /api/setup/register`, `POST /api/setup/register-company`, `POST /api/setup/organizations`, `GET /api/setup/email-available`, and `GET /api/setup/config` per client IP (`request.getRemoteAddr()`). On Render/reverse-proxy deployments, `server.forward-headers-strategy=native` lets Tomcat resolve the client IP from trusted proxy headers.

| Property | Environment Variable | Default | Description |
| :--- | :--- | :--- | :--- |
| `brick.rate-limit.enabled` | `BRICK_RATE_LIMIT_ENABLED` | `true` | Enable/disable registration rate limiting |
| `brick.rate-limit.max-requests` | `BRICK_RATE_LIMIT_MAX_REQUESTS` | `5` | Max POST requests per IP per endpoint in the window |
| `brick.rate-limit.window-seconds` | `BRICK_RATE_LIMIT_WINDOW_SECONDS` | `3600` | Fixed window duration in seconds for registration POSTs (1 hour) |
| `brick.rate-limit.email-check-max-requests` | `BRICK_RATE_LIMIT_EMAIL_CHECK_MAX_REQUESTS` | `30` | Max GET requests per IP for `/email-available` and `/config` |
| `brick.rate-limit.email-check-window-seconds` | `BRICK_RATE_LIMIT_EMAIL_CHECK_WINDOW_SECONDS` | `3600` | Fixed window duration in seconds for GET checks (1 hour) |
| `brick.turnstile.enabled` | `BRICK_TURNSTILE_ENABLED` | `false` | Enable/disable Cloudflare Turnstile verification (fails closed when enabled) |
| `brick.turnstile.site-key` | `BRICK_TURNSTILE_SITE_KEY` | `""` | Public Turnstile site key exposed by `GET /api/setup/config` |
| `brick.turnstile.secret-key` | `BRICK_TURNSTILE_SECRET_KEY` | `""` | Server-side Turnstile secret key (never exposed) |
| `brick.turnstile.verify-url` | `BRICK_TURNSTILE_VERIFY_URL` | `https://challenges.cloudflare.com/turnstile/v0/siteverify` | Turnstile verification endpoint |
| `server.forward-headers-strategy` | `SERVER_FORWARD_HEADERS_STRATEGY` | `native` | Enables Tomcat native forward-header resolution behind reverse proxies |

### Development & Seed Scripts (`scripts/`)

All seed and reset scripts require credentials via parameters or environment variables (no hardcoded emails or passwords):

* **`scripts/seed_3_depts_9_teams_45_members.ps1`**:
  ```powershell
  $env:BRICK_ADMIN_EMAIL = "<owner-email>"
  $env:BRICK_ADMIN_PASSWORD = "<owner-password>"
  $env:BRICK_EMPLOYEE_PASSWORD = "<temp-employee-password>"
  .\scripts\seed_3_depts_9_teams_45_members.ps1 -BaseUrl "http://localhost:8080"
  ```
* **`scripts/seed_office_org.ps1`**:
  ```powershell
  .\scripts\seed_office_org.ps1 -BaseUrl "http://localhost:8080" -OwnerEmail "<admin-email>" -OwnerPassword "<admin-password>" -DefaultEmployeePassword "<emp-password>"
  ```
* **`scripts/reset_keep_admin.sql`**:
  ```powershell
  $env:PGPASSWORD = $env:DB_PASSWORD
  $env:PGOPTIONS = "-c brick.admin_email=<admin-email>"
  psql -h 127.0.0.1 -U postgres -d brick -f scripts/reset_keep_admin.sql
  ```

### Personal Workspace Phase 1a Updates

* **Migration `V11__workspace_working_hours.sql`**: Adds `working_hours_start` (default `'09:00'`) and `working_hours_end` (default `'18:00'`) to `workspace_settings`.
* **Personal Workspace Settings API**: Added `GET/PUT /api/me/workspace-settings` for a caller's own `PERSONAL` workspace (`workspaceName`, `timezone`, `workingHoursStart`, `workingHoursEnd`). Syncs `organizations.name` and `user_preferences.timezone` (IANA ID). Returns `403 Forbidden` for `ORGANIZATION` workspaces; `PUT /api/settings/organization` remains restricted for `PERSONAL`.
* **Server-side Guard Expansion (`PersonalWorkspaceGuardInterceptor`)**: Expanded `RESTRICTED_ROUTES` to cover project access grants, team assignment/transfer, members, lead, unassigned list, `/api/access-levels`, `/api/roles`, `/api/org-roles`, `/api/permissions`, `/api/users/{id}/{access,role,effective-permissions,permission-overrides}`, `/api/settings/{organization,members,roles,hierarchy-roles}`, and `POST /api/me/overview/timesheets/{id}/approve`. Reads `account_type` live from the database **only** when a request matches `RESTRICTED_ROUTES`.
* **Role/Level Privacy (`/api/auth/me` & UI)**: Strips `role`, `accessLevelCode`, `accessLevelName`, and `roleTitle` to `null` for `PERSONAL` accounts while keeping `ORGANIZATION` responses unchanged. Hides role badges, `Workspace`, `Insights`, task assignee pickers, and org-only Settings tabs (`People & Access`, `Roles & Permissions`) for `PERSONAL` users, and shows a clean blocked-state panel on direct URL visits to hidden pages (`/pages/workspace/**`, `/pages/overview/insights/**`, `settings.html#people|#roles`).

### Personal Workspace Phase 1b Updates

* **Migration `V12__task_source_columns.sql`**: Adds `source_type` (`VARCHAR(30)`), `source_id` (`UUID`), and `idx_tasks_source` on `tasks`.
* **Shared Timezone Resolver (`UserTimezoneResolver`)**: Single fallback chain `user_preferences.timezone` → `workspace_settings.timezone` → `UTC` (strips display suffixes such as ` (GMT+5:30)`). `PERSONAL` registration populates both `user_preferences.timezone` and `workspace_settings.timezone` and no longer defaults `employee.jobTitle` to `"Owner"`.
* **`PERSONAL`-only Task & Project Rules**: Enforces spec 6.3 status transitions, required `blockerReason` when entering `BLOCKED` (saved in `tasks.blocker_reason` and `task_status_history.note`), optional send-back reason in `task_status_history.note`, `progressPercent = 100` on `COMPLETED`, `promptCompleteTask: true` when all subtasks finish (never auto-completes), past due date warning, server-forced `assignee = caller` (create, update, and meeting action-item conversion), and non-blocking project close-out warnings on `COMPLETED`. `ORGANIZATION` flows remain unchanged.
* **UI Privacy & Anti-Flash**: Anti-flash CSS rules in `theme.css` + synchronous `localStorage` account-type priming in `auth.js` prevent role/level flash before session check. Hides Role Views tabs (blocked state on direct hash), sharing card/document role/dept/hierarchy fields (`ProfileSharingService` + `share-profile.js`), project `Access & Teams`/team/lead/dept labels, and task assignee pickers across all task create/edit surfaces.

### Personal Workspace Phase 2 Updates (Notes Module)

* **Migration `V13__notes_module.sql`**: Adds `notes` and `note_tags` tables with owner/project/task/trash indexes and `ON DELETE SET NULL` links to `projects` / `tasks`.
* **Owner-scoped Notes API (`com.brick.note`)**: `GET/POST /api/notes`, `GET/PUT/DELETE /api/notes/{id}`, `POST /api/notes/{id}/restore`, `POST /api/notes/{id}/convert-to-task` (`sourceType = NOTE_LINE`), and `GET /api/notes/tags`. Strictly scoped by `organization_id` + `owner_user_id` with **no `account_type` gate** (remains private and reachable after conversion). Enforces 100 KB body limit, control-character rejection, max 10 lowercase tags (40 chars each), optimistic-lock `409 Conflict` returning `{ latest }`, and 30-day soft-delete trash.
* **Shared Maintenance Scheduler (`PersonalWorkspaceMaintenanceScheduler`)**: Gated by `brick.scheduler.enabled` (default `true`); runs an idempotent daily purge of soft-deleted notes older than 30 days.
* **Ctrl+K Search & UI**: Adds owner-scoped `NOTES` category to `GlobalSearchService` (excludes trash). Adds `/pages/notes/notes.html` with escape-first `safe-markdown.js` (`node --test` suite in `safe-markdown.test.js`), 800ms autosave + local draft retry, 409 conflict modal, line-to-task conversion, and linked Notes card on project detail pages. Sidebar `#nav-notes` and `+ Create` `#type-card-note` are hidden by default and shown only for `PERSONAL`.
* **Role Views Guard**: Added `GET /api/me/role-context/**` to `PersonalWorkspaceGuardInterceptor.RESTRICTED_ROUTES` (`403` for `PERSONAL`). Reopening a `COMPLETED` task now preserves its previous `progressPercent` instead of resetting to `0`.

### Personal Workspace Phase 3 Updates (Checklists Module)

* **Migration `V14__checklists_module.sql`**: Adds `user_preferences.welcome_checklist_dismissed` plus `checklists`, `checklist_items`, and `checklist_runs` tables with `UNIQUE (checklist_id, run_date)` (`uq_checklist_runs_day`), `ON DELETE CASCADE` on org/owner/checklist, and `ON DELETE SET NULL` on project/converted task links.
* **Owner-scoped Checklists API (`com.brick.checklist`)**: `GET/POST /api/checklists`, `GET/PUT/DELETE /api/checklists/{id}`, `/restore`, `/duplicate`, `/reset`, `/history`, `/items` CRUD + `/items/reorder`, `/items/{itemId}/convert-to-task` (`sourceType = CHECKLIST_ITEM`, `409 Conflict` if already converted), `/templates` (`PROJECT_KICKOFF`, `PROJECT_HANDOVER`, `WEEKLY_REVIEW`, `DAILY_START`), and `/welcome` + `/welcome/dismiss`. Strictly scoped by `organization_id` + `owner_user_id` with **no `account_type` gate**.
* **Concurrency-safe Recurring Resets**: New lists initialize `last_reset_date = today` (user timezone via `UserTimezoneResolver`) so newly created daily lists never reset on first read. `WEEKLY` compares ISO week-based year and week number. Resets execute lazily on read and via hourly backstop using an atomic conditional `UPDATE` claim (`claimResetDate`) plus `INSERT ... ON CONFLICT DO NOTHING` (`WHERE NOT EXISTS` on H2) — snapshots are written under the **previous** `last_reset_date` (skipped if `null`), never catching `DataIntegrityViolationException` inside the transaction.
* **Limits, Scheduler, Search & Close-out Warnings**: Max 50 active lists, max 100 items per list, trimmed item text 1–300 chars. Extends `PersonalWorkspaceMaintenanceScheduler` with 30-day checklist purge and hourly reset backstop. Adds owner-scoped `CHECKLISTS` category to Ctrl+K search (excluding trash) and appends active linked checklist counts to `PERSONAL` project close-out warnings.
* **UI**: Adds `/pages/checklists/checklists.html` (Active/Pinned/Archived/Trash tabs, templates, duplicate, drag + `Alt+↑`/`Alt+↓` reorder, live progress bar, Convert to Task, manual reset, last-30-runs History modal), Linked Checklists card on project detail pages, and `PERSONAL`-only `#nav-checklists` / `#type-card-checklist` (hidden by default via `theme.css`).

### Personal Workspace Phase 4a Updates (Today Dashboard & Manual Time Log)

* **Migration `V15__time_entries_and_today_prefs.sql`**: Adds `time_entries.start_time`/`end_time`, `idx_time_entries_user_date`, `user_preferences.review_nudge_days` (default `3`), `weekly_review_dismissed_week`, and idempotent `welcome_checklist_dismissed`.
* **Manual Time Log API (`com.brick.time`, `/api/time-entries`)**: `GET /api/time-entries?view=day|week&date=YYYY-MM-DD`, `POST /api/time-entries`, `PUT /api/time-entries/{id}`, and `DELETE /api/time-entries/{id}`. Owner-scoped with **no `account_type` gate**. Groups entries by project (`"No project"` for unlinked) with daily/weekly totals. Acquires a pessimistic lock on the caller's `users` row (`findByIdForUpdate`) to serialize overlap and 24-hour (`1440` min) daily cap checks. Rejects future dates, duration outside `1–1440`, one-sided start/end, and cross-midnight entries (`endTime <= startTime`). Publishes `ProjectHealthRecalcEvent` on linked project changes.
* **Today Dashboard Enhancements (`PERSONAL` only)**: Adds `NOW` > 7 soft hint, computed Welcome checklist card (dismissible), Sunday/Monday Weekly Review prompt (dismissible via `POST /api/dashboard/weekly-review/dismiss`), Today's Checklists (max 5 daily/pinned, triggering lazy recurring resets on read), Pinned Notes (max 5), and `PERSONAL` attention items (overdue, due today, blocked, `IN_REVIEW` older than `review_nudge_days` with no inbox notification, at-risk/critical projects). Empty cards are hidden; `ORGANIZATION` Today stays unchanged.
* **UI**: Adds `/pages/time/time.html` (Day/Week views, project grouping, quick-add/edit modal with pre-fill params, no billable/rates/approval columns), `+ Time` quick-log link on `PERSONAL` Today task cards, and `PERSONAL`-only `#nav-time` / `#type-card-time` (hidden by default via `theme.css`).

### Personal Workspace Phase 4b Updates (Optional Check-in, Health, Weekly Review & Settings)

* **Migration `V16__daily_checkin_preferences.sql`**: Adds `user_preferences.daily_checkin_enabled` (default `false`) and `daily_checkin_reminder_time` (`VARCHAR(5)`, default `'17:00'`).
* **Optional Solo Check-in (`com.brick.checkin`, `/api/check-ins`)**: `GET/PUT /api/check-ins/today`, `POST /api/check-ins/today/submit`, and `POST /api/check-ins/blockers/to-task` (`sourceType = CHECKIN_BLOCKER`, `status = BLOCKED`, required `blockerReason`). Strictly `PERSONAL`-only (`403` for `ORGANIZATION`), `project_id = NULL`, states `DRAFT` and `SUBMITTED` only, editable anytime, never late/missed, no reviewer. When disabled, Today hides check-in triggers/cards. Daily reminder runs once per day in the user's timezone (`UserTimezoneResolver`) via `PersonalWorkspaceMaintenanceScheduler` (`brick.scheduler.enabled`) only when enabled and missing.
* **Project Health Solo Adjustments (`ProjectHealthCalculator` / `ProjectHealthService`)**: For `PERSONAL` projects, Activity `A` counts task changes and time entries, and check-ins **only** when `daily_checkin_enabled = true`. Inapplicable factors (no deadline, no milestones) drop and reweight to 100%, zero active tasks returns `INSUFFICIENT_DATA`, and `IN_REVIEW` keeps its existing `90%` progress treatment. `ORGANIZATION` scoring is unchanged.
* **Weekly Review & My Overview (`com.brick.personaloverview` + `/pages/my-overview/`)**: Added `GET /api/me/overview/weekly-review?week=YYYY-Www` (Monday start in user's timezone), `POST /api/me/overview/weekly-review/dismiss`, and `GET /api/me/overview/personal-stats?period=week|30d`. Built `pages/my-overview/` (not `pages/overview/`) with drag/move planning board (`NOW`/`NEXT`/`LATER`) using existing task move endpoints. Added `PERSONAL`-only `#nav-my-overview` sidebar link (hidden by default via `theme.css`). Enabled `brick.dashboard.weekly-review-prompt.enabled: true` in `application.yaml`.
* **Settings & Inbox Privacy**: Extended `GET/PUT /api/me/workspace-settings` and `settings.html` (for `PERSONAL` only, no Convert to Organization CTA until Phase 5) with `dailyCheckinEnabled`, `dailyCheckinReminderTime` (`HH:mm`), `reviewNudgeDays` (`1–14`), and `desktopNotifications`. `InboxEventService` suppresses mention, approval, access-request, and review/clarification items for `PERSONAL` workspaces while keeping deadline and check-in reminders.

### Personal Workspace Phase 5 Updates (Convert to Organization)

* **Migration `V17__personal_checkin_privacy_and_reminder_dedupe.sql`**: Adds `daily_updates.personal_checkin` (`BOOLEAN NOT NULL DEFAULT FALSE`), partial index `idx_daily_updates_personal_checkin`, and partial unique index `uq_inbox_items_checkin_dedupe` on `(organization_id, user_id, event_id, notification_type)` for multi-instance daily check-in reminder idempotency.
* **Shared Company Details DTO & Validator**: Extracted `CompanyDetailsRequest` (`com.brick.organization.dto`) and `CompanyDetailsValidator` (`com.brick.organization.validation`) from `SetupRegisterRequest.CompanySection`; reused identically by both `POST /api/setup/register` and `POST /api/organization/convert`.
* **Conversion API (`POST /api/organization/convert`)**: `OrganizationConversionService` acquires a pessimistic write lock on the `organizations` row (`findByIdForUpdate`), verifies active `OWNER` (`403`) and `PERSONAL` account type (`409`), validates company + optional address fields, ensures standard `OrgRole`s and `ORG_OWNER` assignment (idempotent), leaves owner `jobTitle` blank unless explicitly provided, writes `ORGANIZATION_CONVERTED` audit log, preserves all existing data, and returns the refreshed `/api/auth/me` profile DTO. Session and CSRF stay valid with no re-login; `PersonalWorkspaceGuardInterceptor` stops blocking restricted routes on the very next request.
* **Post-Conversion Privacy**: Personal check-ins (`personal_checkin = true`) are excluded from organization listings, team/department/project reports, review queues, and health calculations, and return `403` to anyone other than the owner (who keeps read-only access via `GET /api/check-ins/history`). Notes, checklists, and individual time entries remain strictly owner-private.
* **Settings UI**: Added a `PERSONAL`-only **Convert to organization** card and 2-step wizard modal in `settings.html` / `settings.js?v=6` (Company details → Address, legal & permanent confirmation). On success refreshes `/api/auth/me`, updates `data-account-type`, refreshes sidebar/navbar, reveals `Workspace` / `Insights`, and displays next-steps links (create departments/teams, add employees, plus direct links to private Notes, Checklists, and Time).

### Checklists Hardening Updates (Passes 1 & 2, no migration changes — `V14` unchanged)

* **Weekly Review & Reset Guarantees**: `WeeklyReviewService.getWeeklyReview` is non-read-only and resets all active recurring checklists for the user in their timezone before reading `checklist_runs`. Changing recurrence or unarchiving/restoring a recurring list sets `last_reset_date = today` so no immediate reset happens.
* **Validation, Ordering, Search & Reorder**: Rejects control characters and NUL with `400` field errors (title and item text forbid all control chars including newlines; description allows `\n`/`\r`/`\t`). `GET /api/checklists` adds `q` (case-insensitive title search) and `recurrence` filters, ordering pinned first → unticked items before complete/empty → `updatedAt` desc (shared by Today). Reorder rejects foreign/duplicate IDs with `400` field error and appends omitted IDs in order.
* **Search, Welcome & Close-out**: `GlobalSearchService` matches checklist title **and** item text and excludes `ARCHIVED` and trashed lists by default. `GET/POST /api/checklists/welcome` returns `404` for `ORGANIZATION` accounts. Project close-out warning counts only active, non-trashed linked checklists with at least one unticked item.
* **UI (`checklists.html`, `checklists.css?v=2`, `checklists.js?v=2`)**: Adds New Checklist modal (required title), editable description (`1,000` chars), search/recurrence/project filters, inline item edit (`Enter` save / `Escape` cancel), per-item due date picker + timezone-aware `Overdue` badge, Convert-to-Task modal (project/due date/priority), recurring-only History button, focus/scroll preservation on Enter add-item, and full 360px/dark-mode styling.

### Planned Stage 2 Cleanup (Deprecated)

The following items are deprecated and scheduled for removal in Stage 2 cleanup (after live QA):
* `POST /api/setup/register-company`, `SetupRegisterMapper`, and `RegisterRequestDto` (replaced by `POST /api/setup/register` and `SetupRegisterRequest`).

---

## 📄 License

Proprietary © Brick. All rights reserved.
