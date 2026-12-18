# BRICK — Complete Codebase Audit Report (Stage 1 & Stage 2)

**Audit Mode:** Strictly Read-Only (no application code modified)  
**Scope:** Full BRICK codebase — Frontend (`src/main/resources/static/`), Backend (`src/main/java/com/brick/`), Database Migrations (`V1`–`V48`), Configuration (`application*.yaml`, `pom.xml`, `.env.example`), and Tests (`src/test/java/com/brick/` — 49 test files, 244 `@Test` methods).

---

## 1. Executive Summary

BRICK has a substantial, well-structured Spring Boot + PostgreSQL + Vanilla JS codebase, with strong V38 RBAC (`OrgRole`, `OrgRolePermission`, `RoleScopeAssignment`, `UserRoleAssignment`), Project Data Isolation (`V43`), Daily Update Policy Enforcement (`V42`), and Employee Invitations (`V47`). However, the line-by-line audit uncovered **critical/high integration gaps**, **frontend-only/mock workflows**, **DTO-to-JS field mismatches**, **security/isolation edge cases**, **legacy duplicate tables/controllers**, and **untested Flyway migrations**.

### Key Finding Counts by Severity
| Severity | Count | Highlights |
|---|---:|---|
| **CRITICAL** | 4 | OTP registration email never sent (`SetupService`) + `verificationCode: null` in `register.js`; Dev Portal unauthenticated DB dump/impersonation when `dev`/`local`/`test` profile active; Fake email share (`ProfileSharingService`) returning `sent: true`; Client-only decision resolution in `insights.js` |
| **HIGH** | 12 | Projects right-rail DTO mismatch (`projects.js`); Project Tasks uppercase/lowercase key mismatch (`project-tasks.js` shows 0 tasks); Project Tasks drawer & Project Documents mutations are frontend-only; Project Overview DTO mismatches (`project-overview.js`); `Insights` backend ignores period/team filters & fabricates trendlines; Team Availability modal throws `ReferenceError` + mock slots; Calendar drawer edits & Saved Searches non-persistent; `GlobalSearchService` missing `canViewTask`/`canViewCalendarEvent`; `EmployeeService` leaks invitation token hash; `Settings` fake API key & orphan `inviteMember`; `Team Libraries` frontend-only modals; Flyway migrations untested under H2 `ddl-auto: create-drop` |
| **MEDIUM** | 14 | `COOKIE_SECURE=false` default; `DailyUpdateWorkflowService` missing `referenceImageUrl` validation; `ProjectService.getProjectOverview` skips document view permission & active-member filter; `GoogleCalendarWebhookController` `watchEvents` never called; `MeetingService` vs `CalendarService` `agendaText` JSON/newline mismatch; broken `/pages/project/project.html` & `/pages/tasks/tasks.html` notification URLs; missing `PATCH/DELETE` task/subtask/decision APIs; `csrfHeaders()` missing in `daily-update-modal.js`, `project-daily-updates.js`, `settings.js`; `Notification` vs `InboxItem` & 3-way RBAC table overlap; unused `spring-boot-admin-starter-server` |
| **LOW / INFO** | 14 | Empty stub folders (`meeting-detail/tabs/*`, `profile-page` broken `RoleSections` stubs, `employees/tabs/*` stubs); native `prompt()`/`alert()` calls; hardcoded HTML loading placeholders; redundant indexes |

---

## 2. Module-by-Module Inventory Summary

| Module | Backend Packages | Frontend Paths | Overall Status |
|---|---|---|---|
| **Auth & Provisioning** | `auth/`, `provisioning/` | `pages/login-register/`, `pages/legal/` | **PARTIALLY CONNECTED** (Login & Invite Accept work; Registration OTP email delivery & `verificationCode` broken; Forgot Password/SSO stubbed) |
| **Security, RBAC & Audit** | `security/`, `activity/`, `config/`, `common/` | `pages/activity/`, `shared/js/`, `fragments/` | **FULLY / PARTIALLY CONNECTED** (V38 RBAC strong; `activity.html` lacks `auth.js` guard; `sidebar` workspace switcher stubbed) |
| **Workspace, Depts & Teams** | `workspace/`, `department/`, `team/`, `organization/`, `user/` | `pages/workspace/` (`workspace`, `departments`, `teams`, `team-libraries`) | **FULLY CONNECTED** except `team-libraries` (**MOCK DATA / PARTIALLY CONNECTED**) |
| **Employees & Invitations** | `employee/` | `pages/workspace/employees/`, `roles-permissions/`, `employee-invitations/` | **FULLY CONNECTED** (minor token hash leak in `EmployeeService.mapInvitationToDto`) |
| **Settings** | `settings/` | `pages/settings/` | **PARTIALLY CONNECTED** (fake API key regen, orphan `inviteMember`, boolean-only integration/security toggles) |
| **Projects, Tasks & Daily Updates** | `project/`, `task/`, `dailyupdate/`, `attendance/` | `pages/projects/`, `pages/tasks/`, `shared/components/daily-update-modal.js` | **PARTIALLY CONNECTED** (Daily Updates & Project Activity/Access strong; Projects Overview/Tasks/Documents have critical DTO mismatches & missing task/subtask/decision APIs) |
| **Calendar & Meetings** | `calendar/`, `meeting/` | `pages/calendar/` | **PARTIALLY CONNECTED** (`meetings/` & `CalendarController` strong; `calendar.js` drawer & Team Availability modal broken/mocked; `meeting-detail/tabs/` 18 empty files) |
| **Inbox, Notifications & Discovery** | `inbox/`, `notification/`, `search/` | `pages/inbox/`, `pages/discovery/`, `fragments/` | **FULLY / PARTIALLY CONNECTED** (`inbox` & `personal` strong; `search/saved` in-memory only; `discovery` uses `localStorage`; `notification` legacy stub) |
| **Dashboard, Overview & Profile** | `dashboard/`, `overview/`, `profile/` | `pages/dashboard/`, `pages/overview/`, `pages/profile-page/`, `index.html` | **PARTIALLY CONNECTED** (`dashboard` mentions/actions stubbed; `insights` mostly synthetic/disconnected; `profile` strong except `ProfileSharingService` fake email & `LIVE` workSummary null) |

---

## 3. Duplicate & Dead Code Report

1. **Duplicate 4-Step Registration Flow:** `login.html` (L425–1101) & `login.js` (L132–615) duplicate `register.html` / `register.js` and immediately redirect away.
2. **Duplicate Profile Controllers:** `ProfileApiController` (`/api/profile/me/*`) duplicates `MyProfileController` (`/api/me/*`). Only `/api/profile/me/privacy` is called by `profile-api.js`.
3. **Duplicate Activity Endpoints:** `ProjectController` `GET /api/projects/{id}/activity` duplicates `ProjectActivityController` `GET /api/projects/{id}/activities`.
4. **Triple Role/Permission Models:** `WorkspaceRole` (`EmployeeController`), `WorkspaceRolePermission` (`#roles-grid-container` hidden in `settings.html:262`), `RolePermission` (`/api/settings/hierarchy-roles`), and V38 `OrgRole` (`/api/org-roles`).
5. **Duplicate Invitation Endpoints:** `EmployeeController` (`/api/employees/invitations*`) and `EmployeeInvitationController` (`/api/employee-invitations*`) both wrap `EmployeeInvitationService`.
6. **Duplicate Notifications vs Inbox:** `NotificationService` (`/api/notifications/*`) overlaps `InboxService` / `InboxEventService` (`/api/inbox/*`).
7. **Dead Frontend Stubs:**
   - `pages/calendar/meeting-detail/tabs/{activity,agenda,attachments,comments,overview,participants}/*` (18 empty files).
   - `pages/profile-page/tabs/role-views/{hr-overview,my-department,my-team,organization}/*.js` (4 broken stubs referencing `g.RoleSections`), `services/profile-permissions.js`, `services/profile-state.js`, `components/profile-sidebar/profile-sidebar.js`, `components/profile-tabs/profile-tabs.js`, `tabs/overview/overview.js`, `tabs/activity-work/activity-work.js`, and 20 unreferenced `.html` fragments.
   - `pages/workspace/tabs/overview/*`, `employees/tabs/team-structure/*`, `employees/tabs/roles-permissions/*`, `employees/tabs/employee-invitations/employee-invitations.*` (empty tab shells).
   - `dashboard.js` L1564–1660 (superseded daily update functions); `overview.html` L487–527 (`modal-insights-backdrop`).
8. **Unused Backend Code:** `DailyUpdateReminder` + `DailyUpdateReminderRepository` + `DailyUpdatePolicyService.isReminderDueNow`, `TaskSubtaskRepository`, `ProjectDocumentCollaborator` (no active writers), `ActivityService.resolveCurrentOrganization/User`, `WorkspaceDemoSeederService` (dev/test only), and `spring-boot-admin-starter-server` in `pom.xml`.

---

## 4. Prioritized Implementation Plan (For Stage 3 Approval)

1. **Phase A — Critical Fixes & Broken Core Flows (CRITICAL / HIGH):**
   - Fix `projects.js`, `project-tasks.js`, and `project-overview.js` DTO field & case mismatches so Projects, Tasks, Decisions, Knowledge, and Team cards render real DB data.
   - Fix `EmployeeService.mapInvitationToDto` token hash leak & `EmployeeInvitationService.findInvitationByRawToken` fallback; fix `GlobalSearchService` task/calendar permission checks; fix `ProjectService.getProjectOverview` document permission & active-member filtering.
   - Fix `register.js:883` (`verificationCode` payload) and remove/secure `SetupService` OTP behavior; fix `ProfileSharingService` fake `"DISPATCHED"` status & `LIVE` mode `workSummary`.
   - Fix `overview.js` dependency UUID-vs-name filter and `dep.project`/`dep.meta` field mismatch; fix `insights.js` decision resolution to call `/api/overview/decisions/{id}/action`.
2. **Phase B — Missing Backend Persistence & APIs (HIGH / MEDIUM):**
   - Add `PATCH /api/projects/{id}/status`, `PATCH /api/tasks/{id}/status` + `PATCH/DELETE /api/tasks/{id}`, `TaskSubtask` endpoints, `POST /api/projects/{id}/decisions`, and `PUT/DELETE /api/projects/{id}/documents/{docId}` — wire `project-detail.js`, `project-tasks.js`, and `project-documents.js`.
   - Persist `SavedSearch` (`GlobalSearchService` + `discovery.js`), wire `Calendar` drawer mutations (`calendar.js`) to backend endpoints, and fix `openTeamAvailabilityModal` `ReferenceError` with real backend availability endpoint.
   - Delegate `SettingsService.inviteMember` to `EmployeeInvitationService`; remove/implement fake `#btn-regenerate-api`; mark unconfigured `WorkspaceIntegration`s as `connected=false`.
   - Update `OverviewService.getInsightsData` to honor `range`/`teamId` filters with real DB metrics instead of synthetic `rate - 10` points.
3. **Phase C — Security, CSRF, URLs & Validation Hardening (MEDIUM):**
   - Add `auth.js` + `Api.get()` to `activity.html`/`activity.js`; add `csrfHeaders()` to `daily-update-modal.js`, `project-daily-updates.js`, and `settings.js` daily-update policy save.
   - Validate `companyLogo`/`profilePicture` in `SetupService` via `ImageStorageService` (reject SVG/XSS); validate `referenceImageUrl` in `DailyUpdateWorkflowService`; fix `MyProfileService.buildUpcomingSchedule` `employeeId` bug; fix broken notification URLs (`/pages/project/project.html`, `/pages/tasks/tasks.html`).
   - Externalize/secure `COOKIE_SECURE` guidance and `DevPortal` localhost/auth guard.
4. **Phase D — Cleanup & Flyway Verification (LOW / INFO):**
   - Remove verified dead stub files (`login.html` duplicate register markup, `meeting-detail/tabs/*`, `profile-page` broken stubs, unused workspace tab stubs) and unused `spring-boot-admin-starter-server` dependency in `pom.xml`.
   - Add PostgreSQL/Flyway validation test or profile check.


---

## Stage 4 Implementation & Verification Status (2026-12-14)
- **Step 1 (Critical Security):** Completed and verified (`DevPortalIntegrationTest`, `DefaultProfileDevPortalBlockedTest`, `EmployeeIntegrationTest`, `InvitationIntegrationTest`, `GlobalSearchIntegrationTest`, `ProjectDataSeparationIntegrationTest`, `SetupIntegrationTest`).
- **Step 2 (Phase A Fixes):** Completed (`projects.js`, `project-tasks.js`, `project-overview.js`, `overview.js`, `insights.js`, `register.js`, `SetupService`, `ProfileSharingService`). Backend tests passed (`OverviewIntegrationTest`, `SetupIntegrationTest`, `ProfileSharingIntegrationTest`).
- **Step 3 (Phase C Hardening):** Completed and verified (`DailyUpdateWorkflowIntegrationTest`, `MyProfileIntegrationTest`, `ProjectActivityIntegrationTest`, `SettingsIntegrationTest`, `MeetingWorkflowIntegrationTest`, `PersonalInboxIntegrationTest` — 27/27 passed).
- **Step 4 (Phase B Integration):** Completed and verified across Batch B1 (`ProjectIntegrationTest`, `ProjectDataSeparationIntegrationTest` — 20/20 passed), Batch B2 (`GlobalSearchIntegrationTest`, `OverviewIntegrationTest`, `CalendarIntegrationTest` — 14/14 passed), and Batch B3 (`SettingsIntegrationTest` — 10/10 passed).
- **Step 5 (Phase D Cleanup):** Removed verified unused `spring-boot-admin-starter-server` / `spring-boot-admin-dependencies` from `pom.xml`. Preserved page shells (`meeting-detail/tabs/*`, `login.html` legacy wizard) pending explicit deprecation.
- **Step 6 (Full Suite & Flyway):** Full Maven suite passed (**232 tests, 0 failures, 0 errors, 0 skipped**). Flyway migrations V1–V49 verified sequentially with 0 gaps. Live PostgreSQL/Testcontainers execution was **blocked** in this environment (Docker unavailable; local PostgreSQL requires unconfigured credentials).
