# BRICK — Hardcoded Values Register

Classification per audit specification:
- **Category A:** Hardcoded business data — **replace**
- **Category B:** Mock and dummy data — **remove**
- **Category C:** Hardcoded configuration — **centralize**
- **Category D:** Legitimate constants — **preserve**
- **Category E:** Sensitive values — **secure**

---

| # | Cat | Severity | File Path | Line(s) | Existing Implementation | Problem & Expected Backend/Config Replacement |
|---|---|---|---|---|---|---|
| 1 | **B** | CRITICAL | `src/main/java/com/brick/profile/sharing/service/ProfileSharingService.java` | 424–476 | Logs email & returns `.sent(true).deliveryStatus("DISPATCHED")` | No email is sent; dispatch via mail transport or return `LINK_ONLY` / error when unconfigured |
| 2 | **B** | CRITICAL | `src/main/resources/static/pages/overview/insights/insights.js` | 710–717 | Mutates `dec.status = 'resolved'` in memory only | Never persisted; call `POST /api/overview/decisions/{id}/action` |
| 3 | **B** | HIGH | `src/main/java/com/brick/overview/service/OverviewService.java` | 490–538 | Loops `7/30/90/ytd` with identical rates, synthetic `rate - 10` chart points, `cycleTime("--")`, `satisfaction("--")` | Ignores filters & fabricates chart data; compute real bucketed DB metrics |
| 4 | **B** | HIGH | `src/main/resources/static/pages/overview/insights/insights.js` | 930–933 | Hardcodes benchmark targets `'85%'`, `'2.0d'`, `'1.5d'`, `'2.5d'` | Remove fabricated benchmarks or load from workspace policy |
| 5 | **B** | HIGH | `src/main/resources/static/pages/calendar/calendar-page/calendar.js` | 1679–1707 | `renderTeamMatrix()` hardcodes `PK`, `AR`, `SK`, `MJ` busy/free slots | Replace with `/api/calendar/availability?date=...` backed by real events |
| 6 | **B** | HIGH | `src/main/resources/static/pages/workspace/team-libraries/team-libraries.js` | 28–61, 473–599 | Hardcoded `COLLECTIONS` array; fake Invite, Permissions, Settings, Approve modals | Connect to backend library/document/invitation APIs |
| 7 | **B** | HIGH | `src/main/resources/static/pages/settings/settings.js` | 1170–1173 | `#btn-regenerate-api` shows fake toast `'Workspace API key regenerated.'` | Implement `/api/settings/api-key/regenerate` or remove stub |
| 8 | **A** | HIGH | `src/main/java/com/brick/settings/service/SettingsService.java` | 253–289 | `inviteMember` hardcodes `"General"`, `"Product Contributor"`, `"peach"`, `"Full-time"`, `"Remote"` | Delegate to `EmployeeInvitationService.inviteEmployee()` |
| 9 | **B** | HIGH | `src/main/resources/static/pages/projects/project-tabs/project-tasks/project-tasks.js` | 804–954 | Subtask/blocker/complete actions mutate JS objects (`'MJ'`, `'31 Oct'`) | Persist via `PATCH /api/tasks/{id}/*` & `TaskSubtask` APIs |
| 10 | **B** | HIGH | `src/main/resources/static/pages/projects/project-tabs/project-documents/project-documents.js` | 263–286, 554–648 | `handleNewDoc`, `T-0XX`, `DEC-0XX` created in memory with `setTimeout` | Persist via `POST /api/projects/documents`, `POST /api/tasks`, `POST /api/projects/{id}/decisions` |
| 11 | **A** | MEDIUM | `src/main/java/com/brick/settings/service/SettingsService.java` | 1144–1216 | Seeds `google` (`connected=true`), `auth` (`mfaEnforced=true`, `ssoProvider="Google Workspace"`) | Default unconfigured integrations to `connected=false` |
| 12 | **A** | MEDIUM | `src/main/resources/static/pages/calendar/calendar-page/calendar.js` | 117–121, 1331, 1364, 1371–1374 | Fabricates `meet.google.com/...` URL, hardcodes `· IST`, `'Saved 5 min ago'`, sample decision text | Use real `meetingLink`, user timezone, and empty state |
| 13 | **A** | MEDIUM | `src/main/resources/static/pages/calendar/meeting-detail/meeting-detail.js` | 285, 430 | Hardcodes `· IST` and `'PK'` fallback initials | Use user/event timezone and actual assignee initials |
| 14 | **A** | MEDIUM | `src/main/java/com/brick/calendar/service/CalendarService.java` | 130, 379, 530 | `"Today · %s – %s"`, `"Saved just now"`, `"Lead Designer"` fallback | Compute actual date label, use real `Instant`, and actual job title |
| 15 | **A** | MEDIUM | `src/main/resources/static/pages/calendar/calendar-page/calendar.html` | 54, 546–549 | Hardcodes `YOUR WORKSPACE / 05` and `<option>General Work</option>` | Load `/api/projects` dynamically |
| 16 | **A** | MEDIUM | `src/main/resources/static/pages/discovery/discovery.html` | 52, 67, 106–121, 139 | Pre-fills `"mobile navigation"` and hardcoded counts `24`, `6`, `8`, `3`, `2` | Clear default search value and set initial counts to `0` |
| 17 | **A** | MEDIUM | `src/main/resources/static/pages/dashboard/dashboard.js` | 1351–1360 | Hardcodes `'Unread Mentions (00)'` modal | Wire to `/api/inbox?tab=MENTIONS` or remove |
| 18 | **A** | MEDIUM | `src/main/java/com/brick/dashboard/service/DashboardService.java` | 200, 276 | Hardcodes `"09:42"` and `"09:00"` fallback time strings | Use `null` / `"All day"` / real timestamp |
| 19 | **A** | MEDIUM | `src/main/java/com/brick/project/service/ProjectMilestoneService.java` | 386–397 | `initializeLifecycleTemplate` marks first 5 of 9 stages `COMPLETED` | Initialize new project stages as `UPCOMING` / `CURRENT` |
| 20 | **A** | MEDIUM | `src/main/java/com/brick/project/service/ProjectService.java` | 208, 1706, 1941–2014 | Hardcoded `"YOUR WORKSPACE / 02"`, `"1.2 MB"`, `"Updated recently"`, `attachmentsCount(0)` | Compute real size/counts or return `null`/real metadata |
| 21 | **A** | MEDIUM | `src/main/resources/static/pages/projects/project-tabs/project-tasks/project-tasks.js` | 407–769, 937, 961 | Hardcoded fallbacks `'28 Oct'`, `'Milestone 06'`, `'MJ'`, `'12h'`, `'T-009'` | Render `—` / empty state when backend value is null |
| 22 | **A** | MEDIUM | `src/main/resources/static/pages/projects/project-tabs/project-documents/project-documents.js` | 540 | Hardcoded due dates `['28 Oct 2026', '30 Oct 2026', '05 Nov 2026', '15 Nov 2026']` | Use `<input type="date">` |
| 23 | **A** | MEDIUM | `src/main/resources/static/pages/projects/project-tabs/project-tasks/project-tasks.html` | 507–713 | Hardcoded demo drawer (`Implement desktop layout`, `T-009`, `CMS content not finalised`) | Clear static demo HTML before hydration |
| 24 | **A** | MEDIUM | `src/main/java/com/brick/provisioning/service/SetupService.java` | 216–245, 287–293 | Hardcodes `"100 Innovation Way"`, `"San Francisco"`, `"United States"` when omitted | Keep optional address fields `null` if not provided |
| 25 | **A** | MEDIUM | `src/main/resources/static/fragments/company-data/company-data.js` | 13–59 | Fake phone `+1 (555) 019-2834` & `100 Innovation Way` | Replace with real support contact or backend config |
| 26 | **A** | LOW | `src/main/resources/static/fragments/navbar/navbar.html`, `sidebar.html`, `activity.html`, `dashboard.html`, `overview.html`, `projects.html`, `project-detail.html`, `project-overview.html`, `project-documents.html` | Various | Hardcoded `2026` dates, `TD` initials, `>3<` badge, `09/03/02/04` KPI placeholders | Replace with neutral `--` / `0` / `Loading...` |
| 27 | **A** | LOW | `src/main/java/com/brick/settings/service/SettingsService.java` | 142–145 | Hardcodes `"Product Designer"`, `"AC"` initials, `"pk"` theme fallback | Use `"Member"` & computed initials |
| 28 | **E** | HIGH | `src/main/java/com/brick/dev/service/WorkspaceDemoSeederService.java` & `DevPortalService.java` | 93, 599–604 | Hardcoded `DEFAULT_SEED_PASSWORD = "Password123!"` & `<Name>@Brick26!` | Externalize seed password to dev-only config property |
| 29 | **E** | MEDIUM | `src/main/resources/application-local.yaml` & `TokenEncryptionService.java` | 25 / 80–89 | Fallback encryption secret `brick-dev-token-encryption-key-change-in-prod` | Safe in local/dev only; throws in prod if `BRICK_TOKEN_ENCRYPTION_KEY` missing |
| 30 | **C** | MEDIUM | `src/main/resources/application.yaml` | 47 | `COOKIE_SECURE` defaults to `false` | Document & enforce `COOKIE_SECURE=true` in production |
| 31 | **D** | INFO | `PermissionCatalogRegistry.java`, `PermissionActionCode.java`, `PermissionScopeType.java`, `theme.css` | — | Permission codes, enums, status codes, CSS tokens | **Preserve** (legitimate system constants) |


---

## Stage 4 Update (2026-12-14)
- **Resolved Hardcoded / Client-Only Items:**
  - `projects.js`, `project-tasks.js`, `project-overview.js`, `overview.js`, `insights.js`: aligned DTO field names and removed client-side UUID-vs-name mismatch and fake `"d overdue"` formatting.
  - `project-detail.js`: status switcher now persists via `PATCH /api/projects/{id}/status`.
  - `project-tasks.js`: subtask creation and toggles now persist via `/api/tasks/{id}/subtasks` instead of `sub-${Date.now()}`.
  - `project-documents.js`: removed `setTimeout` fake task creation (`T-0xx`), fake `DEC-0xx` decisions, and `doc-${Date.now()}` memory-only docs; wired to `/api/tasks`, `/api/projects/{id}/decisions`, and `/api/projects/documents`.
  - `discovery.js`: workspace bookmarks now persist to `/api/search/saved` (`category=BOOKMARK`) instead of `localStorage`.
  - `calendar.js`: fixed `openTeamAvailabilityModal` `ReferenceError` and wired drawer agenda/notes/follow-ups to `/api/calendar/events/{id}/*`.
  - `settings.html` / `settings.js`: removed `#btn-regenerate-api` fake toast stub.
  - `ProfileSharingService`: `LIVE` mode now computes `workSummary`, `teamResponsibility`, and `accessRoleName`; email sharing reports `sent: false`, `deliveryStatus: "NOT_CONFIGURED"` when no `JavaMailSender` bean is configured.
