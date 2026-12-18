# BRICK — Security & Data Isolation Audit

| # | Severity | Area | File Path & Line(s) | Finding | Recommended Remediation |
|---|---|---|---|---|---|
| 1 | **CRITICAL** | Dev Portal Exposure | `SecurityConfig.java:94-97, 158-160`; `DevPortalController.java:23-81`; `DevPortalService.java:162-208, 586-665` | When `dev`, `local`, or `test` profile is active, `/api/dev/**` is `permitAll()` and CSRF-exempt, allowing unauthenticated table dumps, password resets, and passwordless `loginAsUser` | Restrict `/api/dev/**` to `dev`/`local` only (never `test`), require loopback IP + explicit dev secret/auth |
| 2 | **HIGH** | Invitation Token Hash Leak & Bypass | `EmployeeService.java:1070-1071`; `EmployeeInvitationService.java:1049-1053` | `GET /api/employees` returns `inv.getToken()` (the SHA-256 hash) in `token`/`inviteUrl`, and `findInvitationByRawToken` falls back to matching the hashed string directly | Omit `token`/`inviteUrl` from `EmployeeService.mapInvitationToDto()` and remove raw-hash fallback |
| 3 | **HIGH** | Search Authorization Bypass | `GlobalSearchService.java:356-358, 407-412, 457-469` | `getConnectedContext` skips `canViewTask` for standalone tasks (`project == null`) and project tasks, and skips `canViewCalendarEvent` for non-personal calendar events | Enforce `accessService.canViewTask(...)` and `accessService.canViewCalendarEvent(...)` on all returned records |
| 4 | **HIGH** | Project Document & Member Isolation | `ProjectService.java:1458, 1464` | `getProjectOverview` returns `knowledgeDocuments` without `MODULE_DOCUMENTS` / `canViewProjectDocument` checks, and includes revoked `ProjectMember`s | Filter `knowledgeDocuments` with `canViewProjectDocument` and filter members by `status = ACTIVE` |
| 5 | **HIGH** | Unvalidated SVG / Data URLs on Setup | `SetupService.java:222, 267`; `register.html:324`; `register.js:854, 887` | Accepts raw base64 `companyLogo` & `profilePicture` including `image/svg+xml` without `ImageStorageService` magic-byte validation | Validate & store via `ImageStorageService` (reject SVG/non-raster) |
| 6 | **HIGH** | Public Shared Profile Email in URL | `PublicSharedProfileController.java:39-50` | `GET /api/shared/profile/{token}/download` accepts `email` in query string (leaks PII to logs) and fails for password-protected links | Remove `GET` download endpoint or use short-lived verification token |
| 7 | **MEDIUM** | Cookie Secure Default | `application.yaml:47` | `COOKIE_SECURE` defaults to `false` | Require `COOKIE_SECURE=true` in production deployment config |
| 8 | **MEDIUM** | Daily Update `referenceImageUrl` | `DailyUpdateWorkflowService.java:850-853` | `referenceImageUrl` is not validated with `validateSafeAttachmentUrl` (unlike `attachments` and legacy `DailyUpdateService`) | Validate `referenceImageUrl` via `validateSafeAttachmentUrl` |
| 9 | **MEDIUM** | Missing CSRF Header on Frontend Mutations | `daily-update-modal.js:638, 675, 726, 753`; `project-daily-updates.js:316, 337, 357, 374`; `settings.js:906-910` | Direct `fetch()` calls omit `window.Api.csrfHeaders()` | Route through `Api` helper or include `csrfHeaders()` |
| 10 | **MEDIUM** | Missing `canViewTask` / `canViewEmployee` | `PersonalInboxService.java:1370, 1390-1395`; `MeetingService.java:1077-1082` | Related-record resolvers verify org membership but skip `canViewTask` / `canViewEmployee` | Enforce `accessService.canViewTask` & `canViewEmployee` |
| 11 | **MEDIUM** | Arbitrary External Action URLs in Inbox | `InboxService.java:186-195, 793-800` | Any active org member can `POST /api/inbox` to another member with an external `https://` `actionUrl` | Restrict `actionUrl` to internal relative paths `/` or restrict `POST /api/inbox` |
| 12 | **MEDIUM** | Frontend-Only Compromised Password Check | `register.js:7-10` vs `SetupService.java` | Common/compromised password check exists only in JS | Enforce password policy in backend `SetupService` & `EmployeeInvitationService` |
| 13 | **MEDIUM** | CSV Formula Injection | `ProjectActivityExportService.java:22-43` | CSV export does not prefix leading `=`, `+`, `-`, `@` characters | Sanitize formula-prefixed cells before quoting |
| 14 | **LOW** | Legacy Mention Leak | `ProjectActivityService.java:1015-1021` | `\|\| !text.contains("@")` treats any `isMention=true` event without `@` as mentioning every user | Remove `!text.contains("@")` fallback |


---

## Stage 4 Update (2026-12-14)
- **Security Findings Resolved:**
  - Dev Portal gated on `brick.dev-portal.enabled=true` (default `false`) + loopback IP restriction in `SecurityConfig`.
  - Invitation SHA-256 token hashes stripped from `EmployeeService.mapInvitationToDto`; raw-hash fallback removed in `EmployeeInvitationService`.
  - `PasswordPolicyValidator` enforced in `SetupService` and `EmployeeInvitationService`.
  - `GlobalSearchService` now enforces `canViewTask` and `canViewCalendarEvent`.
  - `ProjectService.getProjectOverview` now filters `knowledgeDocuments` by `MODULE_DOCUMENTS` `ACTION_VIEW` + `canViewProjectDocument` and `projectMembers` by `ACTIVE` status.
  - `SetupService` validates and rejects SVG/script image payloads; `DailyUpdateWorkflowService` validates `referenceImageUrl` via `validateSafeAttachmentUrl`.
  - `ProjectActivityExportService.csvCell` neutralizes CSV formula injection prefixes (`=`, `+`, `-`, `@`, `\t`, `\r`).
  - `PersonalInboxService` and `MeetingService` enforce `canViewTask`, `requireCanViewEmployee`, `requireCanViewTeam`, and `requireCanViewDepartment` on linked records.
  - `activity.html` / `activity.js` wired with `auth.js` and 401 login redirect; `daily-update-modal.js`, `project-daily-updates.js`, and `settings.js` wired with `window.Api.csrfHeaders()`.
  - `.env.example` updated with `COOKIE_SECURE=true`, `BRICK_TOKEN_ENCRYPTION_KEY`, `APP_BASE_URL`, `BRICK_DEV_PORTAL_ENABLED=false`, and Google Calendar env vars.
