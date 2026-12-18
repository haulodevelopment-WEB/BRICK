# BRICK Stage 4 Implementation Changelog

## Step 1 — Critical Security Fixes
- `src/main/java/com/brick/common/validation/PasswordPolicyValidator.java`: Created shared password policy validator (8–128 chars, rejects common compromised passwords).
- `src/main/resources/application.yaml`, `application-local.yaml`, `src/test/resources/application-test.yaml`: Added `brick.dev-portal.enabled` (`false` in default, `true` in `local` and `test`).
- `src/main/java/com/brick/dev/controller/DevPortalController.java`: Added `@ConditionalOnProperty(name = "brick.dev-portal.enabled", havingValue = "true")`.
- `src/main/java/com/brick/security/SecurityConfig.java`: Restricted `/api/dev/**` to loopback IPs when `brick.dev-portal.enabled=true`.
- `src/main/java/com/brick/employee/service/EmployeeService.java`: Redacted `token` and `inviteUrl` in `mapInvitationToDto`.
- `src/main/java/com/brick/employee/service/EmployeeInvitationService.java`: Removed raw-hash fallback in `findInvitationByRawToken`; enforced `PasswordPolicyValidator` in `acceptInvitation`.
- `src/main/java/com/brick/search/service/GlobalSearchService.java`: Added `accessService.canViewTask` and `accessService.canViewCalendarEvent` checks.
- `src/main/java/com/brick/project/service/ProjectService.java`: Filtered `knowledgeDocuments` by `MODULE_DOCUMENTS` `ACTION_VIEW` + `canViewProjectDocument` and `projectMembers` by `ACTIVE` status in `getProjectOverview`.
- `src/main/java/com/brick/provisioning/service/SetupService.java`: Enforced `PasswordPolicyValidator` and added `sanitizeAndValidateImageReference`.

## Step 2 — Phase A Functionality Fixes
- `src/main/resources/static/pages/projects/projects.js`, `project-tasks.js`, `project-overview.js`: Aligned DTO field names.
- `src/main/resources/static/pages/overview/overview.js`: Fixed team dependency filter and field mapping.
- `src/main/resources/static/pages/overview/insights/insights.js`: Wired decision resolution to `POST /api/overview/decisions/{id}/action`.
- `src/main/resources/static/pages/login-register/register/register.js`: Submitted `verificationCode` input value.
- `src/main/java/com/brick/provisioning/service/SetupService.java`: Added optional `JavaMailSender` dispatch in `sendVerificationCode` with accurate `deliveryStatus`.
- `src/main/java/com/brick/profile/sharing/service/ProfileSharingService.java`: Added optional `JavaMailSender` dispatch in `shareByEmail` (`sent: false`, `deliveryStatus: "NOT_CONFIGURED"` when unconfigured) and live `workSummary`/`teamResponsibility`/`accessRoleName` computation.

## Step 3 — Phase C Security & Validation Hardening
- `src/main/java/com/brick/dailyupdate/service/DailyUpdateWorkflowService.java`: Validated `referenceImageUrl` with `validateSafeAttachmentUrl`.
- `src/main/java/com/brick/profile/service/MyProfileService.java`: Fixed `ON_LEAVE` lookup to use `employee.getId()`.
- `src/main/java/com/brick/project/service/ProjectService.java` & `src/main/java/com/brick/task/service/TaskService.java`: Fixed notification deep-link URLs to `/pages/projects/project-tabs/project-detail/project-detail.html?id=...` and `/pages/projects/projects.html`.
- `src/main/java/com/brick/project/activity/service/ProjectActivityExportService.java`: Neutralized CSV formula prefixes (`=`, `+`, `-`, `@`, `\t`, `\r`) in `csvCell`.
- `src/main/java/com/brick/inbox/service/PersonalInboxService.java` & `src/main/java/com/brick/meeting/service/MeetingService.java`: Enforced `canViewTask`, `requireCanViewEmployee`, `requireCanViewTeam`, and `requireCanViewDepartment` on linked records.
- `.env.example`: Documented `COOKIE_SECURE`, `BRICK_TOKEN_ENCRYPTION_KEY`, `APP_BASE_URL`, `BRICK_DEV_PORTAL_ENABLED`, and Google Calendar OAuth variables.
- `src/main/resources/static/pages/activity/activity.html` & `activity.js`: Added `auth.js` and 401 redirect.
- `src/main/resources/static/shared/components/daily-update-modal.js`, `project-daily-updates.js`, `settings.js`: Added `window.Api.csrfHeaders()` to mutation requests.

## Step 4 — Phase B Backend Persistence & API Integration
- **Batch B1:** Added `UpdateProjectStatusRequestDto`, `CreateProjectDecisionRequestDto`, `ProjectDecisionResponseDto`, `UpdateProjectDocumentRequestDto`, `UpdateTaskRequestDto`, `TaskSubtaskDto`, `TaskSubtaskRequestDto`; added endpoints on `ProjectController` (`PATCH /{id}/status`, `POST /{id}/decisions`, `PUT/DELETE /{id}/documents/{docId}`) and `TaskController` (`PATCH/DELETE /{id}`, `GET/POST/PATCH/DELETE /{id}/subtasks`); wired `project-detail.js`, `project-tasks.js`, and `project-documents.js`.
- **Batch B2:** Added `V49__saved_searches.sql`, `SavedSearch` entity, `SavedSearchRepository`, DB-backed `GlobalSearchService` saved searches + `DELETE /api/search/saved/{id}`, `discovery.js` bookmark persistence, `GET /api/calendar/availability`, `calendar.js` `openTeamAvailabilityModal` fix + drawer persistence, and `OverviewService.getInsightsData(range, teamId)` real DB period calculations.
- **Batch B3:** Delegated `SettingsService.inviteMember` to `EmployeeInvitationService`, removed `#btn-regenerate-api` stub from `settings.html`/`settings.js`, and wired `team-libraries.js` modals to real endpoints/pages.

## Step 5 — Phase D Verified Cleanup
- `pom.xml`: Removed unused `spring-boot-admin-starter-server`, `spring-boot-admin-dependencies`, and `<spring-boot-admin.version>`.

## Step 6 — Tests & Audit Documentation
- Added `testBatchB1ProjectStatusDecisionDocumentAndTaskSubtaskCrud` to `ProjectIntegrationTest.java`.
- Updated `GlobalSearchIntegrationTest.java` and `SettingsIntegrationTest.java` cleanup order for `saved_searches` and `employee_invitation_*`.
- Updated all 6 audit documents in `docs/audit/` and created `IMPLEMENTATION_CHANGELOG.md` and `FINAL_VERIFICATION_REPORT.md`.
