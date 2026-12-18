<#
.SYNOPSIS
    Populates the live halulo workspace with Projects (with milestones & full team/member assignments),
    bespoke Tasks assigned to every active employee (49/49), and unified Calendar Invites / Meetings
    (with PENDING invitations & Inbox actions) via BRICK's authenticated REST APIs.
#>
[CmdletBinding()]
param(
    [string]$BaseUrl = "http://localhost:8080",
    [string]$OwnerEmail = "sivasurya.official.8@gmail.com",
    [string]$DefaultPassword = "Password123!"
)

$ErrorActionPreference = "Stop"

function Invoke-BrickJson {
    param(
        [string]$Method,
        [string]$Url,
        [Microsoft.PowerShell.Commands.WebRequestSession]$Session,
        [object]$Body = $null
    )
    $headers = @{ "Accept" = "application/json" }
    if ($Session -and $Session.Cookies) {
        $uriObj = [System.Uri]$Url
        $cookies = $Session.Cookies.GetCookies($uriObj)
        $xsrf = $cookies | Where-Object { $_.Name -eq "XSRF-TOKEN" } | Select-Object -First 1
        if ($xsrf) {
            $headers["X-XSRF-TOKEN"] = [System.Uri]::UnescapeDataString($xsrf.Value)
        }
    }
    $params = @{
        Uri             = $Url
        Method          = $Method
        WebSession      = $Session
        Headers         = $headers
        UseBasicParsing = $true
    }
    if ($null -ne $Body) {
        $params["ContentType"] = "application/json; charset=utf-8"
        $params["Body"] = ($Body | ConvertTo-Json -Depth 12)
    }
    try {
        $resp = Invoke-WebRequest @params
    } catch {
        $detail = $_.Exception.Message
        if ($_.Exception.Response) {
            try {
                $sr = New-Object System.IO.StreamReader($_.Exception.Response.GetResponseStream())
                $detail = $sr.ReadToEnd()
                $sr.Close()
            } catch {}
        }
        throw "HTTP $Method $Url failed: $detail"
    }
    if ([string]::IsNullOrWhiteSpace($resp.Content)) {
        return $null
    }
    return ($resp.Content | ConvertFrom-Json)
}

function Login-BrickUser {
    param([string]$Email)
    $s = New-Object Microsoft.PowerShell.Commands.WebRequestSession
    $loginRes = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/auth/login" -Session $s -Body @{
        email    = $Email
        password = $DefaultPassword
    }
    $isAuth = ($loginRes.data -and $loginRes.data.authenticated) -or $loginRes.authenticated
    if (-not $isAuth) {
        throw "Failed to authenticate $Email"
    }
    return $s
}

Write-Host "1. Authenticating as Owner ($OwnerEmail) and loading directory..."
$sessions = @{}
$sessions[$OwnerEmail.ToLowerInvariant()] = Login-BrickUser -Email $OwnerEmail
$ownerSession = $sessions[$OwnerEmail.ToLowerInvariant()]

$empDir = Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/employees" -Session $ownerSession
$depts = Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/departments" -Session $ownerSession
$teams = Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/teams" -Session $ownerSession

$empByEmail = @{}
foreach ($e in $empDir.employees) {
    if ($e.email) {
        $empByEmail[$e.email.ToLowerInvariant()] = $e
    }
}
$deptByName = @{}
foreach ($d in $depts) {
    $deptByName[$d.name.ToLowerInvariant()] = $d
}
$teamByName = @{}
foreach ($t in $teams) {
    $teamByName[$t.name.ToLowerInvariant()] = $t
}

# Preload existing items for idempotency
$projDashboardBefore = Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/projects/data" -Session $ownerSession
$existingProjectsByName = @{}
foreach ($p in $projDashboardBefore.projects) {
    $existingProjectsByName[$p.name.ToLowerInvariant()] = $p.id
}

$tasksBefore = Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/tasks" -Session $ownerSession
$existingTasksByKey = @{}
foreach ($t in $tasksBefore) {
    $existingTasksByKey[($t.title + "|" + $t.tag).ToLowerInvariant()] = $t.id
}

$meetingsBefore = Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/meetings" -Session $ownerSession
$existingMeetingsByTitle = @{}
foreach ($m in $meetingsBefore) {
    $existingMeetingsByTitle[$m.title.ToLowerInvariant()] = $m.id
}

# Dates (Asia/Kolkata aligned, guaranteed future schedule times)
$now = Get-Date
$todayStr = $now.ToString("yyyy-MM-dd")
$eveningDateStr = if ($now.Hour -ge 18) { $now.AddDays(1).ToString("yyyy-MM-dd") } else { $todayStr }
$day1Str = $now.AddDays(1).ToString("yyyy-MM-dd")
$day2Str = $now.AddDays(2).ToString("yyyy-MM-dd")
$day3Str = $now.AddDays(3).ToString("yyyy-MM-dd")
$day5Str = $now.AddDays(5).ToString("yyyy-MM-dd")
$day14Str = $now.AddDays(14).ToString("yyyy-MM-dd")
$startStr = $todayStr

Write-Host "2. Creating Projects and initializing Milestones..."

$projectSpecs = @(
    @{
        Key          = "ORG-GOV"
        Code         = "PRJ-001"
        Name         = "halulo Workspace Governance & 2027 Roadmap"
        Description  = "Executive strategic roadmap covering cross-department alignment, security posture, and Q1 delivery targets."
        Goals        = "Align Development, Design, and Operations OKRs across halulo for Q1 2027."
        Deliverables = "Executive KPI Scorecard, Quarterly Milestone Charter, Resource Allocation Matrix"
        Priority     = "HIGH"
        Category     = "Strategy"
        DueDate      = $now.AddDays(45).ToString("yyyy-MM-dd")
        OwnerEmail   = $OwnerEmail
        LeadEmail    = $null
        DeptName     = $null
        TeamNames    = @()
        MemberEmails = @("john.head@halulo.brick.app", "sarah.head@halulo.brick.app", "vikram.head@halulo.brick.app")
    },
    @{
        Key          = "DEPT-DEV"
        Code         = "PRJ-002"
        Name         = "Development Platform Q1 Core Architecture"
        Description  = "Department-wide engineering initiative unifying backend APIs, web interface performance, and automated QA pipelines."
        Goals        = "Ship resilient multi-tenant platform upgrades with 99.95% reliability and automated release gates."
        Deliverables = "Core Service Contracts, Web Shell Modernization, Full CI Verification Suite"
        Priority     = "HIGH"
        Category     = "Engineering"
        DueDate      = $now.AddDays(35).ToString("yyyy-MM-dd")
        OwnerEmail   = "john.head@halulo.brick.app"
        LeadEmail    = $null
        DeptName     = "Development"
        TeamNames    = @("Backend Development", "Frontend & Web", "Platform & QA")
        MemberEmails = @(
            "alex.dev@halulo.brick.app", "peter.dev@halulo.brick.app", "robert.dev@halulo.brick.app", "maya.dev@halulo.brick.app", "rohan.dev@halulo.brick.app",
            "priya.dev@halulo.brick.app", "ananya.dev@halulo.brick.app", "karan.dev@halulo.brick.app", "lucas.dev@halulo.brick.app", "zoe.dev@halulo.brick.app",
            "marcus.dev@halulo.brick.app", "neha.dev@halulo.brick.app", "ethan.dev@halulo.brick.app", "diya.dev@halulo.brick.app", "sam.dev@halulo.brick.app"
        )
    },
    @{
        Key          = "DEPT-DES"
        Code         = "PRJ-003"
        Name         = "Design System & Unified Experience 2.0"
        Description  = "Department-wide creative direction aligning UI/UX workflows, design tokens, and validated customer research."
        Goals        = "Establish consistent editorial interfaces across BRICK portals with WCAG AA compliance."
        Deliverables = "Figma Token Library, Core Workspace Flows, Quarterly User Research Synthesis"
        Priority     = "HIGH"
        Category     = "Design"
        DueDate      = $now.AddDays(32).ToString("yyyy-MM-dd")
        OwnerEmail   = "sarah.head@halulo.brick.app"
        LeadEmail    = $null
        DeptName     = "Design"
        TeamNames    = @("UI/UX Product Design", "Design Systems", "Brand & Research")
        MemberEmails = @(
            "david.des@halulo.brick.app", "chloe.des@halulo.brick.app", "liam.des@halulo.brick.app", "nadia.des@halulo.brick.app", "ava.des@halulo.brick.app",
            "claire.des@halulo.brick.app", "noah.des@halulo.brick.app", "sophia.des@halulo.brick.app", "ryan.des@halulo.brick.app", "tara.des@halulo.brick.app",
            "owen.des@halulo.brick.app", "meera.des@halulo.brick.app", "leo.des@halulo.brick.app", "aria.des@halulo.brick.app", "nina.des@halulo.brick.app"
        )
    },
    @{
        Key          = "DEPT-OPS"
        Code         = "PRJ-004"
        Name         = "Operations Reliability & SOC 2 Readiness"
        Description  = "Department-wide operational governance covering PostgreSQL DR readiness, PMO delivery cadence, and SOC 2 compliance."
        Goals        = "Maintain zero-downtime operations, predictable cross-team delivery, and complete RBAC audit coverage."
        Deliverables = "DR Runbooks, Capacity & Risk Dashboard, SOC 2 Control Attestation"
        Priority     = "HIGH"
        Category     = "Operations"
        DueDate      = $now.AddDays(38).ToString("yyyy-MM-dd")
        OwnerEmail   = "vikram.head@halulo.brick.app"
        LeadEmail    = $null
        DeptName     = "Operations"
        TeamNames    = @("Cloud & DevOps", "Delivery & PMO", "Security & Compliance")
        MemberEmails = @(
            "elena.ops@halulo.brick.app", "arjun.ops@halulo.brick.app", "hannah.ops@halulo.brick.app", "tarun.ops@halulo.brick.app", "gabe.ops@halulo.brick.app",
            "victor.ops@halulo.brick.app", "riya.ops@halulo.brick.app", "isaac.ops@halulo.brick.app", "nisha.ops@halulo.brick.app", "omar.ops@halulo.brick.app",
            "kiran.ops@halulo.brick.app", "tanya.ops@halulo.brick.app", "joel.ops@halulo.brick.app", "kavya.ops@halulo.brick.app", "max.ops@halulo.brick.app"
        )
    },
    @{
        Key          = "TEAM-BE"
        Code         = "PRJ-005"
        Name         = "Backend Core API Modernization"
        Description  = "Harden Spring Boot REST contracts, database indexing, RBAC visibility enforcement, and audit logging."
        Goals        = "Sub-50ms P95 response times and strict hierarchy RBAC across all API endpoints."
        Deliverables = "OpenAPI Schema Sync, Flyway Index Pack, Security Filter Coverage"
        Priority     = "HIGH"
        Category     = "Backend"
        DueDate      = $now.AddDays(24).ToString("yyyy-MM-dd")
        OwnerEmail   = "alex.dev@halulo.brick.app"
        LeadEmail    = "alex.dev@halulo.brick.app"
        DeptName     = "Development"
        TeamNames    = @("Backend Development")
        MemberEmails = @("john.head@halulo.brick.app", "peter.dev@halulo.brick.app", "robert.dev@halulo.brick.app", "maya.dev@halulo.brick.app", "rohan.dev@halulo.brick.app")
    },
    @{
        Key          = "TEAM-FE"
        Code         = "PRJ-006"
        Name         = "Next-Gen Workspace UI Shell"
        Description  = "Deliver responsive editorial dashboards, accessible modals, and snappy client state synchronization."
        Goals        = "Zero layout shift across Today, Projects, Tasks, and Calendar screens."
        Deliverables = "Responsive Sidebar Shell, Accessible Modal Kit, Asset Bundle Optimization"
        Priority     = "HIGH"
        Category     = "Frontend"
        DueDate      = $now.AddDays(25).ToString("yyyy-MM-dd")
        OwnerEmail   = "priya.dev@halulo.brick.app"
        LeadEmail    = "priya.dev@halulo.brick.app"
        DeptName     = "Development"
        TeamNames    = @("Frontend & Web")
        MemberEmails = @("john.head@halulo.brick.app", "ananya.dev@halulo.brick.app", "karan.dev@halulo.brick.app", "lucas.dev@halulo.brick.app", "zoe.dev@halulo.brick.app")
    },
    @{
        Key          = "TEAM-QA"
        Code         = "PRJ-007"
        Name         = "Automated E2E Quality Gate & CI"
        Description  = "Expand automated integration regression suites, RBAC permission assertions, and continuous release verification."
        Goals        = "100% green automated build verification before every release promotion."
        Deliverables = "RBAC Regression Pack, API Contract Test Matrix, Release Sign-off Checklist"
        Priority     = "MEDIUM"
        Category     = "Quality"
        DueDate      = $now.AddDays(26).ToString("yyyy-MM-dd")
        OwnerEmail   = "marcus.dev@halulo.brick.app"
        LeadEmail    = "marcus.dev@halulo.brick.app"
        DeptName     = "Development"
        TeamNames    = @("Platform & QA")
        MemberEmails = @("john.head@halulo.brick.app", "neha.dev@halulo.brick.app", "ethan.dev@halulo.brick.app", "diya.dev@halulo.brick.app", "sam.dev@halulo.brick.app")
    },
    @{
        Key          = "TEAM-UX"
        Code         = "PRJ-008"
        Name         = "Employee Portal UX Refresh"
        Description  = "Redesign employee directory filters, onboarding invitations, and hierarchy org chart interactions."
        Goals        = "Reduce manager workflow clicks by 40% across employee profile and team management."
        Deliverables = "Interactive Wireframes, Profile Hierarchy Spec, Usability Test Report"
        Priority     = "HIGH"
        Category     = "Product Design"
        DueDate      = $now.AddDays(22).ToString("yyyy-MM-dd")
        OwnerEmail   = "david.des@halulo.brick.app"
        LeadEmail    = "david.des@halulo.brick.app"
        DeptName     = "Design"
        TeamNames    = @("UI/UX Product Design")
        MemberEmails = @("sarah.head@halulo.brick.app", "chloe.des@halulo.brick.app", "liam.des@halulo.brick.app", "nadia.des@halulo.brick.app", "ava.des@halulo.brick.app")
    },
    @{
        Key          = "TEAM-DS"
        Code         = "PRJ-009"
        Name         = "BRICK Editorial Token Kit v3"
        Description  = "Standardize typography scale, warm paper surfaces, semantic status pills, and component tokens."
        Goals        = "Adopt unified CSS variables across all 12 core BRICK HTML modules."
        Deliverables = "Token JSON Spec, Accessible Palette Audit, Reusable Card Matrix"
        Priority     = "MEDIUM"
        Category     = "Design Systems"
        DueDate      = $now.AddDays(27).ToString("yyyy-MM-dd")
        OwnerEmail   = "claire.des@halulo.brick.app"
        LeadEmail    = "claire.des@halulo.brick.app"
        DeptName     = "Design"
        TeamNames    = @("Design Systems")
        MemberEmails = @("sarah.head@halulo.brick.app", "noah.des@halulo.brick.app", "sophia.des@halulo.brick.app", "ryan.des@halulo.brick.app", "tara.des@halulo.brick.app")
    },
    @{
        Key          = "TEAM-BR"
        Code         = "PRJ-010"
        Name         = "Customer Insights & Brand Storytelling"
        Description  = "Synthesize field interviews with enterprise team leads and publish updated product narrative assets."
        Goals        = "Deliver actionable customer research backed launch collateral for Q1 release."
        Deliverables = "Customer Interview Deck, Product Launch Illustrations, Case Study Script"
        Priority     = "MEDIUM"
        Category     = "Research"
        DueDate      = $now.AddDays(28).ToString("yyyy-MM-dd")
        OwnerEmail   = "owen.des@halulo.brick.app"
        LeadEmail    = "owen.des@halulo.brick.app"
        DeptName     = "Design"
        TeamNames    = @("Brand & Research")
        MemberEmails = @("sarah.head@halulo.brick.app", "meera.des@halulo.brick.app", "leo.des@halulo.brick.app", "aria.des@halulo.brick.app", "nina.des@halulo.brick.app")
    },
    @{
        Key          = "TEAM-DO"
        Code         = "PRJ-011"
        Name         = "Cloud Infrastructure Zero-Downtime DR"
        Description  = "Automate PostgreSQL failover drills, telemetry alerting, and blue-green container rollouts."
        Goals        = "RPO under 1 minute and verified recovery playbook across staging and production."
        Deliverables = "PostgreSQL Failover Runbook, Grafana SLO Dashboards, Deployment Pipeline"
        Priority     = "HIGH"
        Category     = "Infrastructure"
        DueDate      = $now.AddDays(21).ToString("yyyy-MM-dd")
        OwnerEmail   = "elena.ops@halulo.brick.app"
        LeadEmail    = "elena.ops@halulo.brick.app"
        DeptName     = "Operations"
        TeamNames    = @("Cloud & DevOps")
        MemberEmails = @("vikram.head@halulo.brick.app", "arjun.ops@halulo.brick.app", "hannah.ops@halulo.brick.app", "tarun.ops@halulo.brick.app", "gabe.ops@halulo.brick.app")
    },
    @{
        Key          = "TEAM-PM"
        Code         = "PRJ-012"
        Name         = "Cross-Department Delivery Cadence Program"
        Description  = "Coordinate sprint predictability, blocker escalation workflows, and quarterly capacity forecasting."
        Goals        = "Establish weekly milestone checkpoints across all 9 teams with real-time SLA tracking."
        Deliverables = "Delivery Cadence Calendar, Dependency Tracker, Capacity Utilization Brief"
        Priority     = "MEDIUM"
        Category     = "PMO"
        DueDate      = $now.AddDays(29).ToString("yyyy-MM-dd")
        OwnerEmail   = "victor.ops@halulo.brick.app"
        LeadEmail    = "victor.ops@halulo.brick.app"
        DeptName     = "Operations"
        TeamNames    = @("Delivery & PMO")
        MemberEmails = @("vikram.head@halulo.brick.app", "riya.ops@halulo.brick.app", "isaac.ops@halulo.brick.app", "nisha.ops@halulo.brick.app", "omar.ops@halulo.brick.app")
    },
    @{
        Key          = "TEAM-SC"
        Code         = "PRJ-013"
        Name         = "Identity, RBAC & SOC 2 Audit Control"
        Description  = "Validate least-privilege RBAC policies, invitation token expiry, and audit trail immutability."
        Goals        = "Pass internal SOC 2 Type II readiness walkthrough with zero critical access findings."
        Deliverables = "RBAC Evidence Matrix, Session Audit Policy, Access Review Logbook"
        Priority     = "HIGH"
        Category     = "Compliance"
        DueDate      = $now.AddDays(23).ToString("yyyy-MM-dd")
        OwnerEmail   = "kiran.ops@halulo.brick.app"
        LeadEmail    = "kiran.ops@halulo.brick.app"
        DeptName     = "Operations"
        TeamNames    = @("Security & Compliance")
        MemberEmails = @("vikram.head@halulo.brick.app", "tanya.ops@halulo.brick.app", "joel.ops@halulo.brick.app", "kavya.ops@halulo.brick.app", "max.ops@halulo.brick.app")
    }
)

$projectByKey = @{}
foreach ($ps in $projectSpecs) {
    $pNameKey = $ps.Name.ToLowerInvariant()
    if ($existingProjectsByName.ContainsKey($pNameKey)) {
        $pid = $existingProjectsByName[$pNameKey]
        $projectByKey[$ps.Key] = @{ id = $pid; name = $ps.Name }
        Write-Host "   Reusing Project [$($ps.Code)] $($ps.Name) ($pid)"
        continue
    }

    $ownerEmp = $empByEmail[$ps.OwnerEmail.ToLowerInvariant()]
    $deptId = if ($ps.DeptName) { $deptByName[$ps.DeptName.ToLowerInvariant()].id } else { $null }
    $teamIdList = @()
    foreach ($tn in $ps.TeamNames) {
        $teamIdList += $teamByName[$tn.ToLowerInvariant()].id
    }
    $primaryTeamId = if ($teamIdList.Count -gt 0) { $teamIdList[0] } else { $null }
    $leadUserId = if ($ps.LeadEmail) { $empByEmail[$ps.LeadEmail.ToLowerInvariant()].userId } else { $null }

    $memberUserIds = New-Object 'System.Collections.Generic.List[string]'
    $seenMemberIds = @{}
    foreach ($me in $ps.MemberEmails) {
        $mu = $empByEmail[$me.ToLowerInvariant()].userId
        if ($mu -and -not $seenMemberIds.ContainsKey($mu)) {
            $seenMemberIds[$mu] = $true
            $memberUserIds.Add($mu)
        }
    }

    $payload = @{
        projectCode  = $ps.Code
        name         = $ps.Name
        description  = $ps.Description
        goals        = $ps.Goals
        deliverables = $ps.Deliverables
        status       = "ACTIVE"
        health       = "ON_TRACK"
        priority     = $ps.Priority
        category     = $ps.Category
        startDate    = $startStr
        dueDate      = $ps.DueDate
        ownerId      = $ownerEmp.userId
        memberIds    = @($memberUserIds)
    }
    if ($deptId) { $payload["departmentId"] = $deptId }
    if ($primaryTeamId) { $payload["teamId"] = $primaryTeamId }
    if ($teamIdList.Count -gt 0) { $payload["teamIds"] = @($teamIdList) }
    if ($leadUserId) { $payload["teamLeadId"] = $leadUserId }

    $createdProj = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/projects" -Session $ownerSession -Body $payload
    $projectByKey[$ps.Key] = @{ id = $createdProj.id; name = $createdProj.name }

    # Initialize two active milestones per project
    $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/projects/$($createdProj.id)/milestones" -Session $ownerSession -Body @{
        seqNum      = 1
        name        = "Phase 01 · Architecture & Alignment"
        description = "Lock scope, owners, and sprint deliverables with assigned team."
        status      = "CURRENT"
        statusLabel = "In Progress"
        dueDate     = $day5Str
    }
    $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/projects/$($createdProj.id)/milestones" -Session $ownerSession -Body @{
        seqNum      = 2
        name        = "Phase 02 · Delivery & Sign-Off"
        description = "Complete implementation verification and readiness review."
        status      = "UPCOMING"
        statusLabel = "Upcoming"
        dueDate     = $day14Str
    }

    Write-Host "   Created Project [$($ps.Code)] $($createdProj.name) ($($createdProj.id))"
}

Write-Host "3. Creating and assigning one tailored Task for each of the 49 employees..."

$taskSpecs = @(
    # Owner
    @{ Email = $OwnerEmail; ProjKey = "ORG-GOV"; Title = "Approve Q1 2027 cross-department OKR charter"; Desc = "Review consolidated Development, Design, and Operations targets with all three Department Heads."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },

    # Development Dept Head
    @{ Email = "john.head@halulo.brick.app"; ProjKey = "DEPT-DEV"; Title = "Finalize Q1 engineering capacity & API SLA baseline"; Desc = "Align Backend, Frontend, and QA roadmaps and sign off latency/reliability targets."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },

    # Backend Development (5)
    @{ Email = "alex.dev@halulo.brick.app"; ProjKey = "TEAM-BE"; Title = "Review backend service boundary & RBAC guardrails"; Desc = "Audit controller annotations and hierarchy enforcement across project and task endpoints."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },
    @{ Email = "peter.dev@halulo.brick.app"; ProjKey = "TEAM-BE"; Title = "Optimize Spring Boot task query & DTO projection"; Desc = "Eliminate redundant lazy loads in task listing queries and verify unit tests."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },
    @{ Email = "robert.dev@halulo.brick.app"; ProjKey = "TEAM-BE"; Title = "Harden CSRF token rotation on invitation endpoints"; Desc = "Verify security filters on onboarding acceptance and password update APIs."; Col = "NOW"; Priority = "URGENT"; Status = "TODO"; DueOffset = 1 },
    @{ Email = "maya.dev@halulo.brick.app"; ProjKey = "TEAM-BE"; Title = "Add PostgreSQL composite indexes for project lookups"; Desc = "Analyze slow query plans on organization-scoped project and task tables."; Col = "NEXT"; Priority = "MEDIUM"; Status = "IN_PROGRESS"; DueOffset = 2 },
    @{ Email = "rohan.dev@halulo.brick.app"; ProjKey = "TEAM-BE"; Title = "Implement paginated activity feed serializer"; Desc = "Standardize cursor formatting and verify JSON payloads in REST tests."; Col = "NEXT"; Priority = "MEDIUM"; Status = "TODO"; DueOffset = 3 },

    # Frontend & Web (5)
    @{ Email = "priya.dev@halulo.brick.app"; ProjKey = "TEAM-FE"; Title = "Lead workspace shell responsiveness & state refactor"; Desc = "Coordinate sidebar navigation consistency across Today, Projects, and Calendar."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },
    @{ Email = "ananya.dev@halulo.brick.app"; ProjKey = "TEAM-FE"; Title = "Upgrade Today priority Kanban drag-and-drop card UX"; Desc = "Polish card keyboard shortcuts and column move state feedback."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },
    @{ Email = "karan.dev@halulo.brick.app"; ProjKey = "TEAM-FE"; Title = "Optimize initial script hydration on Projects dashboard"; Desc = "Defer off-screen widgets and trim redundant DOM reflows during filter switching."; Col = "NEXT"; Priority = "MEDIUM"; Status = "IN_PROGRESS"; DueOffset = 1 },
    @{ Email = "lucas.dev@halulo.brick.app"; ProjKey = "TEAM-FE"; Title = "Connect project milestone progress bar live updates"; Desc = "Sync milestone status toggles immediately with header completion counters."; Col = "NEXT"; Priority = "MEDIUM"; Status = "TODO"; DueOffset = 2 },
    @{ Email = "zoe.dev@halulo.brick.app"; ProjKey = "TEAM-FE"; Title = "Audit ARIA focus traps across create-task modals"; Desc = "Verify keyboard escape handling, focus restoration, and screen-reader labels."; Col = "NEXT"; Priority = "MEDIUM"; Status = "IN_REVIEW"; DueOffset = 3 },

    # Platform & QA (5)
    @{ Email = "marcus.dev@halulo.brick.app"; ProjKey = "TEAM-QA"; Title = "Establish automated RBAC smoke suite in CI pipeline"; Desc = "Wire integration specs covering Owner, Dept Head, Team Lead, and Member boundaries."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },
    @{ Email = "neha.dev@halulo.brick.app"; ProjKey = "TEAM-QA"; Title = "Automate multi-tenant project visibility integration tests"; Desc = "Cover cross-team and cross-department 403 boundary scenarios end to end."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },
    @{ Email = "ethan.dev@halulo.brick.app"; ProjKey = "TEAM-QA"; Title = "Build API contract assertions for calendar RSVP endpoints"; Desc = "Verify accept, tentative, and reject state transitions trigger inbox updates."; Col = "NEXT"; Priority = "MEDIUM"; Status = "TODO"; DueOffset = 1 },
    @{ Email = "diya.dev@halulo.brick.app"; ProjKey = "TEAM-QA"; Title = "Verify Q1 release candidate smoke checklist"; Desc = "Validate health endpoints, database migrations, and clean startup logs."; Col = "NEXT"; Priority = "MEDIUM"; Status = "IN_REVIEW"; DueOffset = 2 },
    @{ Email = "sam.dev@halulo.brick.app"; ProjKey = "TEAM-QA"; Title = "Configure parallel Maven Surefire test execution"; Desc = "Reduce clean test cycle duration while keeping Flyway schemas isolated."; Col = "LATER"; Priority = "LOW"; Status = "TODO"; DueOffset = 4 },

    # Design Dept Head
    @{ Email = "sarah.head@halulo.brick.app"; ProjKey = "DEPT-DES"; Title = "Approve Design System 2.0 typography & review cadence"; Desc = "Align Product Design, Design Systems, and Brand Research milestones for Q1."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },

    # UI/UX Product Design (5)
    @{ Email = "david.des@halulo.brick.app"; ProjKey = "TEAM-UX"; Title = "Direct employee portal hierarchy & profile UX spec"; Desc = "Review reporting-tree interactions and scoped visibility indicators."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },
    @{ Email = "chloe.des@halulo.brick.app"; ProjKey = "TEAM-UX"; Title = "Design streamlined project detail drawer & milestone flow"; Desc = "Deliver high-fidelity Figma prototypes for inline task assignment."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },
    @{ Email = "liam.des@halulo.brick.app"; ProjKey = "TEAM-UX"; Title = "Prototype calendar invitation RSVP & reschedule popover"; Desc = "Map friction-free accept/tentative micro-interactions in Calendar and Inbox."; Col = "NEXT"; Priority = "MEDIUM"; Status = "TODO"; DueOffset = 1 },
    @{ Email = "nadia.des@halulo.brick.app"; ProjKey = "TEAM-UX"; Title = "Refine mobile breakpoints for department team cards"; Desc = "Ensure hierarchy badges and member avatars wrap cleanly on narrow viewports."; Col = "NEXT"; Priority = "MEDIUM"; Status = "TODO"; DueOffset = 2 },
    @{ Email = "ava.des@halulo.brick.app"; ProjKey = "TEAM-UX"; Title = "Conduct visual polish review on empty states & badges"; Desc = "Standardize editorial tone and icon alignment across secondary tabs."; Col = "NEXT"; Priority = "MEDIUM"; Status = "IN_REVIEW"; DueOffset = 3 },

    # Design Systems (5)
    @{ Email = "claire.des@halulo.brick.app"; ProjKey = "TEAM-DS"; Title = "Publish Editorial Token Kit v3 semantic token contract"; Desc = "Coordinate color, spacing, and surface border standards with Frontend."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },
    @{ Email = "noah.des@halulo.brick.app"; ProjKey = "TEAM-DS"; Title = "Sync CSS custom properties with token manifest JSON"; Desc = "Verify token parity across dark/light paper surfaces and button states."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },
    @{ Email = "sophia.des@halulo.brick.app"; ProjKey = "TEAM-DS"; Title = "Document accessible data table and filter pill variants"; Desc = "Create usage specs for Projects, Employees, and Audit Log tables."; Col = "NEXT"; Priority = "MEDIUM"; Status = "TODO"; DueOffset = 1 },
    @{ Email = "ryan.des@halulo.brick.app"; ProjKey = "TEAM-DS"; Title = "Audit status badge & priority dot semantic tokens"; Desc = "Verify green, amber, and red indicators meet contrast guidelines."; Col = "NEXT"; Priority = "MEDIUM"; Status = "TODO"; DueOffset = 2 },
    @{ Email = "tara.des@halulo.brick.app"; ProjKey = "TEAM-DS"; Title = "Validate WCAG AA color contrast across warm paper cards"; Desc = "Test muted ink hierarchy against cream card backgrounds in Settings and Overview."; Col = "NEXT"; Priority = "MEDIUM"; Status = "IN_REVIEW"; DueOffset = 3 },

    # Brand & Research (5)
    @{ Email = "owen.des@halulo.brick.app"; ProjKey = "TEAM-BR"; Title = "Synthesize Q1 workspace workflow customer insights"; Desc = "Lead research readout covering team lead onboarding pain points."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },
    @{ Email = "meera.des@halulo.brick.app"; ProjKey = "TEAM-BR"; Title = "Run five usability sessions on team permission matrix"; Desc = "Capture task completion metrics for Department Heads and Team Leads."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },
    @{ Email = "leo.des@halulo.brick.app"; ProjKey = "TEAM-BR"; Title = "Illustrate editorial empty-state artwork for Projects"; Desc = "Export lightweight inline SVG illustrations matching BRICK brand style."; Col = "NEXT"; Priority = "MEDIUM"; Status = "TODO"; DueOffset = 2 },
    @{ Email = "aria.des@halulo.brick.app"; ProjKey = "TEAM-BR"; Title = "Schedule enterprise team lead discovery interviews"; Desc = "Coordinate calendar slots and prep moderated interview guides."; Col = "NEXT"; Priority = "MEDIUM"; Status = "TODO"; DueOffset = 2 },
    @{ Email = "nina.des@halulo.brick.app"; ProjKey = "TEAM-BR"; Title = "Produce 45-second motion walkthrough for Q1 launch"; Desc = "Storyboard Today, Projects, and Calendar integration highlights."; Col = "LATER"; Priority = "LOW"; Status = "TODO"; DueOffset = 4 },

    # Operations Dept Head
    @{ Email = "vikram.head@halulo.brick.app"; ProjKey = "DEPT-OPS"; Title = "Sign off Q1 DR readiness & SOC 2 control milestones"; Desc = "Align Cloud DevOps, PMO, and Security teams on quarterly compliance KPIs."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },

    # Cloud & DevOps (5)
    @{ Email = "elena.ops@halulo.brick.app"; ProjKey = "TEAM-DO"; Title = "Lead zero-downtime PostgreSQL failover architecture drill"; Desc = "Coordinate staging failover dry run and validate automated backup restores."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },
    @{ Email = "arjun.ops@halulo.brick.app"; ProjKey = "TEAM-DO"; Title = "Configure actuator latency & error-budget alerts"; Desc = "Instrument p95 endpoint response alerts and DB connection pool thresholds."; Col = "NOW"; Priority = "URGENT"; Status = "IN_PROGRESS"; DueOffset = 0 },
    @{ Email = "hannah.ops@halulo.brick.app"; ProjKey = "TEAM-DO"; Title = "Harden Spring Boot container image & TLS certificates"; Desc = "Verify least-privilege container runtime and automated secret injection."; Col = "NEXT"; Priority = "MEDIUM"; Status = "TODO"; DueOffset = 1 },
    @{ Email = "tarun.ops@halulo.brick.app"; ProjKey = "TEAM-DO"; Title = "Streamline canary deployment rollback verification"; Desc = "Automate pre-flight health checks during production release promotions."; Col = "NEXT"; Priority = "MEDIUM"; Status = "TODO"; DueOffset = 2 },
    @{ Email = "gabe.ops@halulo.brick.app"; ProjKey = "TEAM-DO"; Title = "Audit staging environment startup logs & JVM flags"; Desc = "Document memory sizing and connection pool recommendations for ops team."; Col = "LATER"; Priority = "LOW"; Status = "TODO"; DueOffset = 4 },

    # Delivery & PMO (5)
    @{ Email = "victor.ops@halulo.brick.app"; ProjKey = "TEAM-PM"; Title = "Establish cross-department weekly milestone checkpoint"; Desc = "Publish unified sprint cadence calendar across all 9 active teams."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },
    @{ Email = "riya.ops@halulo.brick.app"; ProjKey = "TEAM-PM"; Title = "Map cross-team dependencies for Design 2.0 rollout"; Desc = "Track Design Systems to Frontend & Web handoff dates and escalate risks."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },
    @{ Email = "isaac.ops@halulo.brick.app"; ProjKey = "TEAM-PM"; Title = "Coordinate Q1 kickoff calendar invites & room links"; Desc = "Confirm agenda owners and attendee coverage across all 3 departments."; Col = "NEXT"; Priority = "MEDIUM"; Status = "TODO"; DueOffset = 1 },
    @{ Email = "nisha.ops@halulo.brick.app"; ProjKey = "TEAM-PM"; Title = "Publish agile throughput & blocker aging digest"; Desc = "Review stale tasks across teams and prepare weekly PMO summary."; Col = "NEXT"; Priority = "MEDIUM"; Status = "TODO"; DueOffset = 2 },
    @{ Email = "omar.ops@halulo.brick.app"; ProjKey = "TEAM-PM"; Title = "Update Q1 team capacity & onboarding forecast sheet"; Desc = "Validate team headcounts (5 per team) against upcoming milestone commitments."; Col = "LATER"; Priority = "LOW"; Status = "TODO"; DueOffset = 4 },

    # Security & Compliance (5)
    @{ Email = "kiran.ops@halulo.brick.app"; ProjKey = "TEAM-SC"; Title = "Direct SOC 2 Type II RBAC & audit trail readiness"; Desc = "Review hierarchy permission coverage and evidence collection schedule."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },
    @{ Email = "tanya.ops@halulo.brick.app"; ProjKey = "TEAM-SC"; Title = "Verify least-privilege department head permission templates"; Desc = "Cross-check RolePermission policies against BRICK hierarchy matrix."; Col = "NOW"; Priority = "HIGH"; Status = "IN_PROGRESS"; DueOffset = 0 },
    @{ Email = "joel.ops@halulo.brick.app"; ProjKey = "TEAM-SC"; Title = "Audit active session expiry and invitation token lifecycle"; Desc = "Ensure one-time onboarding tokens expire cleanly after employee activation."; Col = "NEXT"; Priority = "URGENT"; Status = "TODO"; DueOffset = 1 },
    @{ Email = "kavya.ops@halulo.brick.app"; ProjKey = "TEAM-SC"; Title = "Compile Q1 quarterly user access review evidence"; Desc = "Export active roles across all 49 accounts and archive attestation log."; Col = "NEXT"; Priority = "MEDIUM"; Status = "IN_REVIEW"; DueOffset = 2 },
    @{ Email = "max.ops@halulo.brick.app"; ProjKey = "TEAM-SC"; Title = "Perform vendor & external integration risk review"; Desc = "Document Google Calendar OAuth scope boundaries and data retention policy."; Col = "LATER"; Priority = "LOW"; Status = "TODO"; DueOffset = 4 }
)

$createdTasksCount = 0
$reusedTasksCount = 0
foreach ($ts in $taskSpecs) {
    $emp = $empByEmail[$ts.Email.ToLowerInvariant()]
    if (-not $emp) { throw "Employee not found for email: $($ts.Email)" }
    $proj = $projectByKey[$ts.ProjKey]
    if (-not $proj) { throw "Project not found for key: $($ts.ProjKey)" }

    $tKey = ($ts.Title + "|" + $proj.name).ToLowerInvariant()
    if ($existingTasksByKey.ContainsKey($tKey)) {
        $reusedTasksCount++
        continue
    }

    $dueDateStr = $now.AddDays($ts.DueOffset).ToString("yyyy-MM-dd")
    $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/tasks" -Session $ownerSession -Body @{
        title       = $ts.Title
        description = $ts.Desc
        column      = $ts.Col
        priority    = $ts.Priority
        status      = $ts.Status
        projectId   = $proj.id
        assigneeId  = $emp.userId
        dueDate     = $dueDateStr
    }
    $createdTasksCount++
}
Write-Host "   Tasks ready: created=$createdTasksCount, reused=$reusedTasksCount (Total covered=$($taskSpecs.Count))"

Write-Host "4. Scheduling Calendar Invites & Meetings for all 49 employees..."

$meetingSpecs = @(
    @{
        Title          = "halulo Executive Leadership & Roadmap Sync"
        Desc           = "Executive alignment across Development, Design, and Operations on Q1 2027 goals and cross-department dependencies."
        AgendaSummary  = "Review departmental OKRs, confirm project ownership, and align Q1 milestones."
        MeetingType    = "EXEC_REVIEW"
        Date           = $eveningDateStr
        StartTime      = "18:30"
        EndTime        = "19:15"
        OrganizerEmail = $OwnerEmail
        RequiredEmails = @("john.head@halulo.brick.app", "sarah.head@halulo.brick.app", "vikram.head@halulo.brick.app")
        OptionalEmails = @()
        ProjKey        = "ORG-GOV"
        Location       = "Google Meet · BRICK Executive Room"
    },
    @{
        Title          = "Development Department Alignment & Sprint Sync"
        Desc           = "All-hands Development alignment covering Core API Modernization, Next-Gen UI Shell, and Automated QA Gates."
        AgendaSummary  = "Engineering architecture sync, sprint blocker triage, and cross-team handoffs."
        MeetingType    = "DEPT_SYNC"
        Date           = $eveningDateStr
        StartTime      = "19:30"
        EndTime        = "20:15"
        OrganizerEmail = "john.head@halulo.brick.app"
        RequiredEmails = @(
            "alex.dev@halulo.brick.app", "peter.dev@halulo.brick.app", "robert.dev@halulo.brick.app", "maya.dev@halulo.brick.app", "rohan.dev@halulo.brick.app",
            "priya.dev@halulo.brick.app", "ananya.dev@halulo.brick.app", "karan.dev@halulo.brick.app", "lucas.dev@halulo.brick.app", "zoe.dev@halulo.brick.app",
            "marcus.dev@halulo.brick.app", "neha.dev@halulo.brick.app", "ethan.dev@halulo.brick.app", "diya.dev@halulo.brick.app", "sam.dev@halulo.brick.app"
        )
        OptionalEmails = @($OwnerEmail)
        ProjKey        = "DEPT-DEV"
        Location       = "Google Meet · Development Studio"
    },
    @{
        Title          = "Design Department Studio & Systems Review"
        Desc           = "Design-wide sync connecting UI/UX Product Design, Design Systems, and Brand & Research milestones."
        AgendaSummary  = "Design system token audit, portal UX walkthrough, and customer research shareout."
        MeetingType    = "DEPT_SYNC"
        Date           = $eveningDateStr
        StartTime      = "20:15"
        EndTime        = "21:00"
        OrganizerEmail = "sarah.head@halulo.brick.app"
        RequiredEmails = @(
            "david.des@halulo.brick.app", "chloe.des@halulo.brick.app", "liam.des@halulo.brick.app", "nadia.des@halulo.brick.app", "ava.des@halulo.brick.app",
            "claire.des@halulo.brick.app", "noah.des@halulo.brick.app", "sophia.des@halulo.brick.app", "ryan.des@halulo.brick.app", "tara.des@halulo.brick.app",
            "owen.des@halulo.brick.app", "meera.des@halulo.brick.app", "leo.des@halulo.brick.app", "aria.des@halulo.brick.app", "nina.des@halulo.brick.app"
        )
        OptionalEmails = @($OwnerEmail)
        ProjKey        = "DEPT-DES"
        Location       = "Google Meet · Design Critique Room"
    },
    @{
        Title          = "Operations Readiness & Governance Briefing"
        Desc           = "Operations alignment spanning Cloud DevOps DR drills, Delivery PMO cadence, and Security SOC 2 readiness."
        AgendaSummary  = "Infrastructure reliability KPIs, cross-team SLA tracking, and SOC 2 evidence timeline."
        MeetingType    = "DEPT_SYNC"
        Date           = $eveningDateStr
        StartTime      = "21:00"
        EndTime        = "21:45"
        OrganizerEmail = "vikram.head@halulo.brick.app"
        RequiredEmails = @(
            "elena.ops@halulo.brick.app", "arjun.ops@halulo.brick.app", "hannah.ops@halulo.brick.app", "tarun.ops@halulo.brick.app", "gabe.ops@halulo.brick.app",
            "victor.ops@halulo.brick.app", "riya.ops@halulo.brick.app", "isaac.ops@halulo.brick.app", "nisha.ops@halulo.brick.app", "omar.ops@halulo.brick.app",
            "kiran.ops@halulo.brick.app", "tanya.ops@halulo.brick.app", "joel.ops@halulo.brick.app", "kavya.ops@halulo.brick.app", "max.ops@halulo.brick.app"
        )
        OptionalEmails = @($OwnerEmail)
        ProjKey        = "DEPT-OPS"
        Location       = "Google Meet · Operations Command"
    },
    # 9 Team Project Kickoff Calendar Invites (Next 2 days)
    @{
        Title          = "Backend Development · Core API Project Kickoff"
        Desc           = "Assign individual tasks and confirm API contract deliverables for Backend Core API Modernization."
        AgendaSummary  = "Task ownership check, Flyway index targets, and security filter review."
        MeetingType    = "TEAM_SYNC"
        Date           = $day1Str
        StartTime      = "10:00"
        EndTime        = "10:45"
        OrganizerEmail = "john.head@halulo.brick.app"
        RequiredEmails = @("alex.dev@halulo.brick.app", "peter.dev@halulo.brick.app", "robert.dev@halulo.brick.app", "maya.dev@halulo.brick.app", "rohan.dev@halulo.brick.app")
        OptionalEmails = @()
        ProjKey        = "TEAM-BE"
        Location       = "Google Meet · Backend Squad"
    },
    @{
        Title          = "Frontend & Web · UI Shell Sprint Kickoff"
        Desc           = "Review assigned UI engineering tasks and accessibility targets for Next-Gen Workspace UI Shell."
        AgendaSummary  = "Kanban UX updates, bundle performance budget, and WCAG focus trap sign-off."
        MeetingType    = "TEAM_SYNC"
        Date           = $day1Str
        StartTime      = "11:00"
        EndTime        = "11:45"
        OrganizerEmail = "john.head@halulo.brick.app"
        RequiredEmails = @("priya.dev@halulo.brick.app", "ananya.dev@halulo.brick.app", "karan.dev@halulo.brick.app", "lucas.dev@halulo.brick.app", "zoe.dev@halulo.brick.app")
        OptionalEmails = @()
        ProjKey        = "TEAM-FE"
        Location       = "Google Meet · Frontend Squad"
    },
    @{
        Title          = "Platform & QA · CI Quality Gate Planning"
        Desc           = "Align SDET and release analysts on RBAC regression coverage for Automated E2E Quality Gate & CI."
        AgendaSummary  = "Surefire parallel runs, RBAC test scenarios, and release checklist review."
        MeetingType    = "TEAM_SYNC"
        Date           = $day1Str
        StartTime      = "12:00"
        EndTime        = "12:45"
        OrganizerEmail = "john.head@halulo.brick.app"
        RequiredEmails = @("marcus.dev@halulo.brick.app", "neha.dev@halulo.brick.app", "ethan.dev@halulo.brick.app", "diya.dev@halulo.brick.app", "sam.dev@halulo.brick.app")
        OptionalEmails = @()
        ProjKey        = "TEAM-QA"
        Location       = "Google Meet · QA Lab"
    },
    @{
        Title          = "UI/UX Product Design · Portal Refresh Critique"
        Desc           = "Walk through hierarchy org chart, project drawers, and calendar RSVP flows for Employee Portal UX Refresh."
        AgendaSummary  = "Figma flow sign-off, mobile breakpoint check, and usability polish."
        MeetingType    = "DESIGN_REVIEW"
        Date           = $day1Str
        StartTime      = "14:00"
        EndTime        = "14:45"
        OrganizerEmail = "sarah.head@halulo.brick.app"
        RequiredEmails = @("david.des@halulo.brick.app", "chloe.des@halulo.brick.app", "liam.des@halulo.brick.app", "nadia.des@halulo.brick.app", "ava.des@halulo.brick.app")
        OptionalEmails = @()
        ProjKey        = "TEAM-UX"
        Location       = "Google Meet · UX Studio"
    },
    @{
        Title          = "Design Systems · Editorial Token Kit v3 Sync"
        Desc           = "Finalize semantic CSS variables, badge contrast, and component documentation for Token Kit v3."
        AgendaSummary  = "Token JSON parity, WCAG AA contrast audit, and table component kit."
        MeetingType    = "TEAM_SYNC"
        Date           = $day1Str
        StartTime      = "15:00"
        EndTime        = "15:45"
        OrganizerEmail = "sarah.head@halulo.brick.app"
        RequiredEmails = @("claire.des@halulo.brick.app", "noah.des@halulo.brick.app", "sophia.des@halulo.brick.app", "ryan.des@halulo.brick.app", "tara.des@halulo.brick.app")
        OptionalEmails = @()
        ProjKey        = "TEAM-DS"
        Location       = "Google Meet · Design Systems Room"
    },
    @{
        Title          = "Brand & Research · Customer Insights Kickoff"
        Desc           = "Review usability interview cadence and product launch storytelling deliverables."
        AgendaSummary  = "Interview script review, SVG artwork timeline, and Q1 launch reel."
        MeetingType    = "TEAM_SYNC"
        Date           = $day2Str
        StartTime      = "10:00"
        EndTime        = "10:45"
        OrganizerEmail = "sarah.head@halulo.brick.app"
        RequiredEmails = @("owen.des@halulo.brick.app", "meera.des@halulo.brick.app", "leo.des@halulo.brick.app", "aria.des@halulo.brick.app", "nina.des@halulo.brick.app")
        OptionalEmails = @()
        ProjKey        = "TEAM-BR"
        Location       = "Google Meet · Brand Lab"
    },
    @{
        Title          = "Cloud & DevOps · Zero-Downtime DR Walkthrough"
        Desc           = "Review PostgreSQL failover playbook, SLO alerts, and release rollback checks with Cloud & DevOps."
        AgendaSummary  = "DR drill dry-run schedule, latency alerts, and container hardening."
        MeetingType    = "OPS_REVIEW"
        Date           = $day2Str
        StartTime      = "11:00"
        EndTime        = "11:45"
        OrganizerEmail = "vikram.head@halulo.brick.app"
        RequiredEmails = @("elena.ops@halulo.brick.app", "arjun.ops@halulo.brick.app", "hannah.ops@halulo.brick.app", "tarun.ops@halulo.brick.app", "gabe.ops@halulo.brick.app")
        OptionalEmails = @()
        ProjKey        = "TEAM-DO"
        Location       = "Google Meet · Cloud Bridge"
    },
    @{
        Title          = "Delivery & PMO · Q1 Cadence & Dependency Sync"
        Desc           = "Align program managers and coordinators on sprint capacity tracking and milestone health."
        AgendaSummary  = "Cross-team handoff matrix, blocker SLA digest, and resource plan."
        MeetingType    = "TEAM_SYNC"
        Date           = $day2Str
        StartTime      = "14:00"
        EndTime        = "14:45"
        OrganizerEmail = "vikram.head@halulo.brick.app"
        RequiredEmails = @("victor.ops@halulo.brick.app", "riya.ops@halulo.brick.app", "isaac.ops@halulo.brick.app", "nisha.ops@halulo.brick.app", "omar.ops@halulo.brick.app")
        OptionalEmails = @()
        ProjKey        = "TEAM-PM"
        Location       = "Google Meet · PMO Room"
    },
    @{
        Title          = "Security & Compliance · SOC 2 & RBAC Audit Sync"
        Desc           = "Inspect role permission matrix, session audit controls, and access review evidence deadlines."
        AgendaSummary  = "Hierarchy RBAC verification, invitation token audit, and risk register."
        MeetingType    = "SECURITY_REVIEW"
        Date           = $day2Str
        StartTime      = "15:00"
        EndTime        = "15:45"
        OrganizerEmail = "vikram.head@halulo.brick.app"
        RequiredEmails = @("kiran.ops@halulo.brick.app", "tanya.ops@halulo.brick.app", "joel.ops@halulo.brick.app", "kavya.ops@halulo.brick.app", "max.ops@halulo.brick.app")
        OptionalEmails = @()
        ProjKey        = "TEAM-SC"
        Location       = "Google Meet · Security War Room"
    }
)

$createdMeetingsCount = 0
$reusedMeetingsCount = 0
foreach ($ms in $meetingSpecs) {
    if ($existingMeetingsByTitle.ContainsKey($ms.Title.ToLowerInvariant())) {
        $reusedMeetingsCount++
        continue
    }

    $orgEmailKey = $ms.OrganizerEmail.ToLowerInvariant()
    if (-not $sessions.ContainsKey($orgEmailKey)) {
        $sessions[$orgEmailKey] = Login-BrickUser -Email $ms.OrganizerEmail
    }
    $orgSession = $sessions[$orgEmailKey]
    $orgUserId = $empByEmail[$orgEmailKey].userId

    $reqIds = @()
    foreach ($re in $ms.RequiredEmails) {
        $reqIds += $empByEmail[$re.ToLowerInvariant()].userId
    }
    $optIds = @()
    foreach ($oe in $ms.OptionalEmails) {
        $optIds += $empByEmail[$oe.ToLowerInvariant()].userId
    }
    $relProj = $projectByKey[$ms.ProjKey]

    $payload = @{
        title                   = $ms.Title
        description             = $ms.Desc
        agendaSummary           = $ms.AgendaSummary
        meetingType             = $ms.MeetingType
        meetingDate             = $ms.Date
        startTime               = $ms.StartTime
        endTime                 = $ms.EndTime
        timezone                = "Asia/Kolkata"
        requiredAttendeeIds     = @($reqIds)
        optionalAttendeeIds     = @($optIds)
        relatedEntityType       = "PROJECT"
        relatedEntityId         = $relProj.id
        location                = $ms.Location
        meetingUrl              = "https://meet.brick.app/$($ms.ProjKey.ToLowerInvariant())"
        requireAttendeeResponse = $true
        allowPublicComments     = $true
        allowPrivateComments    = $true
        reminderMinutes         = 15
        personal                = $false
        agendaItems             = @(
            @{ title = "Confirm deliverables & open tasks"; description = "Verify individual ownership across $($relProj.name)."; sortOrder = 1; ownerUserId = $orgUserId },
            @{ title = "Identify risks, blockers & handoffs"; description = "Resolve cross-team dependencies and timeline targets."; sortOrder = 2; ownerUserId = $orgUserId }
        )
    }

    $createdMtg = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/meetings" -Session $orgSession -Body $payload
    $createdMeetingsCount++
    Write-Host "   Scheduled Meeting: $($createdMtg.title) ($($createdMtg.meetingDate) $($createdMtg.startTime)-$($createdMtg.endTime)) | invitees=$($reqIds.Count + $optIds.Count)"
}

Write-Host "`nCompleted provisioning: Projects=$($projectByKey.Count), Tasks=$createdTasksCount created ($reusedTasksCount reused), Meetings=$createdMeetingsCount created ($reusedMeetingsCount reused)."
