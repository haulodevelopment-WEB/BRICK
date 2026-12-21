<#
.SYNOPSIS
    Provisions one complete, functioning BRICK Office / Organization ("Brick HQ") on a clean database
    via BRICK's official REST APIs:
      - 1 Office / Business Unit (registered via /api/setup/register-company)
      - 2 Departments (Engineering, Product & Design) with dedicated L3 Department Heads
      - 2 Teams (1 per Department by default; supports -TeamsPerDepartment 2 for 4 teams) with L2 Team Leads
      - Needed L1 Team Members (3 per team) + 1 L4 Business Admin + 1 L5 Owner = 12 accounts
      - L1-L5 Access Level assignments + 1 Team-scoped Permission Override
      - 3 Active Projects (with milestones & team/member assignments)
      - 24 Assigned Tasks (2 per employee across NOW & NEXT)
      - 4 Calendar Meetings / Invites across company, departments, and teams
      - Daily Updates so Today, Activity, Overview, and Insights populate cleanly
#>
[CmdletBinding()]
param(
    [string]$BaseUrl = $env:BRICK_BASE_URL,
    [string]$OfficeName = "Brick HQ",
    [string]$OwnerName = "Olivia Owner",
    [string]$OwnerEmail = $env:BRICK_ADMIN_EMAIL,
    [string]$OwnerPassword = $env:BRICK_ADMIN_PASSWORD,
    [string]$DefaultEmployeePassword = $env:BRICK_EMPLOYEE_PASSWORD,
    [ValidateSet(1, 2)]
    [int]$TeamsPerDepartment = 1
)

$ErrorActionPreference = "Stop"
if ([string]::IsNullOrWhiteSpace($BaseUrl)) { $BaseUrl = "http://localhost:8080" }
if ([string]::IsNullOrWhiteSpace($OwnerEmail) -or [string]::IsNullOrWhiteSpace($OwnerPassword)) {
    throw "Admin credentials required. Pass -OwnerEmail and -OwnerPassword or set BRICK_ADMIN_EMAIL and BRICK_ADMIN_PASSWORD."
}
if ([string]::IsNullOrWhiteSpace($DefaultEmployeePassword)) {
    $DefaultEmployeePassword = $OwnerPassword
}

function Get-UserPassword {
    param([string]$FirstName)
    return $DefaultEmployeePassword
}

function Invoke-BrickJson {
    param(
        [string]$Method,
        [string]$Url,
        [Microsoft.PowerShell.Commands.WebRequestSession]$Session = $null,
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
        Headers         = $headers
        UseBasicParsing = $true
    }
    if ($null -ne $Session) {
        $params["WebSession"] = $Session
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
    param(
        [string]$Email,
        [string]$Password = $OwnerPassword
    )
    $s = New-Object Microsoft.PowerShell.Commands.WebRequestSession
    $loginRes = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/auth/login" -Session $s -Body @{
        email    = $Email
        password = $Password
    }
    $isAuth = ($loginRes.data -and $loginRes.data.authenticated) -or $loginRes.authenticated
    if (-not $isAuth) {
        throw "Failed to authenticate $Email"
    }
    return $s
}

$userPasswordsByEmail = @{}
$userPasswordsByEmail[$OwnerEmail.ToLowerInvariant()] = $OwnerPassword

# 1. Check Setup Status & Provision Office + Owner (L5)
Write-Host "1. Checking BRICK setup status at $BaseUrl..."
$setupStatus = Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/setup/status"
$isProvisioned = ($setupStatus.data -and $setupStatus.data.provisioned) -or $setupStatus.provisioned

if (-not $isProvisioned) {
    Write-Host "   Provisioning new office '$OfficeName' with L5 Owner '$OwnerEmail'..."
    $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/setup/register-company" -Body @{
        organizationName     = $OfficeName
        legalName            = "$OfficeName Technologies Pvt Ltd"
        companyType          = "Private Limited Company"
        industry             = "IT & Software"
        companySize          = "11–50 employees"
        websiteUrl           = "https://brickhq.app"
        country              = "India"
        registeredAddress    = "100 Innovation Way, Suite 400"
        city                 = "Bengaluru"
        state                = "Karnataka"
        postalCode           = "560001"
        currency             = "INR"
        timezone             = "Asia/Kolkata"
        billingSameAsRegistered = $true
        adminName            = $OwnerName
        adminEmail           = $OwnerEmail
        adminPassword        = $OwnerPassword
        jobTitle             = "Founder & Business Owner"
        termsAccepted        = $true
        privacyAccepted      = $true
        authorizedToRegister = $true
    }
} else {
    Write-Host "   Workspace already provisioned. Signing in as Owner ($OwnerEmail)..."
}

$sessions = @{}
$ownerSession = Login-BrickUser -Email $OwnerEmail -Password $OwnerPassword
$sessions[$OwnerEmail.ToLowerInvariant()] = $ownerSession

# Calling /api/employees ensures Owner's Employee profile is provisioned if needed
$empDirBefore = Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/employees" -Session $ownerSession
$existingByEmail = @{}
foreach ($e in $empDirBefore.employees) {
    if ($e.email) {
        $existingByEmail[$e.email.ToLowerInvariant()] = $e
    }
}
$ownerEmp = $existingByEmail[$OwnerEmail.ToLowerInvariant()]
if (-not $ownerEmp) {
    $null = Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/profile/me" -Session $ownerSession
    $empDirBefore = Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/employees" -Session $ownerSession
    foreach ($e in $empDirBefore.employees) {
        if ($e.email) { $existingByEmail[$e.email.ToLowerInvariant()] = $e }
    }
    $ownerEmp = $existingByEmail[$OwnerEmail.ToLowerInvariant()]
}
$ownerEmpId = $ownerEmp.id
Write-Host "   Authenticated Owner '$OwnerName' (EmpId=$ownerEmpId, UserId=$($ownerEmp.userId))"

function Ensure-ActiveEmployee {
    param(
        [string]$FirstName,
        [string]$LastName,
        [string]$Email,
        [string]$JobTitle,
        [string]$DepartmentId = $null,
        [string]$ReportingManagerId = $null,
        [string]$OrgRole = "MEMBER",
        [string]$EmploymentType = "Full-time",
        [string]$Message = "Welcome to $OfficeName."
    )
    $key = $Email.ToLowerInvariant()
    $uniquePwd = Get-UserPassword -FirstName $FirstName
    $userPasswordsByEmail[$key] = $uniquePwd
    if ($existingByEmail.ContainsKey($key)) {
        return $existingByEmail[$key]
    }
    $invPayload = @{
        email             = $Email
        firstName         = $FirstName
        lastName          = $LastName
        jobTitle          = $JobTitle
        employmentType    = $EmploymentType
        orgRole           = $OrgRole
        invitationMessage = $Message
    }
    if (-not [string]::IsNullOrWhiteSpace($DepartmentId)) {
        $invPayload["departmentId"] = $DepartmentId
    }
    if (-not [string]::IsNullOrWhiteSpace($ReportingManagerId)) {
        $invPayload["reportingManagerId"] = $ReportingManagerId
    }
    $invRes = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/employees/invitations" -Session $ownerSession -Body $invPayload

    $acceptSession = New-Object Microsoft.PowerShell.Commands.WebRequestSession
    $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/employees/invitations/accept" -Session $acceptSession -Body @{
        token           = $invRes.token
        firstName       = $FirstName
        lastName        = $LastName
        password        = $uniquePwd
        confirmPassword = $uniquePwd
        termsAccepted   = $true
    }

    $dir = Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/employees" -Session $ownerSession
    foreach ($e in $dir.employees) {
        if ($e.email) { $existingByEmail[$e.email.ToLowerInvariant()] = $e }
    }
    return $existingByEmail[$key]
}

# 2. Onboard Delegated L4 Business Admin
Write-Host "2. Onboarding L4 Business Admin (admin@brickhq.app)..."
$adminEmp = Ensure-ActiveEmployee `
    -FirstName "Adam" -LastName "Admin" -Email "admin@brickhq.app" `
    -JobTitle "Operations & Workspace Admin" -ReportingManagerId $ownerEmpId -OrgRole "ADMIN" `
    -Message "Welcome as L4 Business Admin at $OfficeName."

$null = Invoke-BrickJson -Method "PUT" -Url "$BaseUrl/api/users/$($adminEmp.userId)/access" -Session $ownerSession -Body @{
    accessLevelCode = "L4"
    membershipRole  = "ADMIN"
    reason          = "Assigned initial L4 Business Admin role"
}

# 3. Provision 2 Departments & Teams
Write-Host "3. Creating 2 Departments and $TeamsPerDepartment Team(s) per Department..."
$existingDepts = @{}
foreach ($d in (Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/departments" -Session $ownerSession)) {
    if ($d.name) { $existingDepts[$d.name.ToLowerInvariant()] = $d }
}
$existingTeams = @{}
foreach ($t in (Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/teams" -Session $ownerSession)) {
    if ($t.name) { $existingTeams[$t.name.ToLowerInvariant()] = $t }
}

$engTeams = @(
    @{
        Name        = "Backend Platform"
        Code        = "TEAM-BE"
        Category    = "Development"
        Icon        = "server"
        Description = "Core Spring Boot APIs, RBAC governance, database architecture, and integrations."
        Lead        = @{ First = "Alex"; Last = "Rivera"; Email = "alex.eng@brickhq.app"; Title = "Backend Tech Lead" }
        Members     = @(
            @{ First = "Peter"; Last = "Kim"; Email = "peter.eng@brickhq.app"; Title = "Senior Backend Engineer"; Role = "Employee"; EmploymentType = "Full-time" },
            @{ First = "Maya"; Last = "Sharma"; Email = "maya.eng@brickhq.app"; Title = "Database & API Engineer"; Role = "Employee"; EmploymentType = "Full-time" },
            @{ First = "Rohan"; Last = "Verma"; Email = "rohan.eng@brickhq.app"; Title = "Software Engineering Intern"; Role = "Intern"; EmploymentType = "Internship" }
        )
    }
)
if ($TeamsPerDepartment -eq 2) {
    $engTeams += @{
        Name        = "Frontend & QA"
        Code        = "TEAM-FE"
        Category    = "Quality"
        Icon        = "code"
        Description = "Web client experience, automated quality assurance, and release verification."
        Lead        = @{ First = "Marcus"; Last = "Cole"; Email = "marcus.eng@brickhq.app"; Title = "Frontend & QA Lead" }
        Members     = @(
            @{ First = "Priya"; Last = "Nair"; Email = "priya.eng@brickhq.app"; Title = "Senior Frontend Engineer"; Role = "Core Contributor" },
            @{ First = "Neha"; Last = "Joshi"; Email = "neha.eng@brickhq.app"; Title = "SDET Engineer"; Role = "Specialist" }
        )
    }
}

$desTeams = @(
    @{
        Name        = "Product & UI/UX"
        Code        = "TEAM-PD"
        Category    = "Design"
        Icon        = "layout"
        Description = "Product design, UX research, interface craft, and BRICK design tokens."
        Lead        = @{ First = "David"; Last = "Chen"; Email = "david.des@brickhq.app"; Title = "Design Lead" }
        Members     = @(
            @{ First = "Chloe"; Last = "Adams"; Email = "chloe.des@brickhq.app"; Title = "Senior Product Designer"; Role = "Employee"; EmploymentType = "Full-time" },
            @{ First = "Liam"; Last = "Brooks"; Email = "liam.des@brickhq.app"; Title = "UX Researcher"; Role = "Employee"; EmploymentType = "Full-time" },
            @{ First = "Nadia"; Last = "Kapoor"; Email = "nadia.des@brickhq.app"; Title = "UI/UX Design Intern"; Role = "Intern"; EmploymentType = "Internship" }
        )
    }
)
if ($TeamsPerDepartment -eq 2) {
    $desTeams += @{
        Name        = "Brand & Content"
        Code        = "TEAM-BC"
        Category    = "Operations"
        Icon        = "sparkles"
        Description = "Product messaging, onboarding guides, documentation, and launch readiness."
        Lead        = @{ First = "Elena"; Last = "Vance"; Email = "elena.des@brickhq.app"; Title = "Brand & Content Lead" }
        Members     = @(
            @{ First = "Claire"; Last = "Bennett"; Email = "claire.des@brickhq.app"; Title = "Product Copywriter"; Role = "Core Contributor" },
            @{ First = "Noah"; Last = "Reed"; Email = "noah.des@brickhq.app"; Title = "Visual Designer"; Role = "Member" }
        )
    }
}

$blueprint = @(
    @{
        Name        = "Engineering"
        Code        = "DEPT-ENG"
        Category    = "Technical"
        Icon        = "code"
        Description = "Core backend services, RBAC security, API platform reliability, and quality delivery."
        Head        = @{ First = "John"; Last = "Carter"; Email = "john.eng@brickhq.app"; Title = "Head of Engineering" }
        Teams       = $engTeams
    },
    @{
        Name        = "Product & Design"
        Code        = "DEPT-DES"
        Category    = "Creative"
        Icon        = "layout"
        Description = "User experience design, product strategy, visual systems, and customer workflows."
        Head        = @{ First = "Sarah"; Last = "Lin"; Email = "sarah.des@brickhq.app"; Title = "Head of Product & Design" }
        Teams       = $desTeams
    }
)

$deptByName = @{}
$teamByName = @{}
$allAccounts = [System.Collections.Generic.List[object]]::new()
$allAccounts.Add([PSCustomObject]@{ Level = "L5"; Name = $OwnerName; Email = $OwnerEmail; Dept = "Executive"; Team = "—" })
$allAccounts.Add([PSCustomObject]@{ Level = "L4"; Name = "Adam Admin"; Email = "admin@brickhq.app"; Dept = "Executive"; Team = "—" })

foreach ($ds in $blueprint) {
    $dKey = $ds.Name.ToLowerInvariant()
    if ($existingDepts.ContainsKey($dKey)) {
        $deptObj = $existingDepts[$dKey]
    } else {
        $deptObj = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/departments" -Session $ownerSession -Body @{
            name              = $ds.Name
            code              = $ds.Code
            description       = $ds.Description
            category          = $ds.Category
            icon              = $ds.Icon
            visibility        = "Organization-wide"
            allowTeamCreation = $true
        }
        $existingDepts[$dKey] = $deptObj
    }
    $deptByName[$dKey] = $deptObj
    $deptId = $deptObj.id

    $headSpec = $ds.Head
    $headEmp = Ensure-ActiveEmployee `
        -FirstName $headSpec.First -LastName $headSpec.Last -Email $headSpec.Email `
        -JobTitle $headSpec.Title -DepartmentId $deptId -ReportingManagerId $ownerEmpId `
        -Message "Welcome as Head of $($ds.Name) at $OfficeName."

    $null = Invoke-BrickJson -Method "PUT" -Url "$BaseUrl/api/departments/$deptId" -Session $ownerSession -Body @{
        departmentHeadId = $headEmp.id
        changeReason     = "Assigned initial L3 Department Head"
    }
    $allAccounts.Add([PSCustomObject]@{ Level = "L3"; Name = "$($headSpec.First) $($headSpec.Last)"; Email = $headSpec.Email; Dept = $ds.Name; Team = "—" })
    Write-Host "   Department [$($ds.Code)] $($ds.Name) -> Head: $($headSpec.Email)"

    foreach ($ts in $ds.Teams) {
        $leadSpec = $ts.Lead
        $leadEmp = Ensure-ActiveEmployee `
            -FirstName $leadSpec.First -LastName $leadSpec.Last -Email $leadSpec.Email `
            -JobTitle $leadSpec.Title -DepartmentId $deptId -ReportingManagerId $headEmp.id `
            -Message "Welcome as Team Lead for $($ts.Name)."

        $memberInputs = @()
        $allAccounts.Add([PSCustomObject]@{ Level = "L2"; Name = "$($leadSpec.First) $($leadSpec.Last)"; Email = $leadSpec.Email; Dept = $ds.Name; Team = $ts.Name })
        foreach ($ms in $ts.Members) {
            $empType = if ($ms.EmploymentType) { $ms.EmploymentType } else { "Full-time" }
            $mEmp = Ensure-ActiveEmployee `
                -FirstName $ms.First -LastName $ms.Last -Email $ms.Email `
                -JobTitle $ms.Title -DepartmentId $deptId -ReportingManagerId $leadEmp.id -EmploymentType $empType `
                -Message "Welcome to $($ts.Name) in $($ds.Name)."
            $memberInputs += @{
                employeeId = $mEmp.id
                memberRole = $ms.Role
            }
            $allAccounts.Add([PSCustomObject]@{ Level = "L1"; Name = "$($ms.First) $($ms.Last)"; Email = $ms.Email; Dept = $ds.Name; Team = $ts.Name })
        }

        $tKey = $ts.Name.ToLowerInvariant()
        if ($existingTeams.ContainsKey($tKey)) {
            $teamObj = $existingTeams[$tKey]
        } else {
            $teamObj = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/teams" -Session $ownerSession -Body @{
                name               = $ts.Name
                code               = $ts.Code
                description        = $ts.Description
                departmentId       = $deptId
                category           = $ts.Category
                teamLeadId         = $leadEmp.id
                reportingManagerId = $headEmp.id
                visibility         = "Organization-wide"
                icon               = $ts.Icon
                members            = $memberInputs
            }
            $existingTeams[$tKey] = $teamObj
        }
        $teamByName[$tKey] = $teamObj
        Write-Host "     Team [$($ts.Code)] $($ts.Name) -> Lead: $($leadSpec.Email), Members: $($ts.Members.Count)"
    }
}

# Reload complete employee map
$empDirAll = Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/employees" -Session $ownerSession
$empByEmail = @{}
foreach ($e in $empDirAll.employees) {
    if ($e.email) { $empByEmail[$e.email.ToLowerInvariant()] = $e }
}

# Configure 1 realistic TEAM-scoped permission override (idempotent check)
Write-Host "4. Configuring sample team-scoped permission override..."
$peterEmp = $empByEmail["peter.eng@brickhq.app"]
$beTeam = $teamByName["backend platform"]
$peterAccess = Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/users/$($peterEmp.userId)/access" -Session $ownerSession
$hasSampleOverride = @($peterAccess.overrides | Where-Object { $_.moduleName -eq "Tasks" -and $_.actionName -eq "ASSIGN" -and $_.scopeType -eq "TEAM" }).Count -gt 0
if (-not $hasSampleOverride) {
    $expIso = (Get-Date).ToUniversalTime().AddDays(14).ToString("yyyy-MM-ddTHH:mm:ssZ")
    $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/users/$($peterEmp.userId)/permission-overrides" -Session $ownerSession -Body @{
        moduleName = "Tasks"
        actionName = "ASSIGN"
        effect     = "GRANT"
        scopeType  = "TEAM"
        scopeId    = $beTeam.id
        expiresAt  = $expIso
        reason     = "Sprint co-coordinator delegation for Backend Platform"
    }
}

# 5. Create 3 Active Projects + Milestones
Write-Host "5. Creating 3 Active Projects and Milestones..."
$existingProjByName = @{}
$projDash = Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/projects/data" -Session $ownerSession
foreach ($p in ($projDash.projects)) {
    if ($p.name) { $existingProjByName[$p.name.ToLowerInvariant()] = $p }
}

$now = Get-Date
$startStr = $now.ToString("yyyy-MM-dd")
$allEmails = @($empByEmail.Keys)
$engEmails = @("john.eng@brickhq.app", "alex.eng@brickhq.app", "peter.eng@brickhq.app", "maya.eng@brickhq.app", "rohan.eng@brickhq.app")
$desEmails = @("sarah.des@brickhq.app", "david.des@brickhq.app", "chloe.des@brickhq.app", "liam.des@brickhq.app", "nadia.des@brickhq.app")
if ($TeamsPerDepartment -eq 2) {
    $engEmails += @("marcus.eng@brickhq.app", "priya.eng@brickhq.app", "neha.eng@brickhq.app")
    $desEmails += @("elena.des@brickhq.app", "claire.des@brickhq.app", "noah.des@brickhq.app")
}

$projectSpecs = @(
    @{
        Key          = "ORG"
        Code         = "PRJ-001"
        Name         = "Brick HQ Q1 Launch Readiness"
        Description  = "Company-wide operational readiness unifying engineering architecture, UI polish, and delivery governance."
        Goals        = "Complete end-to-end onboarding workflows and validate cross-department delivery targets."
        Deliverables = "Launch Checklist, Executive Dashboard, Cross-Team Sign-Off"
        Priority     = "HIGH"
        Category     = "Company"
        DueDate      = $now.AddDays(30).ToString("yyyy-MM-dd")
        OwnerEmail   = $OwnerEmail
        LeadEmail    = "admin@brickhq.app"
        DeptName     = "Engineering"
        TeamNames    = @("Backend Platform", "Product & UI/UX")
        MemberEmails = $allEmails
    },
    @{
        Key          = "ENG"
        Code         = "PRJ-002"
        Name         = "Core API & RBAC Hardening"
        Description  = "Finalize L1-L5 access controls, scoped overrides, audit logging, and PostgreSQL index tuning."
        Goals        = "100% policy enforcement across all REST controllers and automated integration coverage."
        Deliverables = "Access Level Spec, Scoped Override Tests, Latency Baseline"
        Priority     = "HIGH"
        Category     = "Engineering"
        DueDate      = $now.AddDays(21).ToString("yyyy-MM-dd")
        OwnerEmail   = "john.eng@brickhq.app"
        LeadEmail    = "alex.eng@brickhq.app"
        DeptName     = "Engineering"
        TeamNames    = if ($TeamsPerDepartment -eq 2) { @("Backend Platform", "Frontend & QA") } else { @("Backend Platform") }
        MemberEmails = $engEmails
    },
    @{
        Key          = "DES"
        Code         = "PRJ-003"
        Name         = "Workspace Design System 2.0"
        Description  = "Refine BRICK cards, profile hierarchy badges, calendar sheets, and accessible modal components."
        Goals        = "Ship consistent WCAG AA UI patterns across Teams, Profile, Inbox, and Settings."
        Deliverables = "Component Library, Accessibility Audit, Updated Role Flows"
        Priority     = "HIGH"
        Category     = "Design"
        DueDate      = $now.AddDays(24).ToString("yyyy-MM-dd")
        OwnerEmail   = "sarah.des@brickhq.app"
        LeadEmail    = "david.des@brickhq.app"
        DeptName     = "Product & Design"
        TeamNames    = if ($TeamsPerDepartment -eq 2) { @("Product & UI/UX", "Brand & Content") } else { @("Product & UI/UX") }
        MemberEmails = $desEmails
    }
)

$projectByKey = @{}
foreach ($ps in $projectSpecs) {
    $pk = $ps.Name.ToLowerInvariant()
    if ($existingProjByName.ContainsKey($pk)) {
        $projectByKey[$ps.Key] = $existingProjByName[$pk]
        continue
    }
    $teamIds = @()
    foreach ($tn in $ps.TeamNames) {
        $tobj = $teamByName[$tn.ToLowerInvariant()]
        if ($tobj) { $teamIds += $tobj.id }
    }
    $memUserIds = New-Object 'System.Collections.Generic.List[string]'
    foreach ($me in $ps.MemberEmails) {
        $u = $empByEmail[$me.ToLowerInvariant()]
        if ($u -and -not $memUserIds.Contains($u.userId)) { $memUserIds.Add($u.userId) }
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
        ownerId      = $empByEmail[$ps.OwnerEmail.ToLowerInvariant()].userId
        departmentId = $deptByName[$ps.DeptName.ToLowerInvariant()].id
        teamId       = $teamIds[0]
        teamIds      = @($teamIds)
        teamLeadId   = $empByEmail[$ps.LeadEmail.ToLowerInvariant()].userId
        memberIds    = @($memUserIds)
    }
    $createdP = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/projects" -Session $ownerSession -Body $payload
    $projectByKey[$ps.Key] = $createdP

    $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/projects/$($createdP.id)/milestones" -Session $ownerSession -Body @{
        seqNum      = 1
        name        = "Phase 01 · Kickoff & Scope Lock"
        description = "Confirm team ownership, milestones, and initial sprint tasks."
        status      = "CURRENT"
        statusLabel = "In Progress"
        dueDate     = $now.AddDays(5).ToString("yyyy-MM-dd")
    }
    $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/projects/$($createdP.id)/milestones" -Session $ownerSession -Body @{
        seqNum      = 2
        name        = "Phase 02 · Delivery & Sign-Off"
        description = "Complete implementation verification and operational handover."
        status      = "UPCOMING"
        statusLabel = "Upcoming"
        dueDate     = $now.AddDays(15).ToString("yyyy-MM-dd")
    }
    Write-Host "   Created Project [$($ps.Code)] $($ps.Name)"
}

# 6. Assign 2 Tasks per Employee (NOW + NEXT)
Write-Host "6. Creating assigned tasks for every account..."
$existingTaskKeys = @{}
foreach ($t in (Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/tasks" -Session $ownerSession)) {
    $tag = if ($t.tag) { $t.tag } else { $t.projectName }
    $k = ($t.title + "|" + $tag).ToLowerInvariant()
    $existingTaskKeys[$k] = $true
}

$taskBlueprints = @(
    @{ Email = $OwnerEmail; Proj = "ORG"; Title = "Approve Q1 departmental budget and hiring plan"; Col = "NOW"; Pri = "HIGH"; Stat = "IN_PROGRESS"; Offset = 0 },
    @{ Email = $OwnerEmail; Proj = "ORG"; Title = "Review delegated L4 admin permissions in Settings"; Col = "NEXT"; Pri = "MEDIUM"; Stat = "BACKLOG"; Offset = 3 },
    @{ Email = "admin@brickhq.app"; Proj = "ORG"; Title = "Audit active invitations and role template coverage"; Col = "NOW"; Pri = "HIGH"; Stat = "IN_PROGRESS"; Offset = 0 },
    @{ Email = "admin@brickhq.app"; Proj = "ORG"; Title = "Configure workspace security policies and session timeouts"; Col = "NEXT"; Pri = "MEDIUM"; Stat = "BACKLOG"; Offset = 2 },
    @{ Email = "john.eng@brickhq.app"; Proj = "ENG"; Title = "Finalize Engineering Q1 API SLA and architecture targets"; Col = "NOW"; Pri = "HIGH"; Stat = "IN_PROGRESS"; Offset = 0 },
    @{ Email = "john.eng@brickhq.app"; Proj = "ORG"; Title = "Review cross-team launch blockers for Engineering"; Col = "NEXT"; Pri = "MEDIUM"; Stat = "IN_REVIEW"; Offset = 2 },
    @{ Email = "alex.eng@brickhq.app"; Proj = "ENG"; Title = "Verify L1-L5 scoped override enforcement in Backend Platform"; Col = "NOW"; Pri = "HIGH"; Stat = "IN_PROGRESS"; Offset = 0; Team = "Backend Platform" },
    @{ Email = "alex.eng@brickhq.app"; Proj = "ENG"; Title = "Lead Backend sprint estimation and code review queue"; Col = "NEXT"; Pri = "MEDIUM"; Stat = "BACKLOG"; Offset = 3; Team = "Backend Platform" },
    @{ Email = "peter.eng@brickhq.app"; Proj = "ENG"; Title = "Benchmark /api/users/{id}/access response payload latency"; Col = "NOW"; Pri = "HIGH"; Stat = "IN_PROGRESS"; Offset = 0; Team = "Backend Platform" },
    @{ Email = "peter.eng@brickhq.app"; Proj = "ENG"; Title = "Write regression tests for team-scoped task assignment"; Col = "NEXT"; Pri = "MEDIUM"; Stat = "BACKLOG"; Offset = 4; Team = "Backend Platform" },
    @{ Email = "maya.eng@brickhq.app"; Proj = "ENG"; Title = "Review PostgreSQL V36 indexes and audit log query plans"; Col = "NOW"; Pri = "HIGH"; Stat = "IN_PROGRESS"; Offset = 1; Team = "Backend Platform" },
    @{ Email = "maya.eng@brickhq.app"; Proj = "ENG"; Title = "Validate Flyway clean migration verification runbook"; Col = "NEXT"; Pri = "MEDIUM"; Stat = "BACKLOG"; Offset = 5; Team = "Backend Platform" },
    @{ Email = "rohan.eng@brickhq.app"; Proj = "ENG"; Title = "Implement personal inbox reminder filter edge-case checks"; Col = "NOW"; Pri = "MEDIUM"; Stat = "IN_PROGRESS"; Offset = 1; Team = "Backend Platform" },
    @{ Email = "rohan.eng@brickhq.app"; Proj = "ORG"; Title = "Sync API error payload documentation with frontend shell"; Col = "NEXT"; Pri = "LOW"; Stat = "BACKLOG"; Offset = 6; Team = "Backend Platform" },
    @{ Email = "sarah.des@brickhq.app"; Proj = "DES"; Title = "Approve Design System 2.0 component freeze for launch"; Col = "NOW"; Pri = "HIGH"; Stat = "IN_PROGRESS"; Offset = 0 },
    @{ Email = "sarah.des@brickhq.app"; Proj = "ORG"; Title = "Align Product & Design quarterly milestones with Engineering"; Col = "NEXT"; Pri = "MEDIUM"; Stat = "BACKLOG"; Offset = 3 },
    @{ Email = "david.des@brickhq.app"; Proj = "DES"; Title = "Review L1-L5 role badge states in Settings and Profile"; Col = "NOW"; Pri = "HIGH"; Stat = "IN_PROGRESS"; Offset = 0; Team = "Product & UI/UX" },
    @{ Email = "david.des@brickhq.app"; Proj = "DES"; Title = "Coordinate Product & UI/UX design critique deliverables"; Col = "NEXT"; Pri = "MEDIUM"; Stat = "BACKLOG"; Offset = 3; Team = "Product & UI/UX" },
    @{ Email = "chloe.des@brickhq.app"; Proj = "DES"; Title = "Polish responsive grid layout for Teams & Department views"; Col = "NOW"; Pri = "HIGH"; Stat = "IN_PROGRESS"; Offset = 0; Team = "Product & UI/UX" },
    @{ Email = "chloe.des@brickhq.app"; Proj = "DES"; Title = "Update modal contrast tokens for WCAG AA conformance"; Col = "NEXT"; Pri = "MEDIUM"; Stat = "BACKLOG"; Offset = 4; Team = "Product & UI/UX" },
    @{ Email = "liam.des@brickhq.app"; Proj = "DES"; Title = "Synthesize onboarding usability feedback notes"; Col = "NOW"; Pri = "MEDIUM"; Stat = "IN_PROGRESS"; Offset = 1; Team = "Product & UI/UX" },
    @{ Email = "liam.des@brickhq.app"; Proj = "ORG"; Title = "Prepare customer readiness survey questions"; Col = "NEXT"; Pri = "LOW"; Stat = "BACKLOG"; Offset = 5; Team = "Product & UI/UX" },
    @{ Email = "nadia.des@brickhq.app"; Proj = "DES"; Title = "Publish final token inventory for Profile & Settings cards"; Col = "NOW"; Pri = "MEDIUM"; Stat = "IN_PROGRESS"; Offset = 1; Team = "Product & UI/UX" },
    @{ Email = "nadia.des@brickhq.app"; Proj = "DES"; Title = "Audit sidebar and navbar spacing across desktop breakpoints"; Col = "NEXT"; Pri = "LOW"; Stat = "BACKLOG"; Offset = 6; Team = "Product & UI/UX" }
)

$createdTasks = 0
foreach ($tb in $taskBlueprints) {
    $emp = $empByEmail[$tb.Email.ToLowerInvariant()]
    $proj = $projectByKey[$tb.Proj]
    if (-not $emp -or -not $proj) { continue }
    $k = ($tb.Title + "|" + $proj.name).ToLowerInvariant()
    if ($existingTaskKeys.ContainsKey($k)) { continue }
    $body = @{
        title       = $tb.Title
        description = "Assigned onboarding sprint deliverable for $($emp.fullName) under $($proj.name)."
        column      = $tb.Col
        priority    = $tb.Pri
        status      = $tb.Stat
        projectId   = $proj.id
        assigneeId  = $emp.userId
        dueDate     = $now.AddDays($tb.Offset).ToString("yyyy-MM-dd")
    }
    if ($tb.Team -and $teamByName.ContainsKey($tb.Team.ToLowerInvariant())) {
        $body["teamId"] = $teamByName[$tb.Team.ToLowerInvariant()].id
    }
    $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/tasks" -Session $ownerSession -Body $body
    $createdTasks++
}
Write-Host "   Created $createdTasks assigned tasks."

# 7. Create Calendar Meetings & Invites across Company, Departments, and Teams
Write-Host "7. Scheduling Calendar Meetings & Invites..."
$todayMeetingDateStr = if ($now.Hour -ge 16) { $now.AddDays(1).ToString("yyyy-MM-dd") } else { $now.ToString("yyyy-MM-dd") }
$tomorrowStr = $now.AddDays(1).ToString("yyyy-MM-dd")
$meetingBlueprints = @(
    @{
        Title     = "$OfficeName Q1 Launch All-Hands"
        Desc      = "Company-wide kickoff uniting Engineering and Product & Design around Q1 launch deliverables."
        Agenda    = "Welcome team members, review PRJ-001 milestones, and confirm weekly cadence."
        Type      = "ALL_HANDS"
        Date      = $todayMeetingDateStr
        Start     = "16:00"
        End       = "16:45"
        OrgEmail  = $OwnerEmail
        ReqEmails = @($allEmails | Where-Object { $_ -ne $OwnerEmail.ToLowerInvariant() })
        ProjKey   = "ORG"
        Location  = "Brick HQ Main Room · Google Meet"
    },
    @{
        Title     = "Engineering Architecture & RBAC Sync"
        Desc      = "Deep dive into L1-L5 scoped permissions, PostgreSQL indexing, and Backend Platform backlog."
        Agenda    = "Review PRJ-002 tasks, test coverage, and release checklist."
        Type      = "DEPT_SYNC"
        Date      = $tomorrowStr
        Start     = "10:30"
        End       = "11:15"
        OrgEmail  = "john.eng@brickhq.app"
        ReqEmails = @("alex.eng@brickhq.app", "peter.eng@brickhq.app", "maya.eng@brickhq.app", "rohan.eng@brickhq.app")
        ProjKey   = "ENG"
        Location  = "Engineering Room A"
    },
    @{
        Title     = "Product & UI/UX Design Critique"
        Desc      = "Walkthrough of Workspace Design System 2.0 components, accessibility contrast, and Teams UI."
        Agenda    = "Inspect PRJ-003 deliverables and finalize design tokens."
        Type      = "DESIGN_REVIEW"
        Date      = $tomorrowStr
        Start     = "14:00"
        End       = "14:45"
        OrgEmail  = "sarah.des@brickhq.app"
        ReqEmails = @("david.des@brickhq.app", "chloe.des@brickhq.app", "liam.des@brickhq.app", "nadia.des@brickhq.app")
        ProjKey   = "DES"
        Location  = "Design Studio · Meet"
    },
    @{
        Title     = "Backend Platform Daily Standup"
        Desc      = "Quick sprint checkpoint covering assigned API and database tasks."
        Agenda    = "Blockers check and today's delivery commitments."
        Type      = "TEAM_SYNC"
        Date      = $tomorrowStr
        Start     = "11:30"
        End       = "12:00"
        OrgEmail  = "alex.eng@brickhq.app"
        ReqEmails = @("peter.eng@brickhq.app", "maya.eng@brickhq.app", "rohan.eng@brickhq.app")
        ProjKey   = "ENG"
        Location  = "Backend Huddle"
    }
)

$createdMeetings = 0
$meetingsByOrgSess = @{}
foreach ($mb in $meetingBlueprints) {
    $orgEmailKey = $mb.OrgEmail.ToLowerInvariant()
    if (-not $sessions.ContainsKey($orgEmailKey)) {
        $pwd = if ($userPasswordsByEmail.ContainsKey($orgEmailKey)) { $userPasswordsByEmail[$orgEmailKey] } else { $OwnerPassword }
        $sessions[$orgEmailKey] = Login-BrickUser -Email $mb.OrgEmail -Password $pwd
    }
    $orgSess = $sessions[$orgEmailKey]
    if (-not $meetingsByOrgSess.ContainsKey($orgEmailKey)) {
        $set = @{}
        foreach ($em in (Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/meetings" -Session $orgSess)) {
            if ($em.title) { $set[$em.title.ToLowerInvariant()] = $true }
        }
        $meetingsByOrgSess[$orgEmailKey] = $set
    }
    if ($meetingsByOrgSess[$orgEmailKey].ContainsKey($mb.Title.ToLowerInvariant())) { continue }
    $reqIds = @()
    foreach ($re in $mb.ReqEmails) {
        $empObj = $empByEmail[$re.ToLowerInvariant()]
        if ($empObj) { $reqIds += $empObj.userId }
    }
    $relProj = $projectByKey[$mb.ProjKey]
    $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/meetings" -Session $orgSess -Body @{
        title                   = $mb.Title
        description             = $mb.Desc
        agendaSummary           = $mb.Agenda
        meetingType             = $mb.Type
        meetingDate             = $mb.Date
        startTime               = $mb.Start
        endTime                 = $mb.End
        timezone                = "Asia/Kolkata"
        requiredAttendeeIds     = @($reqIds)
        optionalAttendeeIds     = @()
        relatedEntityType       = "PROJECT"
        relatedEntityId         = $relProj.id
        location                = $mb.Location
        meetingUrl              = "https://meet.brickhq.app/$($mb.ProjKey.ToLowerInvariant())"
        requireAttendeeResponse = $true
        allowPublicComments     = $true
        allowPrivateComments    = $true
        reminderMinutes         = 15
        personal                = $false
    }
    $createdMeetings++
}
Write-Host "   Scheduled $createdMeetings calendar meetings with attendee invites."

# 8. Submit initial Daily Updates for Today & Insights
Write-Host "8. Submitting sample Daily Updates..."
$dailyUpdateSamples = @(
    @{ Email = "alex.eng@brickhq.app"; Done = "Completed Backend Platform team setup and L2 permission verification."; Planned = "Pair with Peter on access API latency checks."; Blockers = "None" },
    @{ Email = "peter.eng@brickhq.app"; Done = "Benchmarked user access summary endpoint response times."; Planned = "Add integration test assertions for scoped task assignment."; Blockers = "None" },
    @{ Email = "david.des@brickhq.app"; Done = "Reviewed Teams and Settings RBAC UI badges with Engineering."; Planned = "Run afternoon design critique on Workspace Design System 2.0."; Blockers = "None" }
)
foreach ($du in $dailyUpdateSamples) {
    $ek = $du.Email.ToLowerInvariant()
    if (-not $sessions.ContainsKey($ek)) {
        $pwd = if ($userPasswordsByEmail.ContainsKey($ek)) { $userPasswordsByEmail[$ek] } else { $OwnerPassword }
        $sessions[$ek] = Login-BrickUser -Email $du.Email -Password $pwd
    }
    $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/daily-updates" -Session $sessions[$ek] -Body @{
        workCompleted = $du.Done
        workPlanned   = $du.Planned
        blockers      = $du.Blockers
        status        = "SUBMITTED"
        moodTag       = "ON_TRACK"
    }
}

# 9. Complete All Missing Personal, Emergency, Address, Professional & Preference Data (100% Profile Completion)
Write-Host "9. Enriching all 12 user profiles (100% completion, skills, education, experience, preferences)..."

$profileCatalog = @{
    $OwnerEmail.ToLowerInvariant() = @{
        Display = "Olivia Owner"; Gender = "Female"; Dob = "1989-04-12"
        Phone = "+91 98450 10001"; AltPhone = "+91 80 4100 1001"; PersonalEmail = "olivia.personal@example.com"
        Bio = "Founder & Business Owner at Brick HQ focused on scaling Engineering & Product teams with clear accountability."
        Street = "100 Innovation Way, Indiranagar"; City = "Bengaluru"; State = "Karnataka"; Country = "India"; Postal = "560038"
        EcName = "Marcus Owner"; EcRel = "Spouse"; EcPhone = "+91 98450 20001"; EcAlt = "+91 98450 20002"
        Skills = @(@{ Name = "Strategic Planning"; Level = "EXPERT"; Years = 10 }, @{ Name = "Organizational Governance"; Level = "EXPERT"; Years = 8 }, @{ Name = "Product Strategy"; Level = "ADVANCED"; Years = 9 })
        Cert = @{ Name = "Certified Executive Leadership"; Org = "IIM Executive Ed"; Id = "IIM-2023-001"; Issued = "2023-05-15" }
        Edu = @{ School = "Indian Institute of Management"; Degree = "MBA"; Field = "Technology Strategy"; Start = 2011; End = 2013 }
        Exp = @{ Company = "Brick HQ"; Title = "Founder & Business Owner"; Loc = "Bengaluru"; Start = "2022-01-10"; Current = $true }
        Langs = @(@{ Name = "English"; Prof = "Native" }, @{ Name = "Hindi"; Prof = "Fluent" })
    }
    "admin@brickhq.app" = @{
        Display = "Adam Admin"; Gender = "Male"; Dob = "1991-07-23"
        Phone = "+91 98450 10002"; AltPhone = "+91 80 4100 1002"; PersonalEmail = "adam.personal@example.com"
        Bio = "Workspace Operations & Security Administrator managing access policies, employee onboarding, and workspace readiness."
        Street = "42 Residency Road, Ashok Nagar"; City = "Bengaluru"; State = "Karnataka"; Country = "India"; Postal = "560025"
        EcName = "Rachel Admin"; EcRel = "Spouse"; EcPhone = "+91 98450 20003"; EcAlt = $null
        Skills = @(@{ Name = "RBAC Governance"; Level = "EXPERT"; Years = 6 }, @{ Name = "Operations Automation"; Level = "ADVANCED"; Years = 5 }, @{ Name = "IT Compliance"; Level = "ADVANCED"; Years = 5 })
        Cert = @{ Name = "ISO 27001 Lead Implementer"; Org = "PECB"; Id = "PECB-44102"; Issued = "2024-02-20" }
        Edu = @{ School = "National Institute of Technology"; Degree = "B.Tech"; Field = "Information Technology"; Start = 2009; End = 2013 }
        Exp = @{ Company = "Brick HQ"; Title = "Operations & Workspace Admin"; Loc = "Bengaluru"; Start = "2023-03-01"; Current = $true }
        Langs = @(@{ Name = "English"; Prof = "Fluent" }, @{ Name = "Kannada"; Prof = "Native" })
    }
    "john.eng@brickhq.app" = @{
        Display = "John Carter"; Gender = "Male"; Dob = "1988-11-05"
        Phone = "+91 98450 10003"; AltPhone = "+91 80 4100 1003"; PersonalEmail = "john.carter@example.com"
        Bio = "Head of Engineering overseeing backend architecture, platform resilience, security controls, and delivery velocity."
        Street = "18 12th Main, Koramangala 4th Block"; City = "Bengaluru"; State = "Karnataka"; Country = "India"; Postal = "560034"
        EcName = "Hannah Carter"; EcRel = "Spouse"; EcPhone = "+91 98450 20005"; EcAlt = $null
        Skills = @(@{ Name = "Distributed Systems"; Level = "EXPERT"; Years = 11 }, @{ Name = "Java & Spring Boot"; Level = "EXPERT"; Years = 9 }, @{ Name = "PostgreSQL"; Level = "ADVANCED"; Years = 8 })
        Cert = @{ Name = "AWS Certified Solutions Architect"; Org = "Amazon Web Services"; Id = "AWS-SA-88912"; Issued = "2023-09-10" }
        Edu = @{ School = "IIT Madras"; Degree = "M.Tech"; Field = "Computer Science"; Start = 2008; End = 2010 }
        Exp = @{ Company = "Brick HQ"; Title = "Head of Engineering"; Loc = "Bengaluru"; Start = "2022-08-15"; Current = $true }
        Langs = @(@{ Name = "English"; Prof = "Native" }, @{ Name = "Tamil"; Prof = "Conversational" })
    }
    "alex.eng@brickhq.app" = @{
        Display = "Alex Rivera"; Gender = "Trans"; Dob = "1993-02-19"
        Phone = "+91 98450 10004"; AltPhone = $null; PersonalEmail = "alex.rivera@example.com"
        Bio = "Backend Tech Lead mentoring Backend Platform engineers and owning core Spring Boot APIs and RBAC policies."
        Street = "77 Church Street, Shanthala Nagar"; City = "Bengaluru"; State = "Karnataka"; Country = "India"; Postal = "560001"
        EcName = "Elena Rivera"; EcRel = "Sibling"; EcPhone = "+91 98450 20007"; EcAlt = $null
        Skills = @(@{ Name = "Spring Security"; Level = "EXPERT"; Years = 7 }, @{ Name = "REST API Design"; Level = "EXPERT"; Years = 7 }, @{ Name = "Team Leadership"; Level = "ADVANCED"; Years = 4 })
        Cert = @{ Name = "Spring Professional Certification"; Org = "Broadcom / VMware"; Id = "SPR-55210"; Issued = "2024-04-02" }
        Edu = @{ School = "BITS Pilani"; Degree = "B.E."; Field = "Computer Science"; Start = 2011; End = 2015 }
        Exp = @{ Company = "Brick HQ"; Title = "Backend Tech Lead"; Loc = "Bengaluru"; Start = "2023-01-12"; Current = $true }
        Langs = @(@{ Name = "English"; Prof = "Fluent" }, @{ Name = "Spanish"; Prof = "Native" })
    }
    "peter.eng@brickhq.app" = @{
        Display = "Peter Kim"; Gender = "Male"; Dob = "1995-06-30"
        Phone = "+91 98450 10005"; AltPhone = $null; PersonalEmail = "peter.kim@example.com"
        Bio = "Senior Backend Engineer focused on query optimization, Flyway migrations, and high-throughput REST endpoints."
        Street = "29 5th Cross, HSR Layout Sector 2"; City = "Bengaluru"; State = "Karnataka"; Country = "India"; Postal = "560102"
        EcName = "Grace Kim"; EcRel = "Parent"; EcPhone = "+91 98450 20009"; EcAlt = $null
        Skills = @(@{ Name = "Java 17"; Level = "EXPERT"; Years = 6 }, @{ Name = "PostgreSQL Tuning"; Level = "ADVANCED"; Years = 5 }, @{ Name = "JUnit & MockMvc"; Level = "ADVANCED"; Years = 5 })
        Cert = @{ Name = "Oracle Certified Java Programmer"; Org = "Oracle"; Id = "OCJP-19402"; Issued = "2022-11-18" }
        Edu = @{ School = "NIT Warangal"; Degree = "B.Tech"; Field = "Computer Engineering"; Start = 2013; End = 2017 }
        Exp = @{ Company = "Brick HQ"; Title = "Senior Backend Engineer"; Loc = "Bengaluru"; Start = "2023-06-01"; Current = $true }
        Langs = @(@{ Name = "English"; Prof = "Fluent" }, @{ Name = "Korean"; Prof = "Native" })
    }
    "maya.eng@brickhq.app" = @{
        Display = "Maya Sharma"; Gender = "Female"; Dob = "1996-09-14"
        Phone = "+91 98450 10006"; AltPhone = $null; PersonalEmail = "maya.sharma@example.com"
        Bio = "Database & API Engineer specializing in relational modeling, audit logging, and backend data integrity."
        Street = "14 CMH Road, Indira Nagar Stage 1"; City = "Bengaluru"; State = "Karnataka"; Country = "India"; Postal = "560038"
        EcName = "Vikram Sharma"; EcRel = "Parent"; EcPhone = "+91 98450 20011"; EcAlt = $null
        Skills = @(@{ Name = "PostgreSQL"; Level = "EXPERT"; Years = 5 }, @{ Name = "Flyway Migrations"; Level = "ADVANCED"; Years = 4 }, @{ Name = "Hibernate JPA"; Level = "ADVANCED"; Years = 4 })
        Cert = @{ Name = "PostgreSQL 16 Associate"; Org = "EDB"; Id = "EDB-90431"; Issued = "2024-01-25" }
        Edu = @{ School = "IIIT Hyderabad"; Degree = "B.Tech"; Field = "Computer Science"; Start = 2014; End = 2018 }
        Exp = @{ Company = "Brick HQ"; Title = "Database & API Engineer"; Loc = "Bengaluru"; Start = "2024-02-05"; Current = $true }
        Langs = @(@{ Name = "English"; Prof = "Fluent" }, @{ Name = "Hindi"; Prof = "Native" })
    }
    "rohan.eng@brickhq.app" = @{
        Display = "Rohan Verma"; Gender = "Male"; Dob = "2003-03-21"
        Phone = "+91 98450 10007"; AltPhone = $null; PersonalEmail = "rohan.verma@example.com"
        Bio = "Software Engineering Intern on Backend Platform learning Spring Boot services, notification scoping, and test automation."
        Street = "88 BTM Layout 2nd Stage"; City = "Bengaluru"; State = "Karnataka"; Country = "India"; Postal = "560076"
        EcName = "Sunita Verma"; EcRel = "Parent"; EcPhone = "+91 98450 20013"; EcAlt = $null
        Skills = @(@{ Name = "Java"; Level = "INTERMEDIATE"; Years = 2 }, @{ Name = "SQL"; Level = "INTERMEDIATE"; Years = 2 }, @{ Name = "Git & CI"; Level = "INTERMEDIATE"; Years = 2 })
        Cert = @{ Name = "GitHub Foundations"; Org = "GitHub"; Id = "GHF-30891"; Issued = "2025-08-12" }
        Edu = @{ School = "RV College of Engineering"; Degree = "B.E."; Field = "Computer Science"; Start = 2022; End = 2026 }
        Exp = @{ Company = "Brick HQ"; Title = "Software Engineering Intern"; Loc = "Bengaluru"; Start = "2026-06-01"; Current = $true }
        Langs = @(@{ Name = "English"; Prof = "Fluent" }, @{ Name = "Hindi"; Prof = "Native" })
    }
    "sarah.des@brickhq.app" = @{
        Display = "Sarah Lin"; Gender = "Female"; Dob = "1990-01-27"
        Phone = "+91 98450 10008"; AltPhone = "+91 80 4100 1008"; PersonalEmail = "sarah.lin@example.com"
        Bio = "Head of Product & Design shaping BRICK's editorial workspace UI, accessibility standards, and user workflows."
        Street = "5 Lavelle Road, Shanthala Nagar"; City = "Bengaluru"; State = "Karnataka"; Country = "India"; Postal = "560001"
        EcName = "Daniel Lin"; EcRel = "Spouse"; EcPhone = "+91 98450 20015"; EcAlt = $null
        Skills = @(@{ Name = "Design Systems"; Level = "EXPERT"; Years = 10 }, @{ Name = "Product Strategy"; Level = "EXPERT"; Years = 8 }, @{ Name = "UX Architecture"; Level = "EXPERT"; Years = 9 })
        Cert = @{ Name = "Nielsen Norman Group UX Master"; Org = "NN/g"; Id = "NNG-77120"; Issued = "2022-07-08" }
        Edu = @{ School = "National Institute of Design"; Degree = "M.Des"; Field = "Interaction Design"; Start = 2012; End = 2014 }
        Exp = @{ Company = "Brick HQ"; Title = "Head of Product & Design"; Loc = "Bengaluru"; Start = "2022-09-01"; Current = $true }
        Langs = @(@{ Name = "English"; Prof = "Native" }, @{ Name = "Mandarin"; Prof = "Native" })
    }
    "david.des@brickhq.app" = @{
        Display = "David Chen"; Gender = "Male"; Dob = "1994-05-09"
        Phone = "+91 98450 10009"; AltPhone = $null; PersonalEmail = "david.chen@example.com"
        Bio = "Design Lead for Product & UI/UX driving modular token systems, design critiques, and cross-functional reviews."
        Street = "63 Sadashivanagar 2nd Main"; City = "Bengaluru"; State = "Karnataka"; Country = "India"; Postal = "560080"
        EcName = "Mei Chen"; EcRel = "Parent"; EcPhone = "+91 98450 20017"; EcAlt = $null
        Skills = @(@{ Name = "Figma"; Level = "EXPERT"; Years = 7 }, @{ Name = "UI Prototyping"; Level = "EXPERT"; Years = 6 }, @{ Name = "Design Critique Facilitation"; Level = "ADVANCED"; Years = 5 })
        Cert = @{ Name = "Google UX Design Professional"; Org = "Coursera / Google"; Id = "GUX-41209"; Issued = "2023-03-14" }
        Edu = @{ School = "IIT Bombay IDC"; Degree = "B.Des"; Field = "Communication Design"; Start = 2012; End = 2016 }
        Exp = @{ Company = "Brick HQ"; Title = "Design Lead"; Loc = "Bengaluru"; Start = "2023-05-15"; Current = $true }
        Langs = @(@{ Name = "English"; Prof = "Fluent" }, @{ Name = "Mandarin"; Prof = "Conversational" })
    }
    "chloe.des@brickhq.app" = @{
        Display = "Chloe Adams"; Gender = "Trans"; Dob = "1995-12-03"
        Phone = "+91 98450 10010"; AltPhone = $null; PersonalEmail = "chloe.adams@example.com"
        Bio = "Senior Product Designer crafting WCAG AA accessible layouts, responsive CSS grids, and interactive workspace flows."
        Street = "21 Ulsoor Lake Road"; City = "Bengaluru"; State = "Karnataka"; Country = "India"; Postal = "560042"
        EcName = "Olivia Adams"; EcRel = "Sibling"; EcPhone = "+91 98450 20019"; EcAlt = $null
        Skills = @(@{ Name = "Accessibility (WCAG AA)"; Level = "EXPERT"; Years = 6 }, @{ Name = "CSS Grid & Flexbox"; Level = "EXPERT"; Years = 6 }, @{ Name = "Visual Systems"; Level = "ADVANCED"; Years = 5 })
        Cert = @{ Name = "IAAP CPACC Accessibility"; Org = "IAAP"; Id = "IAAP-61822"; Issued = "2024-06-19" }
        Edu = @{ School = "Srishti Institute of Art & Design"; Degree = "B.Des"; Field = "Human Centered Design"; Start = 2013; End = 2017 }
        Exp = @{ Company = "Brick HQ"; Title = "Senior Product Designer"; Loc = "Bengaluru"; Start = "2023-10-01"; Current = $true }
        Langs = @(@{ Name = "English"; Prof = "Native" }, @{ Name = "French"; Prof = "Conversational" })
    }
    "liam.des@brickhq.app" = @{
        Display = "Liam Brooks"; Gender = "Male"; Dob = "1996-08-18"
        Phone = "+91 98450 10011"; AltPhone = $null; PersonalEmail = "liam.brooks@example.com"
        Bio = "UX Researcher synthesizing customer onboarding studies, usability benchmarks, and role workflow feedback."
        Street = "9 Jayanagar 3rd Block"; City = "Bengaluru"; State = "Karnataka"; Country = "India"; Postal = "560011"
        EcName = "Claire Brooks"; EcRel = "Spouse"; EcPhone = "+91 98450 20021"; EcAlt = $null
        Skills = @(@{ Name = "User Interviews"; Level = "EXPERT"; Years = 5 }, @{ Name = "Usability Testing"; Level = "EXPERT"; Years = 5 }, @{ Name = "Journey Mapping"; Level = "ADVANCED"; Years = 4 })
        Cert = @{ Name = "UX Research Foundations"; Org = "IxDF"; Id = "IXDF-51092"; Issued = "2023-11-05" }
        Edu = @{ School = "Delhi University"; Degree = "M.A."; Field = "Cognitive Psychology"; Start = 2017; End = 2019 }
        Exp = @{ Company = "Brick HQ"; Title = "UX Researcher"; Loc = "Bengaluru"; Start = "2024-04-01"; Current = $true }
        Langs = @(@{ Name = "English"; Prof = "Native" }, @{ Name = "German"; Prof = "Conversational" })
    }
    "nadia.des@brickhq.app" = @{
        Display = "Nadia Kapoor"; Gender = "Female"; Dob = "2003-10-22"
        Phone = "+91 98450 10012"; AltPhone = $null; PersonalEmail = "nadia.kapoor@example.com"
        Bio = "UI/UX Design Intern maintaining Figma component tokens, icon audits, and spacing consistency across portals."
        Street = "55 Whitefield Main Road"; City = "Bengaluru"; State = "Karnataka"; Country = "India"; Postal = "560066"
        EcName = "Anil Kapoor"; EcRel = "Parent"; EcPhone = "+91 98450 20023"; EcAlt = $null
        Skills = @(@{ Name = "Figma Tokens"; Level = "INTERMEDIATE"; Years = 2 }, @{ Name = "Component QA"; Level = "INTERMEDIATE"; Years = 2 }, @{ Name = "Responsive UI"; Level = "INTERMEDIATE"; Years = 1 })
        Cert = @{ Name = "Figma Design Systems 101"; Org = "DesignLab"; Id = "DL-2025-883"; Issued = "2025-09-10" }
        Edu = @{ School = "PES University"; Degree = "B.Des"; Field = "Interaction & UI Design"; Start = 2022; End = 2026 }
        Exp = @{ Company = "Brick HQ"; Title = "UI/UX Design Intern"; Loc = "Bengaluru"; Start = "2026-06-01"; Current = $true }
        Langs = @(@{ Name = "English"; Prof = "Fluent" }, @{ Name = "Hindi"; Prof = "Native" })
    }
}

$enrichedProfiles = 0
foreach ($emailKey in $profileCatalog.Keys) {
    $spec = $profileCatalog[$emailKey]
    $empRec = $empByEmail[$emailKey]
    if (-not $empRec) { continue }
    if (-not $sessions.ContainsKey($emailKey)) {
        $firstPart = ($empRec.fullName.Trim() -split '\s+')[0]
        $pwd = if ($userPasswordsByEmail.ContainsKey($emailKey)) { $userPasswordsByEmail[$emailKey] } else { Get-UserPassword -FirstName $firstPart }
        $sessions[$emailKey] = Login-BrickUser -Email $empRec.email -Password $pwd
    }
    $uSess = $sessions[$emailKey]

    $null = Invoke-BrickJson -Method "PUT" -Url "$BaseUrl/api/me/profile" -Session $uSess -Body @{
        displayName      = $spec.Display
        personalEmail    = $spec.PersonalEmail
        phoneNumber      = $spec.Phone
        alternatePhone   = $spec.AltPhone
        dateOfBirth      = $spec.Dob
        gender           = $spec.Gender
        bio              = $spec.Bio
        address          = @{
            streetAddress = $spec.Street
            city          = $spec.City
            state         = $spec.State
            country       = $spec.Country
            postalCode    = $spec.Postal
        }
        emergencyContact = @{
            contactName    = $spec.EcName
            relationship   = $spec.EcRel
            phoneNumber    = $spec.EcPhone
            alternatePhone = $spec.EcAlt
            clear          = $false
        }
    }

    $profInfo = (Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/me/professional" -Session $uSess).data
    $existingSkills = @($profInfo.skills | ForEach-Object { $_.skillName.ToLowerInvariant() })
    foreach ($sk in $spec.Skills) {
        if ($existingSkills -notcontains $sk.Name.ToLowerInvariant()) {
            $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/me/professional/skills" -Session $uSess -Body @{
                skillName         = $sk.Name
                proficiencyLevel  = $sk.Level
                yearsOfExperience = $sk.Years
            }
        }
    }
    if (@($profInfo.certifications).Count -eq 0 -and $spec.Cert) {
        $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/me/professional/certifications" -Session $uSess -Body @{
            name                = $spec.Cert.Name
            issuingOrganization = $spec.Cert.Org
            credentialId        = $spec.Cert.Id
            issuedDate          = $spec.Cert.Issued
        }
    }
    if (@($profInfo.education).Count -eq 0 -and $spec.Edu) {
        $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/me/professional/education" -Session $uSess -Body @{
            institution  = $spec.Edu.School
            degree       = $spec.Edu.Degree
            fieldOfStudy = $spec.Edu.Field
            startYear    = $spec.Edu.Start
            endYear      = $spec.Edu.End
        }
    }
    if (@($profInfo.workExperience).Count -eq 0 -and $spec.Exp) {
        $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/me/professional/experience" -Session $uSess -Body @{
            companyName = $spec.Exp.Company
            jobTitle    = $spec.Exp.Title
            location    = $spec.Exp.Loc
            startDate   = $spec.Exp.Start
            current     = $spec.Exp.Current
        }
    }
    $existingLangs = @($profInfo.languages | ForEach-Object { $_.languageName.ToLowerInvariant() })
    foreach ($lg in $spec.Langs) {
        if ($existingLangs -notcontains $lg.Name.ToLowerInvariant()) {
            $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/me/professional/languages" -Session $uSess -Body @{
                languageName = $lg.Name
                proficiency  = $lg.Prof
            }
        }
    }

    $null = Invoke-BrickJson -Method "PUT" -Url "$BaseUrl/api/me/preferences" -Session $uSess -Body @{
        theme                = "light"
        language             = "English"
        timezone             = "Asia/Kolkata"
        dateFormat           = "DD/MM/YYYY"
        timeFormat           = "24h"
        firstDayOfWeek       = "Monday"
        calendarView         = "week"
        defaultCalendar      = "Primary"
        desktopNotifications = $true
    }
    $enrichedProfiles++
}
Write-Host "   Enriched $enrichedProfiles profiles to 100% completion."

# 10. Seed Initial Completed Tasks & Approved Time Entries for Personal Overview Analytics
Write-Host "10. Seeding completed tasks & approved work hours..."
$allCurrentTasks = Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/tasks" -Session $ownerSession
$taskIdByKey = @{}
foreach ($t in $allCurrentTasks) {
    $tag = if ($t.tag) { $t.tag } else { $t.projectName }
    $k = ($t.title + "|" + $tag).ToLowerInvariant()
    $taskIdByKey[$k] = $t.id
}

$workHistorySpecs = @(
    @{ Email = $OwnerEmail;          Proj = "ORG"; Mins = 120 },
    @{ Email = "admin@brickhq.app";  Proj = "ORG"; Mins = 105 },
    @{ Email = "john.eng@brickhq.app";  Proj = "ENG"; Mins = 135 },
    @{ Email = "alex.eng@brickhq.app";  Proj = "ENG"; Mins = 150 },
    @{ Email = "peter.eng@brickhq.app"; Proj = "ENG"; Mins = 120 },
    @{ Email = "maya.eng@brickhq.app";  Proj = "ENG"; Mins = 110 },
    @{ Email = "rohan.eng@brickhq.app"; Proj = "ENG"; Mins = 95 },
    @{ Email = "sarah.des@brickhq.app"; Proj = "DES"; Mins = 130 },
    @{ Email = "david.des@brickhq.app"; Proj = "DES"; Mins = 140 },
    @{ Email = "chloe.des@brickhq.app"; Proj = "DES"; Mins = 115 },
    @{ Email = "liam.des@brickhq.app";  Proj = "DES"; Mins = 100 },
    @{ Email = "nadia.des@brickhq.app"; Proj = "DES"; Mins = 90 }
)

$completedSeedCount = 0
$loggedTimeCount = 0
$todayDateStr = $now.ToString("yyyy-MM-dd")
$yesterdayDateStr = $now.AddDays(-1).ToString("yyyy-MM-dd")

foreach ($ws in $workHistorySpecs) {
    $emailKey = $ws.Email.ToLowerInvariant()
    $emp = $empByEmail[$emailKey]
    $proj = $projectByKey[$ws.Proj]
    $uSess = $sessions[$emailKey]
    if (-not $emp -or -not $proj -or -not $uSess) { continue }

    $doneTitle = "Complete workspace setup & sprint kickoff — $($emp.fullName)"
    $doneKey = ($doneTitle + "|" + $proj.name).ToLowerInvariant()
    $doneTaskId = $taskIdByKey[$doneKey]

    if (-not $doneTaskId) {
        $taskBody = @{
            title       = $doneTitle
            description = "Completed initial onboarding deliverable for $($emp.fullName) under $($proj.name)."
            column      = "NEXT"
            priority    = "MEDIUM"
            status      = "IN_PROGRESS"
            projectId   = $proj.id
            assigneeId  = $emp.userId
            dueDate     = $now.AddDays(1).ToString("yyyy-MM-dd")
        }
        $createdDone = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/tasks" -Session $ownerSession -Body $taskBody
        $doneTaskId = $createdDone.id
        $null = Invoke-BrickJson -Method "PATCH" -Url "$BaseUrl/api/dashboard/tasks/$doneTaskId/status" -Session $uSess -Body @{ status = "COMPLETED" }
        $completedSeedCount++
    }

    $timeRes = (Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/me/overview/time?period=THIS_YEAR" -Session $uSess).data
    if (-not $timeRes.entries -or @($timeRes.entries).Count -eq 0) {
        $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/me/overview/time-entries" -Session $uSess -Body @{
            projectId        = $proj.id
            taskId           = $doneTaskId
            activityCategory = "TASK"
            entryDate        = $todayDateStr
            durationMinutes  = $ws.Mins
            billable         = $true
            description      = "Completed sprint kickoff deliverable"
        }
        $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/me/overview/time-entries" -Session $uSess -Body @{
            projectId        = $proj.id
            activityCategory = "PROJECT"
            entryDate        = $yesterdayDateStr
            durationMinutes  = 60
            billable         = $true
            description      = "Project planning and scope alignment"
        }
        $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/me/overview/time-entries" -Session $uSess -Body @{
            projectId        = $proj.id
            activityCategory = "MEETING"
            entryDate        = $todayDateStr
            durationMinutes  = 45
            billable         = $false
            description      = "Department and team alignment meeting"
        }
        $loggedTimeCount += 3
    }

    $afterTime = (Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/me/overview/time?period=THIS_YEAR" -Session $uSess).data
    foreach ($ts in @($afterTime.timesheets)) {
        if ($ts.status -ne "APPROVED") {
            $null = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/me/overview/timesheets/$($ts.id)/approve" -Session $ownerSession
        }
    }
}
Write-Host "   Completed $completedSeedCount onboarding tasks and logged $loggedTimeCount approved time entries."

# Refresh dev portal user list
try { $null = Invoke-WebRequest -Uri "$BaseUrl/api/dev/users" -Method Get -UseBasicParsing } catch {}

Write-Host "`n=== Provisioned Functional Office Summary ==="
$allAccounts | Format-Table -AutoSize
