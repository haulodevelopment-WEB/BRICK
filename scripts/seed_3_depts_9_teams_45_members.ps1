<#
.SYNOPSIS
    Populates the live halulo workspace with 3 Departments, 3 Teams per Department (9 Teams total),
    and 5 distinct active Employees per Team (45 team members + 3 dedicated Department Heads = 48 new accounts)
    via BRICK's authenticated REST APIs.
#>
[CmdletBinding()]
param(
    [string]$BaseUrl = $env:BRICK_BASE_URL,
    [string]$OwnerEmail = $env:BRICK_ADMIN_EMAIL,
    [string]$OwnerPassword = $env:BRICK_ADMIN_PASSWORD,
    [string]$DefaultEmployeePassword = $env:BRICK_EMPLOYEE_PASSWORD
)

$ErrorActionPreference = "Stop"
if ([string]::IsNullOrWhiteSpace($BaseUrl)) { $BaseUrl = "http://localhost:8080" }
if ([string]::IsNullOrWhiteSpace($OwnerEmail) -or [string]::IsNullOrWhiteSpace($OwnerPassword)) {
    throw "Owner credentials required. Pass -OwnerEmail and -OwnerPassword or set BRICK_ADMIN_EMAIL and BRICK_ADMIN_PASSWORD."
}
if ([string]::IsNullOrWhiteSpace($DefaultEmployeePassword)) {
    throw "Employee password required. Pass -DefaultEmployeePassword or set BRICK_EMPLOYEE_PASSWORD."
}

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
        $params["Body"] = ($Body | ConvertTo-Json -Depth 10)
    }
    $resp = Invoke-WebRequest @params
    if ([string]::IsNullOrWhiteSpace($resp.Content)) {
        return $null
    }
    return ($resp.Content | ConvertFrom-Json)
}

Write-Host "1. Authenticating as Owner ($OwnerEmail) at $BaseUrl..."
$ownerSession = New-Object Microsoft.PowerShell.Commands.WebRequestSession
$loginRes = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/auth/login" -Session $ownerSession -Body @{
    email    = $OwnerEmail
    password = $OwnerPassword
}
if (-not $loginRes.authenticated) {
    throw "Failed to authenticate Owner account $OwnerEmail"
}

$dirBefore = Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/employees" -Session $ownerSession
$existingByEmail = @{}
foreach ($e in $dirBefore.employees) {
    if ($e.email) {
        $existingByEmail[$e.email.ToLowerInvariant()] = $e.id
    }
}
$ownerEmpId = $existingByEmail[$OwnerEmail.ToLowerInvariant()]
Write-Host "   Authenticated org '$($loginRes.user.activeOrganizationName)' (Owner Employee ID: $ownerEmpId)"

$existingDepts = @{}
$deptDirBefore = Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/departments" -Session $ownerSession
foreach ($d in $deptDirBefore) {
    if ($d.name) {
        $existingDepts[$d.name.ToLowerInvariant()] = $d
    }
}

$existingTeams = @{}
$teamDirBefore = Invoke-BrickJson -Method "GET" -Url "$BaseUrl/api/teams" -Session $ownerSession
foreach ($t in $teamDirBefore) {
    if ($t.name) {
        $existingTeams[$t.name.ToLowerInvariant()] = $t
    }
}

function Ensure-ActiveEmployee {
    param(
        [string]$FirstName,
        [string]$LastName,
        [string]$Email,
        [string]$JobTitle,
        [string]$DepartmentId,
        [string]$ReportingManagerId,
        [string]$Message
    )
    $key = $Email.ToLowerInvariant()
    if ($existingByEmail.ContainsKey($key)) {
        return $existingByEmail[$key]
    }
    $invPayload = @{
        email              = $Email
        firstName          = $FirstName
        lastName           = $LastName
        jobTitle           = $JobTitle
        employmentType     = "Full-time"
        departmentId       = $DepartmentId
        orgRole            = "MEMBER"
        invitationMessage  = $Message
    }
    if (-not [string]::IsNullOrWhiteSpace($ReportingManagerId)) {
        $invPayload["reportingManagerId"] = $ReportingManagerId
    }
    $invRes = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/employees/invitations" -Session $ownerSession -Body $invPayload

    $acceptSession = New-Object Microsoft.PowerShell.Commands.WebRequestSession
    $acceptRes = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/employees/invitations/accept" -Session $acceptSession -Body @{
        token           = $invRes.token
        firstName       = $FirstName
        lastName        = $LastName
        password        = $DefaultEmployeePassword
        confirmPassword = $DefaultEmployeePassword
        termsAccepted   = $true
    }
    $empId = $acceptRes.employeeId
    $existingByEmail[$key] = $empId
    return $empId
}

$blueprint = @(
    @{
        Name        = "Development"
        Code        = "DEPT-DEV"
        Category    = "Technical"
        Icon        = "code"
        Description = "Core engineering, platform architecture, web applications, and automated quality engineering."
        Head        = @{ First = "John"; Last = "Carter"; Email = "john.head@halulo.brick.app"; Title = "VP of Engineering (Dept Head)" }
        Teams       = @(
            @{
                Name        = "Backend Development"
                Code        = "TEAM-BE-01"
                Category    = "Development"
                Icon        = "server"
                Description = "Core Spring Boot APIs, RBAC governance, database migrations, and distributed integrations."
                Lead        = @{ First = "Alex"; Last = "Rivera"; Email = "alex.dev@halulo.brick.app"; Title = "Staff Backend Lead" }
                Members     = @(
                    @{ First = "Peter"; Last = "Kim"; Email = "peter.dev@halulo.brick.app"; Title = "Senior Java Developer"; Role = "Core Contributor" },
                    @{ First = "Robert"; Last = "Nair"; Email = "robert.dev@halulo.brick.app"; Title = "API & Security Engineer"; Role = "Specialist" },
                    @{ First = "Maya"; Last = "Sharma"; Email = "maya.dev@halulo.brick.app"; Title = "Database Reliability Engineer"; Role = "Core Contributor" },
                    @{ First = "Rohan"; Last = "Verma"; Email = "rohan.dev@halulo.brick.app"; Title = "Backend Software Engineer"; Role = "Member" }
                )
            },
            @{
                Name        = "Frontend & Web"
                Code        = "TEAM-FE-02"
                Category    = "Development"
                Icon        = "layout"
                Description = "Interactive workspace UI, component architecture, responsiveness, and client-side state."
                Lead        = @{ First = "Priya"; Last = "Nair"; Email = "priya.dev@halulo.brick.app"; Title = "Frontend Engineering Lead" }
                Members     = @(
                    @{ First = "Ananya"; Last = "Sen"; Email = "ananya.dev@halulo.brick.app"; Title = "Senior UI Engineer"; Role = "Core Contributor" },
                    @{ First = "Karan"; Last = "Mehta"; Email = "karan.dev@halulo.brick.app"; Title = "Web Performance Engineer"; Role = "Specialist" },
                    @{ First = "Lucas"; Last = "Reed"; Email = "lucas.dev@halulo.brick.app"; Title = "Frontend Developer"; Role = "Member" },
                    @{ First = "Zoe"; Last = "Park"; Email = "zoe.dev@halulo.brick.app"; Title = "Accessibility Engineer"; Role = "Reviewer" }
                )
            },
            @{
                Name        = "Platform & QA"
                Code        = "TEAM-QA-03"
                Category    = "Quality"
                Icon        = "shield"
                Description = "Release automation, end-to-end verification, CI pipelines, and observability."
                Lead        = @{ First = "Marcus"; Last = "Cole"; Email = "marcus.dev@halulo.brick.app"; Title = "Platform & QA Lead" }
                Members     = @(
                    @{ First = "Neha"; Last = "Joshi"; Email = "neha.dev@halulo.brick.app"; Title = "Senior QA Automation Engineer"; Role = "Core Contributor" },
                    @{ First = "Ethan"; Last = "Blake"; Email = "ethan.dev@halulo.brick.app"; Title = "SDET Engineer"; Role = "Specialist" },
                    @{ First = "Diya"; Last = "Kulkarni"; Email = "diya.dev@halulo.brick.app"; Title = "Release Quality Analyst"; Role = "Reviewer" },
                    @{ First = "Sam"; Last = "Ortiz"; Email = "sam.dev@halulo.brick.app"; Title = "Build & Test Engineer"; Role = "Member" }
                )
            }
        )
    },
    @{
        Name        = "Design"
        Code        = "DEPT-DES"
        Category    = "Creative"
        Icon        = "palette"
        Description = "Product design craft, reusable visual systems, and user experience validation."
        Head        = @{ First = "Sarah"; Last = "Jenkins"; Email = "sarah.head@halulo.brick.app"; Title = "Head of Design (Dept Head)" }
        Teams       = @(
            @{
                Name        = "UI/UX Product Design"
                Code        = "TEAM-UX-01"
                Category    = "Design"
                Icon        = "figma"
                Description = "End-to-end workspace workflows, wireframing, interaction design, and usability polish."
                Lead        = @{ First = "David"; Last = "Chen"; Email = "david.des@halulo.brick.app"; Title = "Lead Product Designer" }
                Members     = @(
                    @{ First = "Chloe"; Last = "Bennett"; Email = "chloe.des@halulo.brick.app"; Title = "Senior Product Designer"; Role = "Core Contributor" },
                    @{ First = "Liam"; Last = "Brooks"; Email = "liam.des@halulo.brick.app"; Title = "Interaction Designer"; Role = "Specialist" },
                    @{ First = "Nadia"; Last = "Kapoor"; Email = "nadia.des@halulo.brick.app"; Title = "UX Designer"; Role = "Member" },
                    @{ First = "Ava"; Last = "Morales"; Email = "ava.des@halulo.brick.app"; Title = "Visual Product Designer"; Role = "Reviewer" }
                )
            },
            @{
                Name        = "Design Systems"
                Code        = "TEAM-DS-02"
                Category    = "Design"
                Icon        = "layers"
                Description = "Shared design tokens, editorial component kits, typography rules, and CSS architecture."
                Lead        = @{ First = "Claire"; Last = "Lin"; Email = "claire.des@halulo.brick.app"; Title = "Design Systems Lead" }
                Members     = @(
                    @{ First = "Noah"; Last = "Patel"; Email = "noah.des@halulo.brick.app"; Title = "Design Technologist"; Role = "Core Contributor" },
                    @{ First = "Sophia"; Last = "Vance"; Email = "sophia.des@halulo.brick.app"; Title = "Component Library Designer"; Role = "Specialist" },
                    @{ First = "Ryan"; Last = "Foster"; Email = "ryan.des@halulo.brick.app"; Title = "Token Systems Specialist"; Role = "Member" },
                    @{ First = "Tara"; Last = "Roy"; Email = "tara.des@halulo.brick.app"; Title = "Accessibility Designer"; Role = "Reviewer" }
                )
            },
            @{
                Name        = "Brand & Research"
                Code        = "TEAM-BR-03"
                Category    = "Design"
                Icon        = "compass"
                Description = "Customer interviews, field research synthesis, editorial graphics, and product storytelling."
                Lead        = @{ First = "Owen"; Last = "Grant"; Email = "owen.des@halulo.brick.app"; Title = "Brand & Research Lead" }
                Members     = @(
                    @{ First = "Meera"; Last = "Das"; Email = "meera.des@halulo.brick.app"; Title = "Senior UX Researcher"; Role = "Core Contributor" },
                    @{ First = "Leo"; Last = "Kim"; Email = "leo.des@halulo.brick.app"; Title = "Brand Illustrator"; Role = "Specialist" },
                    @{ First = "Aria"; Last = "Shah"; Email = "aria.des@halulo.brick.app"; Title = "User Research Coordinator"; Role = "Member" },
                    @{ First = "Nina"; Last = "Cruz"; Email = "nina.des@halulo.brick.app"; Title = "Motion & Brand Designer"; Role = "Member" }
                )
            }
        )
    },
    @{
        Name        = "Operations"
        Code        = "DEPT-OPS"
        Category    = "Operations"
        Icon        = "briefcase"
        Description = "Cloud infrastructure, delivery governance, security compliance, and operational readiness."
        Head        = @{ First = "Vikram"; Last = "Rao"; Email = "vikram.head@halulo.brick.app"; Title = "Director of Operations (Dept Head)" }
        Teams       = @(
            @{
                Name        = "Cloud & DevOps"
                Code        = "TEAM-DO-01"
                Category    = "Operations"
                Icon        = "cloud"
                Description = "Production PostgreSQL infrastructure, deployments, backups, and runtime reliability."
                Lead        = @{ First = "Elena"; Last = "Frost"; Email = "elena.ops@halulo.brick.app"; Title = "Cloud & DevOps Lead" }
                Members     = @(
                    @{ First = "Arjun"; Last = "Menon"; Email = "arjun.ops@halulo.brick.app"; Title = "Site Reliability Engineer"; Role = "Core Contributor" },
                    @{ First = "Hannah"; Last = "Cole"; Email = "hannah.ops@halulo.brick.app"; Title = "Infrastructure Engineer"; Role = "Specialist" },
                    @{ First = "Tarun"; Last = "Patel"; Email = "tarun.ops@halulo.brick.app"; Title = "Release Ops Specialist"; Role = "Member" },
                    @{ First = "Gabe"; Last = "Silva"; Email = "gabe.ops@halulo.brick.app"; Title = "Platform Support Engineer"; Role = "Member" }
                )
            },
            @{
                Name        = "Delivery & PMO"
                Code        = "TEAM-PM-02"
                Category    = "Operations"
                Icon        = "calendar"
                Description = "Cross-functional sprint coordination, capacity tracking, and milestone governance."
                Lead        = @{ First = "Victor"; Last = "Hayes"; Email = "victor.ops@halulo.brick.app"; Title = "Delivery & PMO Lead" }
                Members     = @(
                    @{ First = "Riya"; Last = "Bansal"; Email = "riya.ops@halulo.brick.app"; Title = "Technical Program Manager"; Role = "Core Contributor" },
                    @{ First = "Isaac"; Last = "Cole"; Email = "isaac.ops@halulo.brick.app"; Title = "Delivery Coordinator"; Role = "Specialist" },
                    @{ First = "Nisha"; Last = "Verma"; Email = "nisha.ops@halulo.brick.app"; Title = "Agile Operations Analyst"; Role = "Member" },
                    @{ First = "Omar"; Last = "Farah"; Email = "omar.ops@halulo.brick.app"; Title = "Resource Planner"; Role = "Member" }
                )
            },
            @{
                Name        = "Security & Compliance"
                Code        = "TEAM-SC-03"
                Category    = "Compliance"
                Icon        = "lock"
                Description = "Access audits, permission hygiene, SOC 2 controls, and workspace security governance."
                Lead        = @{ First = "Kiran"; Last = "Deshmukh"; Email = "kiran.ops@halulo.brick.app"; Title = "Security & Compliance Lead" }
                Members     = @(
                    @{ First = "Tanya"; Last = "Bose"; Email = "tanya.ops@halulo.brick.app"; Title = "Security Governance Analyst"; Role = "Core Contributor" },
                    @{ First = "Joel"; Last = "Carter"; Email = "joel.ops@halulo.brick.app"; Title = "Identity & Access Specialist"; Role = "Specialist" },
                    @{ First = "Kavya"; Last = "Iyer"; Email = "kavya.ops@halulo.brick.app"; Title = "Compliance Auditor"; Role = "Reviewer" },
                    @{ First = "Max"; Last = "Weber"; Email = "max.ops@halulo.brick.app"; Title = "Risk Operations Analyst"; Role = "Member" }
                )
            }
        )
    }
)

$summaryDepts = @()

foreach ($deptSpec in $blueprint) {
    $dKey = $deptSpec.Name.ToLowerInvariant()
    if ($existingDepts.ContainsKey($dKey)) {
        $deptObj = $existingDepts[$dKey]
        $deptId = $deptObj.id
        Write-Host "2. Reusing existing Department '$($deptSpec.Name)' ($deptId)"
    } else {
        $createdDept = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/departments" -Session $ownerSession -Body @{
            name              = $deptSpec.Name
            code              = $deptSpec.Code
            description       = $deptSpec.Description
            category          = $deptSpec.Category
            icon              = $deptSpec.Icon
            visibility        = "Organization-wide"
            allowTeamCreation = $true
        }
        $deptId = $createdDept.id
        $existingDepts[$dKey] = $createdDept
        Write-Host "2. Created Department '$($deptSpec.Name)' ($deptId)"
    }

    # Onboard and appoint dedicated Department Head
    $headSpec = $deptSpec.Head
    $headEmpId = Ensure-ActiveEmployee `
        -FirstName $headSpec.First -LastName $headSpec.Last -Email $headSpec.Email `
        -JobTitle $headSpec.Title -DepartmentId $deptId -ReportingManagerId $ownerEmpId `
        -Message "Welcome to $($deptSpec.Name) at BRICK."

    $null = Invoke-BrickJson -Method "PUT" -Url "$BaseUrl/api/departments/$deptId" -Session $ownerSession -Body @{
        departmentHeadId = $headEmpId
        changeReason     = "Appointed dedicated Department Head"
    }
    Write-Host "   -> Appointed Dept Head: $($headSpec.First) $($headSpec.Last) ($($headSpec.Email))"

    $teamSummaries = @()
    foreach ($teamSpec in $deptSpec.Teams) {
        $leadSpec = $teamSpec.Lead
        $leadEmpId = Ensure-ActiveEmployee `
            -FirstName $leadSpec.First -LastName $leadSpec.Last -Email $leadSpec.Email `
            -JobTitle $leadSpec.Title -DepartmentId $deptId -ReportingManagerId $headEmpId `
            -Message "Welcome as Team Lead for $($teamSpec.Name)."

        $memberInputs = @()
        foreach ($memSpec in $teamSpec.Members) {
            $memEmpId = Ensure-ActiveEmployee `
                -FirstName $memSpec.First -LastName $memSpec.Last -Email $memSpec.Email `
                -JobTitle $memSpec.Title -DepartmentId $deptId -ReportingManagerId $leadEmpId `
                -Message "Welcome to $($teamSpec.Name) in $($deptSpec.Name)."
            $memberInputs += @{
                employeeId = $memEmpId
                memberRole = $memSpec.Role
            }
        }

        $tKey = $teamSpec.Name.ToLowerInvariant()
        if ($existingTeams.ContainsKey($tKey)) {
            $teamObj = $existingTeams[$tKey]
            Write-Host "   -> Reusing existing Team '$($teamSpec.Name)' ($($teamObj.id))"
        } else {
            $teamObj = Invoke-BrickJson -Method "POST" -Url "$BaseUrl/api/teams" -Session $ownerSession -Body @{
                name               = $teamSpec.Name
                code               = $teamSpec.Code
                description        = $teamSpec.Description
                departmentId       = $deptId
                category           = $teamSpec.Category
                teamLeadId         = $leadEmpId
                reportingManagerId = $headEmpId
                visibility         = "Organization-wide"
                icon               = $teamSpec.Icon
                members            = $memberInputs
            }
            $existingTeams[$tKey] = $teamObj
            Write-Host "   -> Created Team '$($teamSpec.Name)' with lead $($leadSpec.First) $($leadSpec.Last) and memberCount=$($teamObj.memberCount)"
        }
        $teamSummaries += [PSCustomObject]@{
            TeamName    = $teamObj.name
            TeamId      = $teamObj.id
            Lead        = "$($leadSpec.First) $($leadSpec.Last)"
            MemberCount = $teamObj.memberCount
        }
    }

    $summaryDepts += [PSCustomObject]@{
        Department = $deptSpec.Name
        DeptId     = $deptId
        DeptHead   = "$($headSpec.First) $($headSpec.Last)"
        Teams      = $teamSummaries
    }
}

Write-Host "3. Priming Developer Portal password cache for all 49 accounts..."
for ($i = 0; $i -lt 4; $i++) {
    $null = Invoke-WebRequest -Uri "$BaseUrl/api/dev/users" -Method Get -UseBasicParsing
}

Write-Host "`nCompleted 3 Departments, 9 Teams, 48 New Employees provisioning:"
$summaryDepts | ConvertTo-Json -Depth 5
