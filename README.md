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

### Planned Stage 2 Cleanup (Deprecated)

The following items are deprecated and scheduled for removal in Stage 2 cleanup (after live QA):
* `POST /api/setup/register-company`, `SetupRegisterMapper`, and `RegisterRequestDto` (replaced by `POST /api/setup/register` and `SetupRegisterRequest`).

---

## 📄 License

Proprietary © Brick. All rights reserved.
