# BRICK — Missing Backend Implementation & Disconnected Features

| # | Severity | Module | Frontend Trigger / Location | Current Behavior | Required Backend / Integration Fix |
|---|---|---|---|---|---|
| 1 | **CRITICAL** | Provisioning | `SetupService.sendVerificationCode()` (`SetupService.java:88-119`) & `register.js:883` | Generates OTP in DB but never sends email; `register.js` sends `verificationCode: null` | Integrate mail delivery in `SetupService` and send `inputVerificationCode.value.trim()` in `register.js` |
| 2 | **CRITICAL** | Profile Sharing | `ProfileSharingService.sendShareEmail()` (`ProfileSharingService.java:424-476`) | Logs to console & returns `sent: true`, `deliveryStatus: "DISPATCHED"` | Integrate actual email transport or return accurate `LINK_ONLY` / failure state |
| 3 | **CRITICAL** | Insights | `insights.js:710-717` (Decision Resolve button) | Mutates `dec.status = 'resolved'` in JS memory only | Call `POST /api/overview/decisions/{id}/action` |
| 4 | **HIGH** | Insights | `OverviewService.getInsightsData()` (`OverviewService.java:490-538`) & `insights.js:34-76, 236` | Ignores period/team/compare filters; fabricates trendlines; no APIs for Collaboration, Key Insights, Saved Reports, Projects metric | Extend `GET /api/insights/data` with real time-series queries, collaboration handoff metrics, and saved-report persistence |
| 5 | **HIGH** | Tasks | `TaskController` & `project-tasks.js:804-954` | No `PATCH/DELETE /api/tasks/{id}`, no `/subtasks` endpoints (`TaskSubtask` entity & repo exist unused), no blocker resolution endpoint, no `GET /api/tasks/by-project/{id}` | Add task update/status/delete, subtask CRUD, and blocker resolution endpoints on `TaskController`/`TaskService` |
| 6 | **HIGH** | Project Docs & Decisions | `ProjectController` & `project-documents.js:263-648` | No `PUT/DELETE` for `ProjectDocument`, no `POST /decisions` (`ProjectDecision` exists), document creation & linked tasks are JS-only | Add document update/delete, task-document link, and decision create/resolve endpoints; wire `project-documents.js` |
| 7 | **HIGH** | Projects | `ProjectController` & `project-detail.js:214-224` | Project status button cycles in DOM only | Add `PATCH /api/projects/{id}/status` |
| 8 | **HIGH** | Calendar | `calendar.js:1647-1707` (Team Availability) & `2513-2653` (Side Drawer) | Team Availability throws `ReferenceError` & shows fake `PK/AR/SK/MJ` matrix; drawer edits save to `localStorage` | Add `GET /api/calendar/availability` and wire drawer notes/agenda/followups/RSVP to `CalendarController` / `MeetingResponseController` |
| 9 | **HIGH** | Discovery / Search | `GlobalSearchService.java:54, 483-500` & `discovery.js:565-614` | Saved searches stored in `ConcurrentHashMap`; workspace bookmarks & recently opened stored in `localStorage` | Create `saved_searches` / `workspace_bookmarks` DB persistence scoped to `(organization_id, user_id)` |
| 10 | **HIGH** | Settings | `settings.js:1170-1173` (`#btn-regenerate-api`) | Displays fake `'Workspace API key regenerated.'` toast with no backend call | Implement hashed workspace API key endpoints or remove the stub button |
| 11 | **HIGH** | Team Libraries | `team-libraries.js:396-599` | Star document, Invite member, Permissions, Settings, and Approve document modals are JS-only | Add Team Library backend persistence or wire to existing `/api/employee-invitations` & `/api/projects/documents` |
| 12 | **MEDIUM** | Auth | `login.js:77-89, 667-672` | Forgot Password & Social SSO buttons only show info alerts | Implement `/api/auth/forgot-password` + `/reset-password` or remove unsupported SSO buttons |
| 13 | **MEDIUM** | Workspace | `sidebar.js:190-195` | Workspace switcher only logs to console; `CustomUserDetailsService` always picks first membership | Add `POST /api/auth/switch-organization` updating session `SecurityContext` |
| 14 | **MEDIUM** | Dashboard | `dashboard.js:954, 1210, 1221, 1272, 1351-1360` | Unread Mentions modal & several action buttons are toast-only stubs | Wire to `/api/inbox?tab=MENTIONS`, document download, activity detail, and meeting URL |
| 15 | **MEDIUM** | Calendar | `GoogleCalendarWebhookController` & `CalendarSyncService` | `watchEvents()` is never called; Google push webhook never registered | Register watch channel on OAuth connect / sync enable when `webhookUrl` is configured |


---

## Stage 4 Update (2026-12-14)
- **Closed Missing Backend Implementations:**
  - `PATCH /api/projects/{id}/status` (`ProjectController` / `ProjectService`)
  - `POST /api/projects/{id}/decisions` (`ProjectController` / `ProjectService`)
  - `PUT /api/projects/{id}/documents/{docId}` & `DELETE /api/projects/{id}/documents/{docId}` (`ProjectController` / `ProjectService`)
  - `PATCH /api/tasks/{id}`, `DELETE /api/tasks/{id}`, `GET/POST/PATCH/DELETE /api/tasks/{id}/subtasks` (`TaskController` / `TaskService`)
  - `SavedSearch` entity + `SavedSearchRepository` + `V49__saved_searches.sql` + `DELETE /api/search/saved/{id}` (`GlobalSearchController` / `GlobalSearchService`)
  - `GET /api/calendar/availability` (`CalendarController` / `CalendarService`)
  - `OverviewService.getInsightsData(range, teamId)` real DB period calculations
  - `SettingsService.inviteMember` delegation to `EmployeeInvitationService`
- **Removed Stub:** `#btn-regenerate-api` in `settings.html` / `settings.js` (no API key auth model exists in the product).
