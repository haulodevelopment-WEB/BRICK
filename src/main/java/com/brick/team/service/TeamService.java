package com.brick.team.service;

import com.brick.activity.entity.ActivityEventType;
import com.brick.activity.service.ActivityService;
import com.brick.activity.service.AuditLogService;
import com.brick.calendar.dto.CalendarEventDto;
import com.brick.calendar.repository.CalendarEventRepository;
import com.brick.calendar.service.CalendarService;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ConflictException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.department.dto.DepartmentProjectDto;
import com.brick.department.entity.DepartmentMember;
import com.brick.department.repository.DepartmentMemberRepository;
import com.brick.department.service.DepartmentService;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.notification.service.NotificationService;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.Organization;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectMember;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.entity.ProjectTeamAssignment;
import com.brick.project.repository.ProjectMemberRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.project.repository.ProjectTeamAssignmentRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.security.OrganizationAccessService.CandidateEmployee;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.team.dto.*;
import com.brick.team.dto.TeamDto.Capabilities;
import com.brick.team.dto.TeamDto.TeamLeadHistoryDto;
import com.brick.team.dto.TeamListingResponseDto.SummaryStats;
import com.brick.team.entity.*;
import com.brick.team.repository.*;
import com.brick.user.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
@Slf4j
@RequiredArgsConstructor
public class TeamService {

    private static final String ROLE_TEAM_LEAD = "Team Lead";
    private static final String ROLE_ASSISTANT_LEAD = "Assistant Team Lead";
    private static final String ROLE_MEMBER = "Member";

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_ARCHIVED = "ARCHIVED";
    private static final String STATUS_INACTIVE = "INACTIVE";
    private static final String STATUS_REMOVED = "REMOVED";

    private static final String VIS_ORG_WIDE = "ORGANIZATION_WIDE";
    private static final String VIS_RESTRICTED = "RESTRICTED";

    private static final String ASSIGN_TEAM_LEAD = "TEAM_LEAD";
    private static final String ASSIGN_ASSISTANT = "ASSISTANT_LEAD";

    private static final List<String> CATEGORIES = List.of(
            "Development", "Design", "Marketing", "Sales", "Human Resources",
            "Finance", "Operations", "Customer Support", "Research", "Other"
    );
    private static final List<String> ICONS = List.of(
            "users", "code", "palette", "rocket", "layers", "shield", "compass", "sparkles", "briefcase", "cpu"
    );
    private static final List<String> DEFAULT_PERM_KEYS = List.of(
            "VIEW_PROJECTS", "MANAGE_TASKS", "INVITE_MEMBERS", "CHRONICLE_UPDATES"
    );

    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final TeamLeadAssignmentRepository teamLeadAssignmentRepository;
    private final TeamPermissionRepository teamPermissionRepository;
    private final TeamActivityRepository teamActivityRepository;
    private final TeamTransferRepository teamTransferRepository;
    private final DepartmentRepository departmentRepository;
    private final DepartmentMemberRepository departmentMemberRepository;
    private final EmployeeRepository employeeRepository;
    private final ProjectRepository projectRepository;
    private final ProjectTeamAssignmentRepository projectTeamAssignmentRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final TaskRepository taskRepository;
    private final CalendarEventRepository calendarEventRepository;
    private final CalendarService calendarService;
    private final OrganizationAccessService accessService;
    private final DepartmentService departmentService;
    private final ActivityService activityService;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;
    private final com.brick.workspace.service.WorkspaceScopeService workspaceScopeService;

    @Transactional(readOnly = true)
    public List<TeamDto> getTeams(String search, UUID departmentId, UUID leadId, String status, String category) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        List<Team> visibleTeams = loadAuthorizedTeams(ctx);
        TeamMetricsSnapshot metrics = computeAuthorizedMetrics(ctx, visibleTeams);

        return visibleTeams.stream()
                .filter(t -> departmentId == null || (t.getDepartment() != null && Objects.equals(t.getDepartment().getId(), departmentId)))
                .filter(t -> leadId == null || (t.getTeamLead() != null && Objects.equals(t.getTeamLead().getId(), leadId)))
                .filter(t -> status == null || status.isBlank() || "ALL".equalsIgnoreCase(status) || status.equalsIgnoreCase(t.getStatus()))
                .filter(t -> category == null || category.isBlank() || "ALL".equalsIgnoreCase(category) || category.equalsIgnoreCase(t.getCategory()))
                .filter(t -> matchesTeamSearch(t, search))
                .map(t -> toSummaryDto(ctx, t, metrics))
                .toList();
    }

    @Transactional(readOnly = true)
    public TeamListingResponseDto getTeamsDirectory(
            String search, UUID departmentId, UUID leadId, String status, String category, int page, int size) {
        return getTeamsDirectory(search, departmentId, leadId, status, category, null, page, size);
    }

    @Transactional(readOnly = true)
    public TeamListingResponseDto getVisibleTeams(
            String search, UUID departmentId, UUID leadId, String status, String category, String scope, int page, int size) {
        return getTeamsDirectory(search, departmentId, leadId, status, category, scope, page, size);
    }

    @Transactional(readOnly = true)
    public TeamListingResponseDto getTeamsDirectory(
            String search, UUID departmentId, UUID leadId, String status, String category, String scope, int page, int size) {
        return getTeamsDirectory(search, departmentId, null, null, leadId, status, category, scope, page, size);
    }

    @Transactional(readOnly = true)
    public TeamListingResponseDto getTeamsDirectory(
            String search, UUID departmentId, UUID teamId, String scopeType, UUID leadId,
            String status, String category, String scope, int page, int size) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        var scopeFilter = (scopeType != null || departmentId != null || teamId != null)
                ? workspaceScopeService.validateRequestedScope(ctx, scopeType, departmentId, teamId)
                : null;
        List<Team> allVisible = loadAuthorizedTeams(ctx);
        TeamMetricsSnapshot metrics = computeAuthorizedMetrics(ctx, allVisible);

        String normalizedScope = scope != null ? scope.trim().toUpperCase(Locale.ROOT) : "ALL";
        List<TeamDto> filtered = allVisible.stream()
                .filter(t -> {
                    if (scopeFilter == null) return true;
                    if (scopeFilter.isSelfOnly()) return isMyTeam(ctx, t);
                    if (scopeFilter.selectedTeamId() != null) {
                        return Objects.equals(t.getId(), scopeFilter.selectedTeamId());
                    }
                    if (scopeFilter.selectedDepartmentId() != null) {
                        return t.getDepartment() != null
                                && Objects.equals(t.getDepartment().getId(), scopeFilter.selectedDepartmentId());
                    }
                    return true;
                })
                .filter(t -> {
                    if ("MY".equals(normalizedScope)) {
                        return isMyTeam(ctx, t);
                    }
                    if ("ARCHIVED".equals(normalizedScope)) {
                        return !STATUS_ACTIVE.equalsIgnoreCase(t.getStatus());
                    }
                    return true;
                })
                .filter(t -> departmentId == null || (t.getDepartment() != null && Objects.equals(t.getDepartment().getId(), departmentId)))
                .filter(t -> leadId == null || (t.getTeamLead() != null && Objects.equals(t.getTeamLead().getId(), leadId)))
                .filter(t -> status == null || status.isBlank() || "ALL".equalsIgnoreCase(status) || status.equalsIgnoreCase(t.getStatus()))
                .filter(t -> category == null || category.isBlank() || "ALL".equalsIgnoreCase(category) || category.equalsIgnoreCase(t.getCategory()))
                .filter(t -> matchesTeamSearch(t, search))
                .map(t -> toSummaryDto(ctx, t, metrics))
                .toList();

        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        int fromIdx = Math.min(safePage * safeSize, filtered.size());
        int toIdx = Math.min(fromIdx + safeSize, filtered.size());
        int totalPages = filtered.isEmpty() ? 1 : (int) Math.ceil((double) filtered.size() / safeSize);

        long activeTeams = allVisible.stream().filter(t -> STATUS_ACTIVE.equalsIgnoreCase(t.getStatus())).count();
        long withoutLead = allVisible.stream().filter(t -> t.getTeamLead() == null).count();

        boolean canCreateAny = departmentRepository.findByOrganizationIdWithDetails(org.getId()).stream()
                .filter(d -> STATUS_ACTIVE.equalsIgnoreCase(d.getStatus()))
                .anyMatch(d -> accessService.canCreateTeam(ctx, d));

        boolean isOwner = ctx.role() == MembershipRole.OWNER;
        boolean isAdmin = ctx.role() == MembershipRole.ADMIN;
        boolean isManager = ctx.role() == MembershipRole.MANAGER;
        boolean isDeptHead = accessService.isDepartmentHeadOrAssistant(ctx);
        boolean isTeamLead = accessService.isAnyTeamLead(ctx);

        boolean canViewAllTeamsTab = isOwner || isAdmin || isManager || isDeptHead;
        boolean canViewArchivedTab = isOwner
                || (isAdmin && accessService.hasModulePermission(ctx, OrganizationAccessService.MODULE_TEAMS, OrganizationAccessService.ACTION_VIEW))
                || (isManager && (allVisible.stream().anyMatch(t -> accessService.canArchiveTeam(ctx, t))
                || accessService.hasModulePermission(ctx, OrganizationAccessService.MODULE_TEAMS, OrganizationAccessService.ACTION_DELETE)))
                || isDeptHead;
        boolean canViewSettingsTab = canViewAllTeamsTab || isTeamLead
                || allVisible.stream().anyMatch(t -> accessService.canEditTeam(ctx, t));
        boolean canManageDepartments = accessService.canCreateDepartment(ctx)
                || isDeptHead
                || (isManager && accessService.hasModulePermission(ctx, OrganizationAccessService.MODULE_DEPARTMENTS, OrganizationAccessService.ACTION_EDIT));

        return TeamListingResponseDto.builder()
                .summary(SummaryStats.builder()
                        .totalTeams(allVisible.size())
                        .activeTeams(activeTeams)
                        .totalTeamMembers(metrics.distinctMembersCount())
                        .teamsWithoutLead(withoutLead)
                        .activeProjectCount(metrics.distinctActiveProjectCount())
                        .openTasksCount(metrics.distinctOpenTaskCount())
                        .build())
                .items(filtered.subList(fromIdx, toIdx))
                .totalElements(filtered.size())
                .totalPages(totalPages)
                .page(safePage)
                .size(safeSize)
                .canCreateTeam(canCreateAny)
                .canViewAllTeamsTab(canViewAllTeamsTab)
                .canViewArchivedTab(canViewArchivedTab)
                .canViewSettingsTab(canViewSettingsTab)
                .canManageDepartments(canManageDepartments)
                .effectiveRoleLabel(resolveEffectiveRoleLabel(isOwner, isAdmin, isManager, isDeptHead, isTeamLead))
                .build();
    }

    @Transactional(readOnly = true)
    public TeamDto getTeamDetail(UUID teamId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Team team = teamRepository.findByIdAndOrganizationIdWithDetails(teamId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Team not found: " + teamId));
        accessService.requireCanViewTeam(ctx, team);

        List<TeamMember> members = teamMemberRepository.findByTeamIdWithEmployee(teamId);
        List<TeamPermission> permissions = teamPermissionRepository.findByTeamId(teamId);
        List<TeamLeadAssignment> leadHistory = teamLeadAssignmentRepository.findByTeamIdWithDetails(teamId);
        Page<TeamActivity> actPage = teamActivityRepository
                .findByTeamIdAndOrganizationIdOrderByCreatedAtDesc(teamId, org.getId(), PageRequest.of(0, 15));

        Map<UUID, List<String>> empTeamsMap = buildEmployeeTeamsMap(org.getId());
        TeamMetricsSnapshot metrics = computeAuthorizedMetrics(ctx, List.of(team));

        TeamDto dto = toFullDto(ctx, team, members, permissions, empTeamsMap, metrics);
        dto.setLeadHistory(leadHistory.stream().map(this::toLeadHistoryDto).toList());
        dto.setRecentActivity(actPage.getContent().stream().map(this::toActivityDto).toList());
        return dto;
    }

    @Transactional(readOnly = true)
    public TeamOptionsDto getTeamOptions(UUID departmentId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();

        List<Team> editableTeams = loadAuthorizedTeams(ctx);
        boolean canCreateAny = departmentRepository.findByOrganizationIdOrderBySortOrderAsc(org.getId()).stream()
                .filter(d -> STATUS_ACTIVE.equalsIgnoreCase(d.getStatus()))
                .anyMatch(d -> accessService.canCreateTeam(ctx, d));
        boolean canManageAnyTeam = canCreateAny || editableTeams.stream().anyMatch(t ->
                accessService.canManageTeamMembers(ctx, t) || accessService.canEditTeam(ctx, t) || accessService.canChangeTeamLead(ctx, t));

        List<TeamOptionsDto.DepartmentOptionDto> departments = departmentRepository
                .findByOrganizationIdOrderBySortOrderAsc(org.getId())
                .stream()
                .filter(d -> STATUS_ACTIVE.equalsIgnoreCase(d.getStatus()))
                .filter(d -> canManageAnyTeam
                        ? (accessService.canCreateTeam(ctx, d) || accessService.canViewDepartment(ctx, d))
                        : accessService.canViewDepartment(ctx, d))
                .map(d -> TeamOptionsDto.DepartmentOptionDto.builder()
                        .id(d.getId())
                        .code(d.getDepartmentCode())
                        .name(d.getName())
                        .subtitle(d.getSubtitle())
                        .status(d.getStatus())
                        .build())
                .toList();

        List<TeamOptionsDto.EmployeeOptionDto> employees;
        if (!canManageAnyTeam) {
            employees = List.of();
        } else {
            Map<UUID, List<String>> empTeamsMap = buildEmployeeTeamsMap(org.getId());
            List<CandidateEmployee> candidates = accessService.listSelectableCandidates(ctx);

            employees = candidates.stream()
                    .map(c -> TeamOptionsDto.EmployeeOptionDto.builder()
                            .id(c.id())
                            .userId(c.userId())
                            .name(c.name())
                            .initials(c.initials())
                            .jobTitle(c.jobTitle())
                            .departmentId(c.departmentId())
                            .departmentName(c.departmentName())
                            .email(c.email())
                            .cardTheme(c.cardTheme())
                            .status(c.status())
                            .existingTeams(empTeamsMap.getOrDefault(c.id(), List.of()))
                            .build())
                    .toList();
        }

        List<TeamOptionsDto.EmployeeOptionDto> departmentEmployees = departmentId != null
                ? employees.stream()
                        .filter(e -> Objects.equals(e.getDepartmentId(), departmentId))
                        .toList()
                : employees;

        return TeamOptionsDto.builder()
                .departments(departments)
                .employees(employees)
                .departmentEmployees(departmentEmployees)
                .categories(CATEGORIES)
                .icons(ICONS)
                .visibilityOptions(List.of("Organization-wide", "Restricted"))
                .defaultPermissions(List.of("View Projects", "Manage Tasks", "Invite Members", "Chronicle Updates"))
                .memberRoles(List.of(
                        ROLE_TEAM_LEAD, ROLE_ASSISTANT_LEAD, "Core Contributor", "Specialist", "Reviewer", ROLE_MEMBER
                ))
                .build();
    }

    @Transactional
    public TeamDto createTeam(CreateTeamRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        accessService.requireOrganizationAccountType(ctx.organization(), "Creating teams");
        if (req == null) {
            throw new BadRequestException("Team request cannot be null");
        }
        if (req.getName() == null || req.getName().isBlank()) {
            throw new BadRequestException("Team name is required");
        }
        if (req.getDescription() == null || req.getDescription().isBlank()) {
            throw new BadRequestException("Team description is required");
        }
        if (req.getDepartmentId() == null) {
            throw new BadRequestException("Department is required");
        }

        Organization org = ctx.organization();
        User currentUser = ctx.user();

        Department department = departmentRepository.findByIdAndOrganizationId(req.getDepartmentId(), org.getId())
                .orElseThrow(() -> new BadRequestException("Selected department does not exist in this organization"));

        if (!STATUS_ACTIVE.equalsIgnoreCase(department.getStatus())) {
            throw new BadRequestException("Cannot create teams inside an archived department");
        }
        accessService.requireCanCreateTeam(ctx, department);

        String trimmedName = req.getName().trim();
        if (teamRepository.existsByOrganizationIdAndNameIgnoreCase(org.getId(), trimmedName)) {
            throw new BadRequestException("A team with name '" + trimmedName + "' already exists");
        }

        String code = req.getCode() != null && !req.getCode().isBlank()
                ? req.getCode().trim().toUpperCase(Locale.ROOT)
                : generateTeamCode(org.getId(), trimmedName);
        if (teamRepository.existsByOrganizationIdAndCodeIgnoreCase(org.getId(), code)) {
            code = code + "-" + (System.currentTimeMillis() % 1000);
        }

        Employee teamLead = null;
        if (req.getTeamLeadId() != null) {
            teamLead = accessService.resolveOrProvisionEmployee(org, req.getTeamLeadId(), "Team Lead");
            requireActiveEmployee(teamLead, "Team Lead");
            ensureLeadEligibleForDepartment(org, department, teamLead, currentUser);
        }

        Employee assistantLead = req.getAssistantTeamLeadId() != null
                ? accessService.resolveOrProvisionEmployee(org, req.getAssistantTeamLeadId(), "Assistant Team Lead")
                : null;
        if (assistantLead != null) requireActiveEmployee(assistantLead, "Assistant Team Lead");
        if (assistantLead != null && teamLead != null && Objects.equals(assistantLead.getId(), teamLead.getId())) {
            assistantLead = null; // Same person cannot simultaneously hold separate Assistant slot
        }

        Employee reportingManager = req.getReportingManagerId() != null
                ? accessService.resolveOrProvisionEmployee(org, req.getReportingManagerId(), "Reporting Manager")
                : null;
        if (reportingManager != null) requireActiveEmployee(reportingManager, "Reporting Manager");

        String visibility = normalizeVisibility(req.getVisibility());

        Team team = Team.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .department(department)
                .name(trimmedName)
                .code(code)
                .description(req.getDescription().trim())
                .category(trimOrNull(req.getCategory()) != null ? req.getCategory().trim() : "General")
                .status(STATUS_ACTIVE)
                .icon(trimOrNull(req.getIcon()))
                .logoUrl(trimOrNull(req.getLogoUrl()))
                .teamLead(teamLead)
                .assistantTeamLead(assistantLead)
                .reportingManager(reportingManager)
                .visibility(visibility)
                .createdBy(currentUser)
                .build();

        team = teamRepository.save(team);

        Map<UUID, String> memberRoleMap = new LinkedHashMap<>();
        if (teamLead != null) {
            memberRoleMap.put(teamLead.getId(), ROLE_TEAM_LEAD);
        }
        if (assistantLead != null) {
            memberRoleMap.put(assistantLead.getId(), ROLE_ASSISTANT_LEAD);
        }

        if (req.getMembers() != null) {
            for (TeamMemberInputDto memberInput : req.getMembers()) {
                if (memberInput.getEmployeeId() != null) {
                    Employee resolvedMember = accessService.resolveOrProvisionEmployee(
                            org, memberInput.getEmployeeId(), "Team member");
                    requireActiveEmployee(resolvedMember, "Team member");
                    String role = (memberInput.getMemberRole() == null || memberInput.getMemberRole().isBlank())
                            ? ROLE_MEMBER : memberInput.getMemberRole().trim();
                    memberRoleMap.putIfAbsent(resolvedMember.getId(), role);
                }
            }
        }

        List<TeamMember> savedMembers = new ArrayList<>();
        LocalDate now = LocalDate.now();
        for (Map.Entry<UUID, String> entry : memberRoleMap.entrySet()) {
            Employee emp = employeeRepository.findByIdAndOrganizationId(entry.getKey(), org.getId()).orElse(null);
            if (emp != null) {
                TeamMember member = TeamMember.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .team(team)
                        .employee(emp)
                        .memberRole(entry.getValue())
                        .status(STATUS_ACTIVE)
                        .joinedDate(now)
                        .addedBy(currentUser)
                        .build();
                savedMembers.add(teamMemberRepository.save(member));
            }
        }

        if (teamLead != null) {
            saveLeadAssignment(org, team, teamLead, ASSIGN_TEAM_LEAD, currentUser, "Initial Team Lead assignment");
        }
        if (assistantLead != null) {
            saveLeadAssignment(org, team, assistantLead, ASSIGN_ASSISTANT, currentUser, "Initial Assistant Lead assignment");
        }

        List<TeamPermission> savedPermissions = new ArrayList<>();
        for (String permKey : DEFAULT_PERM_KEYS) {
            savedPermissions.add(teamPermissionRepository.save(TeamPermission.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .team(team)
                    .permissionKey(permKey)
                    .permissionValue("ENABLED")
                    .build()));
        }

        String summary = "Team \"" + team.getName() + "\" (" + team.getCode() + ") created under "
                + department.getName()
                + (teamLead != null ? " with lead " + teamLead.getFullName() : " (no Team Lead assigned yet)");
        recordTeamActivity(org, team, currentUser, "TEAM_CREATED", summary, null);
        departmentService.recordDepartmentActivity(org, department, currentUser, "TEAM_CREATED", summary, null);
        activityService.recordEvent(org, currentUser, ActivityEventType.TEAM_CREATED,
                "TEAM", team.getId(), "Created team " + team.getName(), summary);
        auditLogService.record(org, currentUser, ctx.role(), "TEAM_CREATED", "TEAM", team.getId(),
                null, Map.of("name", team.getName(), "code", team.getCode(), "departmentId", department.getId(),
                        "teamLead", teamLead != null ? teamLead.getFullName() : "Unassigned"), null);
        if (teamLead != null && teamLead.getUser() != null) {
            notificationService.recordUserNotifications(
                    org,
                    List.of(teamLead.getUser()),
                    currentUser,
                    "UPDATES",
                    "ASSIGNMENT",
                    "TEAMS",
                    "Assigned as Team Lead: " + team.getName(),
                    department.getName(),
                    teamLead.getFullName() + " was assigned as Team Lead for " + team.getName() + ".",
                    team.getName(),
                    "TEAM",
                    team.getId(),
                    "/workspace/teams/" + team.getId());
        }

        return toFullDto(ctx, team, savedMembers, savedPermissions, buildEmployeeTeamsMap(org.getId()),
                TeamMetricsSnapshot.empty());
    }

    @Transactional
    public TeamDto updateTeam(UUID teamId, UpdateTeamRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        accessService.requireOrganizationAccountType(org, "Updating teams");
        Team team = teamRepository.findByIdAndOrganizationIdWithDetails(teamId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Team not found: " + teamId));

        accessService.requireCanEditTeam(ctx, team);
        if (!STATUS_ACTIVE.equalsIgnoreCase(team.getStatus())) {
            throw new ConflictException("Archived teams cannot be edited until reactivated");
        }

        Map<String, Object> beforeState = Map.of(
                "name", team.getName(),
                "department", team.getDepartment().getName(),
                "visibility", team.getVisibility()
        );

        if (req.getName() != null && !req.getName().isBlank()) {
            String newName = req.getName().trim();
            if (!newName.equalsIgnoreCase(team.getName())
                    && teamRepository.existsByOrganizationIdAndNameIgnoreCaseAndIdNot(org.getId(), newName, teamId)) {
                throw new BadRequestException("A team with name '" + newName + "' already exists");
            }
            team.setName(newName);
        }

        if (req.getCode() != null && !req.getCode().isBlank()) {
            String newCode = req.getCode().trim().toUpperCase(Locale.ROOT);
            if (!newCode.equalsIgnoreCase(team.getCode())
                    && teamRepository.existsByOrganizationIdAndCodeIgnoreCaseAndIdNot(org.getId(), newCode, teamId)) {
                throw new BadRequestException("Team code '" + newCode + "' is already in use");
            }
            team.setCode(newCode);
        }

        if (req.getDescription() != null && !req.getDescription().isBlank()) {
            team.setDescription(req.getDescription().trim());
        }
        if (req.getCategory() != null) team.setCategory(trimOrNull(req.getCategory()));
        if (req.getIcon() != null) team.setIcon(trimOrNull(req.getIcon()));
        if (req.getLogoUrl() != null) team.setLogoUrl(trimOrNull(req.getLogoUrl()));
        if (req.getVisibility() != null && !req.getVisibility().isBlank()) {
            team.setVisibility(normalizeVisibility(req.getVisibility()));
        }

        Department previousDept = team.getDepartment();
        boolean deptChanged = false;
        if (req.getDepartmentId() != null && !Objects.equals(req.getDepartmentId(), previousDept.getId())) {
            Department targetDept = departmentRepository.findByIdAndOrganizationId(req.getDepartmentId(), org.getId())
                    .orElseThrow(() -> new BadRequestException("Target department not found"));
            accessService.requireCanTransferTeam(ctx, team, targetDept);
            if (!STATUS_ACTIVE.equalsIgnoreCase(targetDept.getStatus())) {
                throw new BadRequestException("Cannot move team into an archived department");
            }
            ensureLeadEligibleForDepartment(org, targetDept, team.getTeamLead(), ctx.user());
            team.setDepartment(targetDept);
            deptChanged = true;
        }

        boolean clearAssist = Boolean.TRUE.equals(req.getClearAssistantTeamLead()) && team.getAssistantTeamLead() != null;
        boolean changeAssist = req.getAssistantTeamLeadId() != null
                && (team.getAssistantTeamLead() == null || !Objects.equals(req.getAssistantTeamLeadId(), team.getAssistantTeamLead().getId()));
        if (clearAssist || changeAssist) {
            accessService.requireCanChangeTeamLead(ctx, team);
        }

        if (Boolean.TRUE.equals(req.getClearAssistantTeamLead())) {
            demoteAssistantMemberRole(teamId, team.getAssistantTeamLead());
            deactivateLeadAssignment(teamId, ASSIGN_ASSISTANT, ctx.user(), req.getReason());
            team.setAssistantTeamLead(null);
        } else if (req.getAssistantTeamLeadId() != null) {
            Employee newAssist = accessService.resolveOrProvisionEmployee(org, req.getAssistantTeamLeadId(), "Assistant Team Lead");
            requireActiveEmployee(newAssist, "Assistant Team Lead");
            if (team.getTeamLead() != null && Objects.equals(newAssist.getId(), team.getTeamLead().getId())) {
                throw new BadRequestException("Current Team Lead cannot also be Assistant Team Lead");
            }
            if (team.getAssistantTeamLead() != null && !Objects.equals(team.getAssistantTeamLead().getId(), newAssist.getId())) {
                demoteAssistantMemberRole(teamId, team.getAssistantTeamLead());
            }
            deactivateLeadAssignment(teamId, ASSIGN_ASSISTANT, ctx.user(), req.getReason());
            saveLeadAssignment(org, team, newAssist, ASSIGN_ASSISTANT, ctx.user(), req.getReason());
            ensureActiveTeamMember(org, team, newAssist, ROLE_ASSISTANT_LEAD, ctx.user());
            team.setAssistantTeamLead(newAssist);
        }

        if (Boolean.TRUE.equals(req.getClearReportingManager())) {
            team.setReportingManager(null);
        } else if (req.getReportingManagerId() != null) {
            Employee reportingEmp = accessService.resolveOrProvisionEmployee(org, req.getReportingManagerId(), "Reporting Manager");
            requireActiveEmployee(reportingEmp, "Reporting Manager");
            team.setReportingManager(reportingEmp);
        }

        team = teamRepository.save(team);

        if (deptChanged) {
            String moveSummary = "Team \"" + team.getName() + "\" moved from " + previousDept.getName()
                    + " to " + team.getDepartment().getName();
            departmentService.recordDepartmentActivity(org, previousDept, ctx.user(), "TEAM_MOVED_OUT", moveSummary, req.getReason());
            departmentService.recordDepartmentActivity(org, team.getDepartment(), ctx.user(), "TEAM_MOVED_IN", moveSummary, req.getReason());
            recordTeamActivity(org, team, ctx.user(), "TEAM_MOVED", moveSummary, req.getReason());
        } else {
            recordTeamActivity(org, team, ctx.user(), "TEAM_UPDATED",
                    "Team \"" + team.getName() + "\" details updated", req.getReason());
        }

        activityService.recordEvent(org, ctx.user(), ActivityEventType.TEAM_UPDATED,
                "TEAM", team.getId(), "Updated team " + team.getName(), "Updated team configuration");
        auditLogService.record(org, ctx.user(), ctx.role(), "TEAM_UPDATED", "TEAM", team.getId(),
                beforeState, Map.of("name", team.getName(), "department", team.getDepartment().getName(),
                        "visibility", team.getVisibility()), req.getReason());

        return getTeamDetail(teamId);
    }

    @Transactional
    public TeamDto changeTeamStatus(UUID teamId, String rawStatus, String reason) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        accessService.requireOrganizationAccountType(org, "Updating team status");
        Team team = teamRepository.findByIdAndOrganizationIdWithDetails(teamId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Team not found: " + teamId));
        accessService.requireCanArchiveTeam(ctx, team);

        if (rawStatus == null || rawStatus.isBlank()) {
            throw new BadRequestException("Status is required");
        }
        String nextStatus = rawStatus.trim().toUpperCase(Locale.ROOT);
        if (!STATUS_ACTIVE.equals(nextStatus) && !STATUS_ARCHIVED.equals(nextStatus) && !STATUS_INACTIVE.equals(nextStatus)) {
            throw new BadRequestException("Invalid team status: " + rawStatus);
        }

        String prevStatus = team.getStatus();
        if (STATUS_ARCHIVED.equals(nextStatus) || STATUS_INACTIVE.equals(nextStatus)) {
            List<ProjectStatus> activeProjStatuses = List.of(ProjectStatus.ACTIVE, ProjectStatus.ON_HOLD);
            long linkedActive = projectTeamAssignmentRepository.countByTeamIdAndProjectStatusIn(teamId, activeProjStatuses);
            long directActive = projectRepository.findByOrganizationIdWithDetails(org.getId()).stream()
                    .filter(p -> Objects.equals(p.getTeamId(), teamId) && activeProjStatuses.contains(p.getStatus()))
                    .count();
            if (linkedActive > 0 || directActive > 0) {
                throw new ConflictException(
                        "Cannot archive team while active projects depend on it. Reassign or complete active projects first.");
            }
            team.setArchivedAt(Instant.now());
            team.setArchivedBy(ctx.user());
        } else {
            team.setArchivedAt(null);
            team.setArchivedBy(null);
        }

        team.setStatus(nextStatus);
        team = teamRepository.save(team);

        String actionType = STATUS_ARCHIVED.equals(nextStatus) ? "TEAM_ARCHIVED" : "TEAM_UPDATED";
        String summary = "Team \"" + team.getName() + "\" status changed from " + prevStatus + " to " + nextStatus;
        recordTeamActivity(org, team, ctx.user(), actionType, summary, reason);
        departmentService.recordDepartmentActivity(org, team.getDepartment(), ctx.user(), actionType, summary, reason);
        activityService.recordEvent(org, ctx.user(),
                STATUS_ARCHIVED.equals(nextStatus) ? ActivityEventType.TEAM_ARCHIVED : ActivityEventType.TEAM_UPDATED,
                "TEAM", team.getId(), team.getName() + " " + nextStatus.toLowerCase(Locale.ROOT), summary);
        auditLogService.record(org, ctx.user(), ctx.role(), actionType, "TEAM", team.getId(),
                Map.of("status", prevStatus), Map.of("status", nextStatus), reason);

        return getTeamDetail(teamId);
    }

    @Transactional(readOnly = true)
    public List<TeamMemberDto> getTeamMembers(UUID teamId, String search, String status) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Team team = teamRepository.findByIdAndOrganizationId(teamId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Team not found: " + teamId));
        accessService.requireCanViewTeam(ctx, team);

        String targetStatus = (status == null || status.isBlank()) ? STATUS_ACTIVE : status.trim().toUpperCase(Locale.ROOT);
        if (!STATUS_ACTIVE.equals(targetStatus)) {
            accessService.requireCanManageTeamMembers(ctx, team);
        }
        Map<UUID, List<String>> empTeamsMap = buildEmployeeTeamsMap(org.getId());
        String q = search != null ? search.trim().toLowerCase(Locale.ROOT) : "";

        return teamMemberRepository.findByTeamIdAndStatusWithEmployee(teamId, targetStatus).stream()
                .filter(tm -> q.isEmpty()
                        || tm.getEmployee().getFullName().toLowerCase(Locale.ROOT).contains(q)
                        || tm.getEmployee().getEmail().toLowerCase(Locale.ROOT).contains(q)
                        || tm.getMemberRole().toLowerCase(Locale.ROOT).contains(q))
                .map(tm -> toTeamMemberDto(tm, empTeamsMap))
                .toList();
    }

    @Transactional
    public List<TeamMemberDto> addTeamMembers(UUID teamId, AddTeamMembersRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        accessService.requireOrganizationAccountType(org, "Adding team members");
        Team team = teamRepository.findByIdAndOrganizationIdWithDetails(teamId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Team not found: " + teamId));
        accessService.requireCanManageTeamMembers(ctx, team);

        if (!STATUS_ACTIVE.equalsIgnoreCase(team.getStatus())) {
            throw new BadRequestException("Archived teams cannot accept new members");
        }

        for (TeamMemberInputDto input : req.getMembers()) {
            Employee emp = accessService.resolveOrProvisionEmployee(org, input.getEmployeeId(), "Employee");
            requireActiveEmployee(emp, "Team member");
            String role = (input.getMemberRole() == null || input.getMemberRole().isBlank())
                    ? ROLE_MEMBER : input.getMemberRole().trim();
            if (ROLE_TEAM_LEAD.equalsIgnoreCase(role)
                    && (team.getTeamLead() == null || !Objects.equals(emp.getId(), team.getTeamLead().getId()))) {
                role = ROLE_MEMBER; // Team Lead transitions must go through PUT /lead
            } else if (ROLE_ASSISTANT_LEAD.equalsIgnoreCase(role)
                    && (team.getAssistantTeamLead() == null || !Objects.equals(emp.getId(), team.getAssistantTeamLead().getId()))) {
                role = ROLE_MEMBER;
            }
            boolean added = ensureActiveTeamMember(org, team, emp, role, ctx.user());
            if (added) {
                String summary = emp.getFullName() + " was added to team \"" + team.getName() + "\" as " + role;
                recordTeamActivity(org, team, ctx.user(), "MEMBER_ADDED", summary, null);
                activityService.recordEvent(org, ctx.user(), ActivityEventType.TEAM_MEMBER_ADDED,
                        "TEAM", team.getId(), "Added member to " + team.getName(), summary);
                auditLogService.record(org, ctx.user(), ctx.role(), "TEAM_MEMBER_ADDED", "TEAM", team.getId(),
                        null, Map.of("employeeId", emp.getId(), "employeeName", emp.getFullName(), "role", role), null);
                if (emp.getUser() != null) {
                    notificationService.recordUserNotifications(
                            org,
                            List.of(emp.getUser()),
                            ctx.user(),
                            "UPDATES",
                            "ASSIGNMENT",
                            "TEAMS",
                            "Added to team: " + team.getName(),
                            "Role: " + role,
                            summary,
                            team.getName(),
                            "TEAM",
                            team.getId(),
                            "/workspace/teams/" + team.getId());
                }
            }
        }

        return getTeamMembers(teamId, null, STATUS_ACTIVE);
    }

    @Transactional
    public TeamMemberDto updateMemberRole(UUID teamId, UUID employeeId, String memberRole) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        accessService.requireOrganizationAccountType(org, "Updating team member roles");
        Team team = teamRepository.findByIdAndOrganizationIdWithDetails(teamId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Team not found: " + teamId));
        accessService.requireCanManageTeamMembers(ctx, team);

        if (!STATUS_ACTIVE.equalsIgnoreCase(team.getStatus())) {
            throw new BadRequestException("Archived teams cannot update member roles");
        }

        TeamMember tm = teamMemberRepository.findByTeamIdAndEmployeeIdAndStatus(teamId, employeeId, STATUS_ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Active team member not found"));

        if (team.getTeamLead() != null && Objects.equals(team.getTeamLead().getId(), employeeId)) {
            throw new ConflictException("Use Change Team Lead to reassign the active Team Lead role");
        }
        if (team.getAssistantTeamLead() != null && Objects.equals(team.getAssistantTeamLead().getId(), employeeId)) {
            throw new ConflictException("Reassign Assistant Team Lead before changing their member role");
        }
        String newRole = memberRole.trim();
        if (ROLE_TEAM_LEAD.equalsIgnoreCase(newRole)) {
            throw new ConflictException("Use Change Team Lead to promote a member to Team Lead");
        }
        if (ROLE_ASSISTANT_LEAD.equalsIgnoreCase(newRole)) {
            throw new ConflictException("Use team settings to assign the Assistant Team Lead role");
        }
        String oldRole = tm.getMemberRole();
        tm.setMemberRole(newRole);
        tm = teamMemberRepository.save(tm);

        recordTeamActivity(org, team, ctx.user(), "MEMBER_ROLE_UPDATED",
                tm.getEmployee().getFullName() + " role updated from " + oldRole + " to " + newRole, null);

        return toTeamMemberDto(tm, buildEmployeeTeamsMap(org.getId()));
    }

    @Transactional
    public void removeTeamMember(UUID teamId, UUID employeeId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        accessService.requireOrganizationAccountType(org, "Removing team members");
        Team team = teamRepository.findByIdAndOrganizationIdWithDetails(teamId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Team not found: " + teamId));
        accessService.requireCanManageTeamMembers(ctx, team);

        UUID resolvedEmpId = resolveActiveTeamMemberEmployeeId(org, teamId, employeeId);
        if (team.getTeamLead() != null && Objects.equals(team.getTeamLead().getId(), resolvedEmpId)) {
            throw new ConflictException("Cannot remove active Team Lead from team. Change Team Lead first.");
        }

        TeamMember tm = teamMemberRepository.findByTeamIdAndEmployeeIdAndStatus(teamId, resolvedEmpId, STATUS_ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Active team member not found"));

        tm.setStatus(STATUS_REMOVED);
        tm.setLeftAt(Instant.now());
        tm.setRemovedBy(ctx.user());
        teamMemberRepository.save(tm);

        if (team.getAssistantTeamLead() != null && Objects.equals(team.getAssistantTeamLead().getId(), resolvedEmpId)) {
            deactivateLeadAssignment(teamId, ASSIGN_ASSISTANT, ctx.user(), "Removed from team");
            team.setAssistantTeamLead(null);
            teamRepository.save(team);
        }

        // Revoke project membership tied to this team unless the user still retains another active team or explicit grant
        if (tm.getEmployee().getUser() != null) {
            revokeTeamBoundProjectAccess(org, team, tm.getEmployee().getUser());
        }

        String summary = tm.getEmployee().getFullName() + " was removed from team \"" + team.getName() + "\"";
        recordTeamActivity(org, team, ctx.user(), "MEMBER_REMOVED", summary, null);
        activityService.recordEvent(org, ctx.user(), ActivityEventType.TEAM_MEMBER_REMOVED,
                "TEAM", team.getId(), "Removed member from " + team.getName(), summary);
        auditLogService.record(org, ctx.user(), ctx.role(), "TEAM_MEMBER_REMOVED", "TEAM", team.getId(),
                Map.of("employeeId", tm.getEmployee().getId(), "employeeName", tm.getEmployee().getFullName()), null, null);
        if (tm.getEmployee().getUser() != null) {
            notificationService.recordUserNotifications(
                    org,
                    List.of(tm.getEmployee().getUser()),
                    ctx.user(),
                    "UPDATES",
                    "UPDATE",
                    "TEAMS",
                    "Removed from team: " + team.getName(),
                    "Membership Ended",
                    summary,
                    team.getName(),
                    "TEAM",
                    team.getId(),
                    "/workspace/teams");
        }
    }

    @Transactional
    public TeamDto changeTeamLead(UUID teamId, ChangeTeamLeadRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        accessService.requireOrganizationAccountType(org, "Changing team lead");
        Team team = teamRepository.findByIdAndOrganizationIdWithDetails(teamId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Team not found: " + teamId));
        accessService.requireCanChangeTeamLead(ctx, team);

        if (!STATUS_ACTIVE.equalsIgnoreCase(team.getStatus())) {
            throw new BadRequestException("Archived teams cannot change Team Lead");
        }

        Employee oldLead = team.getTeamLead();
        Employee newLead = accessService.resolveOrProvisionEmployee(org, req.getNewLeadEmployeeId(), "New Team Lead");
        requireActiveEmployee(newLead, "Team Lead");
        ensureLeadEligibleForDepartment(org, team.getDepartment(), newLead, ctx.user());

        if (oldLead == null || !Objects.equals(oldLead.getId(), newLead.getId())) {
            // Demote previous active lead's TeamMember role cleanly to Member
            if (oldLead != null) {
                teamMemberRepository.findByTeamIdAndEmployeeIdAndStatus(teamId, oldLead.getId(), STATUS_ACTIVE)
                        .ifPresent(prevTm -> {
                            prevTm.setMemberRole(ROLE_MEMBER);
                            teamMemberRepository.save(prevTm);
                        });
            }

            deactivateLeadAssignment(teamId, ASSIGN_TEAM_LEAD, ctx.user(), req.getReason());
            saveLeadAssignment(org, team, newLead, ASSIGN_TEAM_LEAD, ctx.user(),
                    req.getReason() != null ? req.getReason() : "Team Lead reassigned");
            ensureActiveTeamMember(org, team, newLead, ROLE_TEAM_LEAD, ctx.user());
            team.setTeamLead(newLead);

            if (team.getAssistantTeamLead() != null && Objects.equals(team.getAssistantTeamLead().getId(), newLead.getId())) {
                deactivateLeadAssignment(teamId, ASSIGN_ASSISTANT, ctx.user(), "Promoted to Team Lead");
                team.setAssistantTeamLead(null);
            }
        }

        if (Boolean.TRUE.equals(req.getClearAssistantTeamLead())) {
            demoteAssistantMemberRole(teamId, team.getAssistantTeamLead());
            deactivateLeadAssignment(teamId, ASSIGN_ASSISTANT, ctx.user(), req.getReason());
            team.setAssistantTeamLead(null);
        } else if (req.getAssistantTeamLeadId() != null) {
            Employee newAssist = accessService.resolveOrProvisionEmployee(org, req.getAssistantTeamLeadId(), "Assistant Team Lead");
            requireActiveEmployee(newAssist, "Assistant Team Lead");
            if (!Objects.equals(newAssist.getId(), newLead.getId())) {
                if (team.getAssistantTeamLead() != null && !Objects.equals(team.getAssistantTeamLead().getId(), newAssist.getId())) {
                    demoteAssistantMemberRole(teamId, team.getAssistantTeamLead());
                }
                deactivateLeadAssignment(teamId, ASSIGN_ASSISTANT, ctx.user(), req.getReason());
                saveLeadAssignment(org, team, newAssist, ASSIGN_ASSISTANT, ctx.user(), req.getReason());
                ensureActiveTeamMember(org, team, newAssist, ROLE_ASSISTANT_LEAD, ctx.user());
                team.setAssistantTeamLead(newAssist);
            }
        }

        teamRepository.save(team);

        if (oldLead == null || !Objects.equals(oldLead.getId(), newLead.getId())) {
            String summary = oldLead != null
                    ? "Team Lead changed from " + oldLead.getFullName() + " to " + newLead.getFullName()
                    : "Team Lead assigned to " + newLead.getFullName();
            recordTeamActivity(org, team, ctx.user(), "TEAM_LEAD_CHANGED", summary, req.getReason());
            departmentService.recordDepartmentActivity(org, team.getDepartment(), ctx.user(), "TEAM_LEAD_CHANGED",
                    team.getName() + ": " + summary, req.getReason());
            activityService.recordEvent(org, ctx.user(), ActivityEventType.TEAM_LEAD_CHANGED,
                    "TEAM", team.getId(), "Team Lead changed on " + team.getName(), summary);
            auditLogService.record(org, ctx.user(), ctx.role(), "TEAM_LEAD_CHANGED", "TEAM", team.getId(),
                    oldLead != null ? Map.of("teamLeadId", oldLead.getId(), "teamLeadName", oldLead.getFullName()) : null,
                    Map.of("teamLeadId", newLead.getId(), "teamLeadName", newLead.getFullName()), req.getReason());
            List<User> leadTargets = new ArrayList<>();
            if (newLead.getUser() != null) leadTargets.add(newLead.getUser());
            if (oldLead != null && oldLead.getUser() != null) leadTargets.add(oldLead.getUser());
            notificationService.recordUserNotifications(
                    org,
                    leadTargets,
                    ctx.user(),
                    "UPDATES",
                    "ASSIGNMENT",
                    "TEAMS",
                    "Team Lead changed on " + team.getName(),
                    oldLead.getFullName() + " -> " + newLead.getFullName(),
                    summary,
                    team.getName(),
                    "TEAM",
                    team.getId(),
                    "/workspace/teams/" + team.getId());
        }

        return getTeamDetail(teamId);
    }

    @Transactional(readOnly = true)
    public TeamDepartmentTransferPreviewDto previewTeamDepartmentTransfer(UUID teamId, UUID targetDeptId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Team team = teamRepository.findByIdAndOrganizationIdWithDetails(teamId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Team not found: " + teamId));
        Department targetDept = departmentRepository.findByIdAndOrganizationId(targetDeptId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Target department not found: " + targetDeptId));
        accessService.requireCanTransferTeam(ctx, team, targetDept);

        List<TeamMember> activeMembers = teamMemberRepository.findByTeamIdWithEmployee(teamId);
        Employee lead = team.getTeamLead();
        boolean leadEligibleInTarget = lead != null && isEmployeeInDepartment(org.getId(), lead, targetDept.getId());

        int inTarget = 0;
        List<TeamDepartmentTransferPreviewDto.MemberRef> crossDept = new ArrayList<>();
        for (TeamMember tm : activeMembers) {
            Employee e = tm.getEmployee();
            if (isEmployeeInDepartment(org.getId(), e, targetDept.getId())) {
                inTarget++;
            } else {
                crossDept.add(TeamDepartmentTransferPreviewDto.MemberRef.builder()
                        .employeeId(e.getId())
                        .name(e.getFullName())
                        .memberRole(tm.getMemberRole())
                        .departmentName(e.getDepartment() != null ? e.getDepartment().getName() : e.getDepartmentName())
                        .build());
            }
        }

        List<String> affectedProjects = getTeamProjects(teamId).stream()
                .map(DepartmentProjectDto::getName)
                .toList();

        List<TeamDepartmentTransferPreviewDto.CandidateLead> eligibleTargetLeads = employeeRepository
                .findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(org.getId())
                .stream()
                .filter(e -> STATUS_ACTIVE.equalsIgnoreCase(e.getStatus())
                        && isEmployeeInDepartment(org.getId(), e, targetDept.getId())
                        && accessService.canViewEmployee(ctx, e))
                .map(e -> TeamDepartmentTransferPreviewDto.CandidateLead.builder()
                        .employeeId(e.getId())
                        .name(e.getFullName())
                        .jobTitle(e.getJobTitle())
                        .build())
                .toList();

        boolean targetActive = STATUS_ACTIVE.equalsIgnoreCase(targetDept.getStatus());
        String blocking = !targetActive ? "Target department is archived and cannot receive teams." : null;

        return TeamDepartmentTransferPreviewDto.builder()
                .teamId(team.getId())
                .teamName(team.getName())
                .currentDepartmentId(team.getDepartment() != null ? team.getDepartment().getId() : null)
                .currentDepartmentName(team.getDepartment() != null ? team.getDepartment().getName() : "--")
                .targetDepartmentId(targetDept.getId())
                .targetDepartmentName(targetDept.getName())
                .teamLeadId(lead != null ? lead.getId() : null)
                .teamLeadName(lead != null ? lead.getFullName() : "Unassigned")
                .leadEligibleInTarget(leadEligibleInTarget)
                .totalActiveMembers(activeMembers.size())
                .membersInTargetCount(inTarget)
                .crossDepartmentMembers(crossDept)
                .affectedProjects(affectedProjects)
                .eligibleTargetLeads(eligibleTargetLeads)
                .canTransfer(targetActive)
                .requiresLeadDecision(!leadEligibleInTarget)
                .blockingReason(blocking)
                .build();
    }

    @Transactional
    public TeamDto transferTeamDepartment(UUID teamId, TransferTeamDepartmentRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        accessService.requireOrganizationAccountType(org, "Transferring teams");
        Team team = teamRepository.findByIdAndOrganizationIdWithDetails(teamId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Team not found: " + teamId));
        Department oldDept = team.getDepartment();
        Department targetDept = departmentRepository.findByIdAndOrganizationId(req.getTargetDepartmentId(), org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Target department not found: " + req.getTargetDepartmentId()));
        accessService.requireCanTransferTeam(ctx, team, targetDept);

        if (!STATUS_ACTIVE.equalsIgnoreCase(targetDept.getStatus())) {
            throw new BadRequestException("Cannot move team into an archived department");
        }
        if (oldDept != null && Objects.equals(oldDept.getId(), targetDept.getId())) {
            throw new BadRequestException("Team already belongs to " + targetDept.getName());
        }

        Employee oldLead = team.getTeamLead();
        Employee newLead = oldLead;
        boolean crossApproved = Boolean.TRUE.equals(req.getApproveCrossDepartmentLead());

        if (req.getNewLeadEmployeeId() != null && !Objects.equals(req.getNewLeadEmployeeId(), oldLead.getId())) {
            newLead = accessService.resolveOrProvisionEmployee(org, req.getNewLeadEmployeeId(), "New Team Lead");
            ensureLeadEligibleForDepartment(org, targetDept, newLead, ctx.user());

            teamMemberRepository.findByTeamIdAndEmployeeIdAndStatus(teamId, oldLead.getId(), STATUS_ACTIVE)
                    .ifPresent(prevTm -> {
                        prevTm.setMemberRole(ROLE_MEMBER);
                        teamMemberRepository.save(prevTm);
                    });
            deactivateLeadAssignment(teamId, ASSIGN_TEAM_LEAD, ctx.user(), req.getReason());
            saveLeadAssignment(org, team, newLead, ASSIGN_TEAM_LEAD, ctx.user(),
                    req.getReason() != null ? req.getReason() : "Reassigned during team department transfer");
            ensureActiveTeamMember(org, team, newLead, ROLE_TEAM_LEAD, ctx.user());
            team.setTeamLead(newLead);
        } else {
            boolean leadEligible = isEmployeeInDepartment(org.getId(), oldLead, targetDept.getId());
            if (!leadEligible && !crossApproved) {
                throw new ConflictException("Current Team Lead \"" + oldLead.getFullName()
                        + "\" does not belong to " + targetDept.getName()
                        + ". Assign a new Team Lead or explicitly approve cross-department leadership.");
            }
        }

        team.setDepartment(targetDept);
        team = teamRepository.save(team);

        // Keep project.departmentId synchronized for all projects primarily allocated to this team
        for (Project p : projectRepository.findByOrganizationIdWithDetails(org.getId())) {
            boolean primaryMatch = Objects.equals(p.getTeamId(), teamId);
            if (!primaryMatch) {
                primaryMatch = projectTeamAssignmentRepository.findByProjectIdWithTeam(p.getId()).stream()
                        .anyMatch(pta -> pta.isPrimary() && pta.getTeam() != null && Objects.equals(pta.getTeam().getId(), teamId));
            }
            if (primaryMatch) {
                p.setDepartmentId(targetDept.getId());
                projectRepository.save(p);
            }
        }

        TeamTransfer transferRow = TeamTransfer.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .team(team)
                .fromDepartment(oldDept)
                .toDepartment(targetDept)
                .previousLead(oldLead)
                .newLead(newLead)
                .crossDeptLeadApproved(crossApproved)
                .reason(req.getReason())
                .transferredBy(ctx.user())
                .build();
        teamTransferRepository.save(transferRow);

        String oldDeptName = oldDept != null ? oldDept.getName() : "Previous Department";
        String summary = "Team \"" + team.getName() + "\" transferred from " + oldDeptName + " to " + targetDept.getName();
        if (oldDept != null) {
            departmentService.recordDepartmentActivity(org, oldDept, ctx.user(), "TEAM_MOVED_OUT", summary, req.getReason());
        }
        departmentService.recordDepartmentActivity(org, targetDept, ctx.user(), "TEAM_MOVED_IN", summary, req.getReason());
        recordTeamActivity(org, team, ctx.user(), "TEAM_DEPARTMENT_TRANSFERRED", summary, req.getReason());
        activityService.recordEvent(org, ctx.user(), ActivityEventType.TEAM_DEPARTMENT_TRANSFERRED,
                "TEAM", team.getId(), team.getName() + " transferred to " + targetDept.getName(), summary);
        auditLogService.record(org, ctx.user(), ctx.role(), "TEAM_DEPARTMENT_TRANSFERRED", "TEAM", team.getId(),
                Map.of("departmentName", oldDeptName, "leadId", oldLead.getId()),
                Map.of("departmentName", targetDept.getName(), "leadId", newLead.getId(), "crossDeptLeadApproved", crossApproved),
                req.getReason());
        List<User> transferTargets = new ArrayList<>();
        if (team.getTeamLead() != null && team.getTeamLead().getUser() != null) {
            transferTargets.add(team.getTeamLead().getUser());
        }
        if (targetDept.getHeadEmployee() != null && targetDept.getHeadEmployee().getUser() != null) {
            transferTargets.add(targetDept.getHeadEmployee().getUser());
        }
        notificationService.recordUserNotifications(
                org,
                transferTargets,
                ctx.user(),
                "UPDATES",
                "ASSIGNMENT",
                "TEAMS",
                "Team \"" + team.getName() + "\" transferred to " + targetDept.getName(),
                "From " + oldDeptName,
                summary,
                team.getName(),
                "TEAM",
                team.getId(),
                "/workspace/teams/" + team.getId());

        return getTeamDetail(teamId);
    }

    private boolean isEmployeeInDepartment(UUID orgId, Employee emp, UUID departmentId) {
        if (emp == null || departmentId == null) {
            return false;
        }
        if (emp.getDepartment() != null && Objects.equals(emp.getDepartment().getId(), departmentId)) {
            return true;
        }
        return departmentMemberRepository.existsByDepartmentIdAndEmployeeIdAndMembershipStatus(
                departmentId, emp.getId(), STATUS_ACTIVE);
    }

    @Transactional
    public List<String> updateTeamPermissions(UUID teamId, UpdateTeamPermissionsRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        accessService.requireOrganizationAccountType(org, "Updating team permissions");
        Team team = teamRepository.findByIdAndOrganizationIdWithDetails(teamId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Team not found: " + teamId));
        accessService.requireCanEditTeamPermissions(ctx, team);

        Map<String, TeamPermission> existing = new HashMap<>();
        teamPermissionRepository.findByTeamId(teamId).forEach(tp -> existing.put(tp.getPermissionKey(), tp));

        if (req.getPermissions() != null) {
            for (Map.Entry<String, Boolean> entry : req.getPermissions().entrySet()) {
                String key = entry.getKey().trim().toUpperCase(Locale.ROOT);
                TeamPermission perm = existing.getOrDefault(key, TeamPermission.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .team(team)
                        .permissionKey(key)
                        .build());
                perm.setPermissionValue(Boolean.TRUE.equals(entry.getValue()) ? "ENABLED" : "DISABLED");
                teamPermissionRepository.save(perm);
            }
        }

        recordTeamActivity(org, team, ctx.user(), "TEAM_PERMISSIONS_UPDATED",
                "Team permission settings updated", null);
        auditLogService.record(org, ctx.user(), ctx.role(), "TEAM_PERMISSIONS_UPDATED", "TEAM", team.getId(),
                null, req.getPermissions(), null);

        return teamPermissionRepository.findByTeamId(teamId).stream()
                .filter(p -> !"DISABLED".equalsIgnoreCase(p.getPermissionValue()))
                .map(TeamPermission::getPermissionKey)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DepartmentProjectDto> getTeamProjects(UUID teamId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Team team = teamRepository.findByIdAndOrganizationIdWithDetails(teamId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Team not found: " + teamId));
        accessService.requireCanViewTeam(ctx, team);

        Map<UUID, DepartmentProjectDto> seen = new LinkedHashMap<>();
        for (ProjectTeamAssignment pta : projectTeamAssignmentRepository
                .findByOrganizationIdAndTeamIdWithDetails(org.getId(), teamId)) {
            Project p = pta.getProject();
            if (accessService.canViewProject(ctx, p)) {
                seen.put(p.getId(), toProjectDto(p, team));
            }
        }
        for (Project p : projectRepository.findByOrganizationIdWithDetails(org.getId())) {
            if (!seen.containsKey(p.getId()) && Objects.equals(p.getTeamId(), teamId) && accessService.canViewProject(ctx, p)) {
                seen.put(p.getId(), toProjectDto(p, team));
            }
        }
        return new ArrayList<>(seen.values());
    }

    @Transactional(readOnly = true)
    public List<TeamTaskDto> getTeamTasks(UUID teamId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Team team = teamRepository.findByIdAndOrganizationIdWithDetails(teamId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Team not found: " + teamId));
        accessService.requireCanViewTeam(ctx, team);

        return loadAuthorizedTeamTasks(ctx, team).stream()
                .map(t -> TeamTaskDto.builder()
                        .id(t.getId())
                        .taskCode(t.getTaskCode())
                        .title(t.getTitle())
                        .status(t.getStatus() != null ? t.getStatus().name() : null)
                        .priority(t.getPriority() != null ? t.getPriority().name() : null)
                        .projectId(t.getProject() != null ? t.getProject().getId() : null)
                        .projectName(t.getProject() != null ? t.getProject().getName() : "General")
                        .assigneeName(t.getAssignee() != null ? t.getAssignee().getFullName() : "Unassigned")
                        .assigneeInitials(t.getAssignee() != null ? OrganizationAccessService.computeInitials(t.getAssignee().getFullName()) : "--")
                        .dueDate(t.getDueDate())
                        .blocked(t.isBlocked())
                        .build())
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CalendarEventDto> getTeamCalendar(UUID teamId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Team team = teamRepository.findByIdAndOrganizationIdWithDetails(teamId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Team not found: " + teamId));
        accessService.requireCanViewTeam(ctx, team);

        Set<String> teamProjectNames = new HashSet<>();
        for (ProjectTeamAssignment pta : projectTeamAssignmentRepository
                .findByOrganizationIdAndTeamIdWithDetails(org.getId(), teamId)) {
            Project p = pta.getProject();
            if (p != null && p.getName() != null && accessService.canViewProject(ctx, p)) {
                teamProjectNames.add(p.getName().trim().toLowerCase(Locale.ROOT));
            }
        }
        for (Project p : projectRepository.findByOrganizationIdWithDetails(org.getId())) {
            if (Objects.equals(p.getTeamId(), teamId) && p.getName() != null && accessService.canViewProject(ctx, p)) {
                teamProjectNames.add(p.getName().trim().toLowerCase(Locale.ROOT));
            }
        }

        Set<UUID> memberUserIds = new HashSet<>();
        List<String> memberTokens = new ArrayList<>();
        for (TeamMember tm : teamMemberRepository.findByTeamIdWithEmployee(teamId)) {
            Employee e = tm.getEmployee();
            if (e != null) {
                if (e.getUser() != null) {
                    memberUserIds.add(e.getUser().getId());
                }
                if (e.getEmail() != null && !e.getEmail().isBlank()) {
                    memberTokens.add(e.getEmail().trim().toLowerCase(Locale.ROOT));
                }
                if (e.getFullName() != null && !e.getFullName().isBlank()) {
                    memberTokens.add(e.getFullName().trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        String teamNameLower = team.getName() != null ? team.getName().trim().toLowerCase(Locale.ROOT) : "";

        return calendarEventRepository.findByOrganizationIdOrderByEventDateAscStartTimeAsc(org.getId()).stream()
                .filter(ev -> accessService.canViewCalendarEvent(ctx, ev))
                .filter(ev -> !"personal".equalsIgnoreCase(ev.getCategory()))
                .filter(ev -> {
                    if (ev.getProject() != null && teamProjectNames.contains(ev.getProject().trim().toLowerCase(Locale.ROOT))) {
                        return true;
                    }
                    if (ev.getUser() != null && memberUserIds.contains(ev.getUser().getId())) {
                        return true;
                    }
                    if (!teamNameLower.isEmpty()) {
                        String title = ev.getTitle() != null ? ev.getTitle().toLowerCase(Locale.ROOT) : "";
                        String sub = ev.getSubtitle() != null ? ev.getSubtitle().toLowerCase(Locale.ROOT) : "";
                        if (title.contains(teamNameLower) || sub.contains(teamNameLower)) {
                            return true;
                        }
                    }
                    if (ev.getAttendees() != null && !ev.getAttendees().isBlank()) {
                        String attLower = ev.getAttendees().toLowerCase(Locale.ROOT);
                        for (String tok : memberTokens) {
                            if (attLower.contains(tok)) {
                                return true;
                            }
                        }
                    }
                    return false;
                })
                .map(calendarService::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public TeamReportsDto getTeamReports(UUID teamId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Team team = teamRepository.findByIdAndOrganizationIdWithDetails(teamId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Team not found: " + teamId));
        accessService.requireCanViewTeamReports(ctx, team);

        List<TeamMember> activeMembers = teamMemberRepository.findByTeamIdWithEmployee(teamId);
        List<DepartmentProjectDto> teamProjects = getTeamProjects(teamId);
        List<Task> tasks = loadAuthorizedTeamTasks(ctx, team);
        LocalDate today = LocalDate.now();

        int completed = 0;
        int inProgress = 0;
        int blocked = 0;
        int overdue = 0;
        Map<String, int[]> priorityCounts = new LinkedHashMap<>();
        Map<UUID, List<Task>> tasksByAssigneeUser = new HashMap<>();

        for (Task t : tasks) {
            TaskStatus st = t.getStatus();
            boolean isDone = st == TaskStatus.COMPLETED;
            boolean isOpen = st != null && st.isOpen();
            boolean isOverdue = isOpen && t.getDueDate() != null && t.getDueDate().isBefore(today);

            if (isDone) completed++;
            if (st == TaskStatus.IN_PROGRESS || st == TaskStatus.IN_REVIEW) inProgress++;
            if (t.isBlocked() || st == TaskStatus.BLOCKED) blocked++;
            if (isOverdue) overdue++;

            String prio = t.getPriority() != null ? t.getPriority().name() : "MEDIUM";
            int[] pc = priorityCounts.computeIfAbsent(prio, k -> new int[2]);
            pc[0]++;
            if (isOpen) pc[1]++;

            if (t.getAssignee() != null) {
                tasksByAssigneeUser.computeIfAbsent(t.getAssignee().getId(), k -> new ArrayList<>()).add(t);
            }
        }

        List<TeamReportsDto.MemberWorkloadItem> workload = new ArrayList<>();
        for (TeamMember tm : activeMembers) {
            Employee emp = tm.getEmployee();
            if (emp == null || !STATUS_ACTIVE.equalsIgnoreCase(emp.getStatus())) {
                continue;
            }
            UUID uid = emp.getUser() != null ? emp.getUser().getId() : null;
            List<Task> assigned = uid != null ? tasksByAssigneeUser.getOrDefault(uid, List.of()) : List.of();
            int empOpen = (int) assigned.stream().filter(tk -> tk.getStatus() != null && tk.getStatus().isOpen()).count();
            int empDone = (int) assigned.stream().filter(tk -> tk.getStatus() == TaskStatus.COMPLETED).count();
            int empOver = (int) assigned.stream().filter(tk -> tk.getStatus() != null && tk.getStatus().isOpen()
                    && tk.getDueDate() != null && tk.getDueDate().isBefore(today)).count();
            workload.add(TeamReportsDto.MemberWorkloadItem.builder()
                    .employeeId(emp.getId())
                    .userId(uid)
                    .fullName(emp.getFullName())
                    .memberRole(tm.getMemberRole())
                    .assignedTasks(assigned.size())
                    .openTasks(empOpen)
                    .completedTasks(empDone)
                    .overdueTasks(empOver)
                    .build());
        }

        List<TeamReportsDto.TaskPriorityBreakdown> priorities = priorityCounts.entrySet().stream()
                .map(e -> TeamReportsDto.TaskPriorityBreakdown.builder()
                        .priority(e.getKey())
                        .total(e.getValue()[0])
                        .open(e.getValue()[1])
                        .build())
                .toList();

        List<TeamReportsDto.DeadlineTaskItem> deadlines = tasks.stream()
                .filter(tk -> tk.getStatus() != null && tk.getStatus().isOpen())
                .sorted(Comparator
                        .comparing((Task tk) -> tk.getDueDate() == null)
                        .thenComparing(Task::getDueDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .limit(20)
                .map(tk -> TeamReportsDto.DeadlineTaskItem.builder()
                        .id(tk.getId())
                        .taskKey(tk.getTaskCode())
                        .title(tk.getTitle())
                        .status(tk.getStatus() != null ? tk.getStatus().name() : null)
                        .priority(tk.getPriority() != null ? tk.getPriority().name() : null)
                        .assigneeName(tk.getAssignee() != null ? tk.getAssignee().getFullName() : "Unassigned")
                        .projectName(tk.getProject() != null ? tk.getProject().getName() : "General")
                        .dueDate(tk.getDueDate())
                        .overdue(tk.getDueDate() != null && tk.getDueDate().isBefore(today))
                        .build())
                .toList();

        double rate = tasks.isEmpty() ? 0.0 : Math.round((completed * 1000.0) / tasks.size()) / 10.0;

        return TeamReportsDto.builder()
                .teamId(team.getId())
                .teamName(team.getName())
                .activeMembers(workload.size())
                .totalProjects(teamProjects.size())
                .totalTasks(tasks.size())
                .completedTasks(completed)
                .inProgressTasks(inProgress)
                .blockedTasks(blocked)
                .overdueTasks(overdue)
                .completionRatePercent(rate)
                .memberWorkload(workload)
                .priorityBreakdown(priorities)
                .upcomingAndOverdueTasks(deadlines)
                .build();
    }

    @Transactional(readOnly = true)
    public Page<TeamActivityDto> getTeamActivity(UUID teamId, int page, int size) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Team team = teamRepository.findByIdAndOrganizationId(teamId, ctx.organization().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Team not found: " + teamId));
        accessService.requireCanViewTeam(ctx, team);

        return teamActivityRepository
                .findByTeamIdAndOrganizationIdOrderByCreatedAtDesc(
                        teamId, ctx.organization().getId(), PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size))))
                .map(this::toActivityDto);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private void ensureLeadEligibleForDepartment(
            Organization org, Department dept, Employee lead, User actorUser) {
        if (!STATUS_ACTIVE.equalsIgnoreCase(lead.getStatus())) {
            throw new BadRequestException("Selected Team Lead must be an active employee");
        }
        Optional<DepartmentMember> existingPrimary = departmentMemberRepository
                .findFirstByOrganizationIdAndEmployeeIdAndMembershipStatusAndPrimaryTrue(
                        org.getId(), lead.getId(), STATUS_ACTIVE);
        if (existingPrimary.isEmpty() && lead.getDepartment() == null) {
            // Unassigned primary department -> auto-enroll into selected department
            departmentService.enrollMemberInternal(org, dept, lead, "Member", null, actorUser, true, List.of());
        } else if (existingPrimary.isPresent() && !Objects.equals(existingPrimary.get().getDepartment().getId(), dept.getId())) {
            // Cross-department lead -> enroll as secondary department member if not already present
            departmentService.enrollMemberInternal(org, dept, lead, "Member", null, actorUser, false, List.of());
        }
    }

    private boolean ensureActiveTeamMember(
            Organization org, Team team, Employee emp, String role, User actorUser) {
        Optional<TeamMember> activeOpt = teamMemberRepository.findByTeamIdAndEmployeeIdAndStatus(
                team.getId(), emp.getId(), STATUS_ACTIVE);
        if (activeOpt.isPresent()) {
            TeamMember existing = activeOpt.get();
            if (ROLE_TEAM_LEAD.equalsIgnoreCase(role) || ROLE_ASSISTANT_LEAD.equalsIgnoreCase(role)) {
                existing.setMemberRole(role);
                teamMemberRepository.save(existing);
            }
            return false;
        }
        TeamMember newMember = TeamMember.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .team(team)
                .employee(emp)
                .memberRole(role)
                .status(STATUS_ACTIVE)
                .joinedDate(LocalDate.now())
                .addedBy(actorUser)
                .build();
        teamMemberRepository.save(newMember);
        return true;
    }

    private void saveLeadAssignment(
            Organization org, Team team, Employee emp, String roleType, User actorUser, String reason) {
        teamLeadAssignmentRepository.save(TeamLeadAssignment.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .team(team)
                .leadEmployee(emp)
                .roleType(roleType)
                .active(true)
                .assignedBy(actorUser)
                .changeReason(reason)
                .build());
    }

    private void deactivateLeadAssignment(UUID teamId, String roleType, User actorUser, String reason) {
        teamLeadAssignmentRepository.findByTeamIdAndRoleTypeAndActiveTrue(teamId, roleType)
                .ifPresent(existing -> {
                    existing.setActive(false);
                    existing.setEndedAt(Instant.now());
                    existing.setEndedBy(actorUser);
                    if (reason != null && !reason.isBlank()) {
                        existing.setChangeReason(reason);
                    }
                    teamLeadAssignmentRepository.save(existing);
                });
    }

    public void recordTeamActivity(
            Organization org, Team team, User actorUser, String actionType, String summary, String metadata) {
        teamActivityRepository.save(TeamActivity.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .team(team)
                .actorUser(actorUser)
                .actorName(actorUser != null ? actorUser.getFullName() : "System")
                .actionType(actionType)
                .summary(summary)
                .metadataJson(metadata)
                .build());
    }

    private String generateTeamCode(UUID orgId, String teamName) {
        String clean = teamName.replaceAll("[^a-zA-Z0-9]", "").toUpperCase(Locale.ROOT);
        String prefix = clean.length() >= 4 ? clean.substring(0, 4) : (clean + "TEAM").substring(0, 4);
        long count = teamRepository.countByOrganizationId(orgId) + 1;
        return "TEAM-" + prefix + "-" + String.format(Locale.ROOT, "%02d", count);
    }

    private String normalizeVisibility(String raw) {
        if (raw == null || raw.isBlank()) {
            return VIS_ORG_WIDE;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT).replace(" ", "_").replace("-", "_");
        if (!VIS_ORG_WIDE.equals(normalized) && !VIS_RESTRICTED.equals(normalized)) {
            throw new BadRequestException("Invalid visibility option: " + raw);
        }
        return normalized;
    }

    private String trimOrNull(String val) {
        return val != null && !val.isBlank() ? val.trim() : null;
    }

    private boolean matchesTeamSearch(Team t, String search) {
        if (search == null || search.isBlank()) return true;
        String q = search.trim().toLowerCase(Locale.ROOT);
        return (t.getName() != null && t.getName().toLowerCase(Locale.ROOT).contains(q))
                || (t.getCode() != null && t.getCode().toLowerCase(Locale.ROOT).contains(q))
                || (t.getDepartment() != null && t.getDepartment().getName().toLowerCase(Locale.ROOT).contains(q))
                || (t.getTeamLead() != null && t.getTeamLead().getFullName().toLowerCase(Locale.ROOT).contains(q));
    }

    private Map<UUID, List<String>> buildEmployeeTeamsMap(UUID orgId) {
        Map<UUID, List<String>> map = new HashMap<>();
        for (TeamMember tm : teamMemberRepository.findAllActiveByOrganizationId(orgId)) {
            map.computeIfAbsent(tm.getEmployee().getId(), k -> new ArrayList<>())
                    .add(tm.getTeam().getName());
        }
        return map;
    }

    private List<Task> loadAuthorizedTeamTasks(AccessContext ctx, Team team) {
        UUID orgId = ctx.organization().getId();
        UUID teamId = team.getId();
        Set<UUID> teamProjectIds = new HashSet<>();
        for (ProjectTeamAssignment pta : projectTeamAssignmentRepository
                .findByOrganizationIdAndTeamIdWithDetails(orgId, teamId)) {
            if (accessService.canViewProject(ctx, pta.getProject())) {
                teamProjectIds.add(pta.getProject().getId());
            }
        }
        for (Project p : projectRepository.findByOrganizationIdWithDetails(orgId)) {
            if (Objects.equals(p.getTeamId(), teamId) && accessService.canViewProject(ctx, p)) {
                teamProjectIds.add(p.getId());
            }
        }

        Set<UUID> memberUserIds = new HashSet<>();
        for (TeamMember tm : teamMemberRepository.findByTeamIdWithEmployee(teamId)) {
            if (tm.getEmployee() != null && tm.getEmployee().getUser() != null) {
                memberUserIds.add(tm.getEmployee().getUser().getId());
            }
        }

        return taskRepository.findByOrganizationId(orgId).stream()
                .filter(task -> {
                    boolean matchesProj = task.getProject() != null && teamProjectIds.contains(task.getProject().getId());
                    boolean matchesUnassignedProjAssignee = task.getProject() == null
                            && task.getAssignee() != null && memberUserIds.contains(task.getAssignee().getId());
                    boolean matchesTaskGrant = task.getProject() != null && accessService.hasTaskAccessGrant(ctx, task);
                    return (matchesProj || matchesUnassignedProjAssignee || matchesTaskGrant)
                            && accessService.canViewTask(ctx, task);
                })
                .toList();
    }

    private void revokeTeamBoundProjectAccess(Organization org, Team team, User removedUser) {
        UUID orgId = org.getId();
        UUID userId = removedUser.getId();
        Set<UUID> remainingActiveTeamIds = new HashSet<>();
        employeeRepository.findByOrganizationIdAndUserId(orgId, userId).ifPresent(emp -> {
            for (TeamMember other : teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(orgId, emp.getId())) {
                if (other.getTeam() != null && !Objects.equals(other.getTeam().getId(), team.getId())) {
                    remainingActiveTeamIds.add(other.getTeam().getId());
                }
            }
        });

        Set<UUID> teamProjectIds = new HashSet<>();
        for (ProjectTeamAssignment pta : projectTeamAssignmentRepository.findByOrganizationIdAndTeamIdWithDetails(orgId, team.getId())) {
            if (pta.getProject() != null) {
                teamProjectIds.add(pta.getProject().getId());
            }
        }
        for (Project p : projectRepository.findByOrganizationIdWithDetails(orgId)) {
            if (Objects.equals(p.getTeamId(), team.getId())) {
                teamProjectIds.add(p.getId());
            }
        }

        for (UUID projId : teamProjectIds) {
            boolean stillInAnotherAssignedTeam = projectTeamAssignmentRepository.findByProjectIdWithTeam(projId).stream()
                    .anyMatch(pta -> pta.getTeam() != null && remainingActiveTeamIds.contains(pta.getTeam().getId()));
            if (stillInAnotherAssignedTeam) {
                continue;
            }
            for (ProjectMember pm : projectMemberRepository.findByOrganizationIdAndProjectIdAndStatus(orgId, projId, STATUS_ACTIVE)) {
                if (pm.getUser() != null && Objects.equals(pm.getUser().getId(), userId)
                        && !"EXPLICIT_GRANT".equalsIgnoreCase(pm.getSourceType())) {
                    pm.setStatus("REVOKED");
                    pm.setRevokedAt(Instant.now());
                    projectMemberRepository.save(pm);
                }
            }
            projectRepository.findByOrganizationIdAndId(orgId, projId).ifPresent(proj -> {
                if (proj.getTeamLead() != null && Objects.equals(proj.getTeamLead().getId(), userId)) {
                    User fallbackLead = (team.getTeamLead() != null && team.getTeamLead().getUser() != null)
                            ? team.getTeamLead().getUser()
                            : null;
                    proj.setTeamLead(fallbackLead);
                    if (proj.getOwner() != null && Objects.equals(proj.getOwner().getId(), userId)) {
                        proj.setOwner(fallbackLead);
                    }
                    projectRepository.save(proj);
                }
            });
        }
    }

    private UUID resolveActiveTeamMemberEmployeeId(Organization org, UUID teamId, UUID employeeOrUserId) {
        if (employeeOrUserId == null) {
            throw new BadRequestException("Member identifier is required");
        }
        if (teamMemberRepository.findByTeamIdAndEmployeeIdAndStatus(teamId, employeeOrUserId, STATUS_ACTIVE).isPresent()) {
            return employeeOrUserId;
        }
        Optional<Employee> byUser = employeeRepository.findByOrganizationIdAndUserId(org.getId(), employeeOrUserId);
        if (byUser.isPresent()) {
            return byUser.get().getId();
        }
        return teamMemberRepository.findById(employeeOrUserId)
                .filter(tm -> tm.getTeam() != null && Objects.equals(tm.getTeam().getId(), teamId) && tm.getEmployee() != null)
                .map(tm -> tm.getEmployee().getId())
                .orElse(employeeOrUserId);
    }

    private List<Team> loadAuthorizedTeams(AccessContext ctx) {
        UUID orgId = ctx.organization().getId();
        List<Team> candidates;
        if (ctx.role() == MembershipRole.MEMBER) {
            UUID empId = ctx.employee() != null ? ctx.employee().getId() : null;
            UUID userId = ctx.user() != null ? ctx.user().getId() : null;
            candidates = teamRepository.findScopedTeamsForUser(orgId, empId, userId);
        } else {
            candidates = teamRepository.findByOrganizationIdWithDetails(orgId);
        }
        return candidates.stream()
                .filter(t -> accessService.canViewTeam(ctx, t))
                .toList();
    }

    private record TeamMetricsSnapshot(
            Map<UUID, Integer> projectCountByTeam,
            Map<UUID, Integer> openTaskCountByTeam,
            Map<UUID, Integer> memberCountByTeam,
            long distinctMembersCount,
            long distinctActiveProjectCount,
            long distinctOpenTaskCount
    ) {
        static TeamMetricsSnapshot empty() {
            return new TeamMetricsSnapshot(Map.of(), Map.of(), Map.of(), 0L, 0L, 0L);
        }
    }

    private TeamMetricsSnapshot computeAuthorizedMetrics(AccessContext ctx, List<Team> visibleTeams) {
        if (visibleTeams == null || visibleTeams.isEmpty()) {
            return TeamMetricsSnapshot.empty();
        }
        UUID orgId = ctx.organization().getId();
        List<UUID> visibleTeamIds = visibleTeams.stream().map(Team::getId).toList();
        Set<UUID> visibleTeamIdSet = new HashSet<>(visibleTeamIds);

        Map<UUID, Set<UUID>> projectIdsByTeam = new HashMap<>();
        Map<UUID, Set<UUID>> activeProjectIdsByTeam = new HashMap<>();
        Set<UUID> allAuthorizedActiveProjects = new HashSet<>();

        for (ProjectTeamAssignment pta : projectTeamAssignmentRepository
                .findByOrganizationIdAndTeamIdInWithDetails(orgId, visibleTeamIds)) {
            Project p = pta.getProject();
            if (p != null && accessService.canViewProject(ctx, p)) {
                UUID tid = pta.getTeam().getId();
                projectIdsByTeam.computeIfAbsent(tid, k -> new HashSet<>()).add(p.getId());
                if (isProjectActive(p)) {
                    activeProjectIdsByTeam.computeIfAbsent(tid, k -> new HashSet<>()).add(p.getId());
                    allAuthorizedActiveProjects.add(p.getId());
                }
            }
        }
        for (Project p : projectRepository.findByOrganizationIdWithDetails(orgId)) {
            if (p.getTeamId() != null && visibleTeamIdSet.contains(p.getTeamId()) && accessService.canViewProject(ctx, p)) {
                projectIdsByTeam.computeIfAbsent(p.getTeamId(), k -> new HashSet<>()).add(p.getId());
                if (isProjectActive(p)) {
                    activeProjectIdsByTeam.computeIfAbsent(p.getTeamId(), k -> new HashSet<>()).add(p.getId());
                    allAuthorizedActiveProjects.add(p.getId());
                }
            }
        }

        Map<UUID, Set<UUID>> memberEmpIdsByTeam = new HashMap<>();
        Map<UUID, Set<UUID>> memberUserIdsByTeam = new HashMap<>();
        Set<UUID> allDistinctVisibleMemberEmps = new HashSet<>();

        for (TeamMember tm : teamMemberRepository.findAllActiveByOrganizationId(orgId)) {
            UUID tid = tm.getTeam() != null ? tm.getTeam().getId() : null;
            Employee emp = tm.getEmployee();
            if (tid != null && visibleTeamIdSet.contains(tid) && emp != null && STATUS_ACTIVE.equalsIgnoreCase(emp.getStatus())) {
                memberEmpIdsByTeam.computeIfAbsent(tid, k -> new HashSet<>()).add(emp.getId());
                allDistinctVisibleMemberEmps.add(emp.getId());
                if (emp.getUser() != null) {
                    memberUserIdsByTeam.computeIfAbsent(tid, k -> new HashSet<>()).add(emp.getUser().getId());
                }
            }
        }

        Map<UUID, Set<UUID>> openTaskIdsByTeam = new HashMap<>();
        Set<UUID> allAuthorizedOpenTasks = new HashSet<>();
        for (Task tk : taskRepository.findByOrganizationId(orgId)) {
            if (tk.getStatus() == null || !tk.getStatus().isOpen() || !accessService.canViewTask(ctx, tk)) {
                continue;
            }
            UUID projId = tk.getProject() != null ? tk.getProject().getId() : null;
            UUID assigneeUserId = tk.getAssignee() != null ? tk.getAssignee().getId() : null;
            for (UUID tid : visibleTeamIds) {
                boolean matchProj = projId != null && projectIdsByTeam.getOrDefault(tid, Set.of()).contains(projId);
                boolean matchAssignee = assigneeUserId != null && memberUserIdsByTeam.getOrDefault(tid, Set.of()).contains(assigneeUserId);
                if (matchProj || matchAssignee) {
                    openTaskIdsByTeam.computeIfAbsent(tid, k -> new HashSet<>()).add(tk.getId());
                    allAuthorizedOpenTasks.add(tk.getId());
                }
            }
        }

        Map<UUID, Integer> projCounts = new HashMap<>();
        Map<UUID, Integer> openTaskCounts = new HashMap<>();
        Map<UUID, Integer> memberCounts = new HashMap<>();
        for (UUID tid : visibleTeamIds) {
            projCounts.put(tid, projectIdsByTeam.getOrDefault(tid, Set.of()).size());
            openTaskCounts.put(tid, openTaskIdsByTeam.getOrDefault(tid, Set.of()).size());
            memberCounts.put(tid, memberEmpIdsByTeam.getOrDefault(tid, Set.of()).size());
        }

        return new TeamMetricsSnapshot(
                projCounts,
                openTaskCounts,
                memberCounts,
                allDistinctVisibleMemberEmps.size(),
                allAuthorizedActiveProjects.size(),
                allAuthorizedOpenTasks.size()
        );
    }

    private boolean isProjectActive(Project p) {
        return p.getStatus() == ProjectStatus.ACTIVE
                || p.getStatus() == ProjectStatus.ON_HOLD;
    }

    private boolean isMyTeam(AccessContext ctx, Team t) {
        return accessService.isTeamLeader(ctx, t) || accessService.isTeamMember(ctx, t);
    }

    private String resolveCurrentUserRoleInTeam(AccessContext ctx, Team t) {
        if (ctx.role() == MembershipRole.OWNER) {
            return "Business Unit Owner";
        }
        if (ctx.role() == MembershipRole.ADMIN) {
            return "Organization Admin";
        }
        if (t.getDepartment() != null && accessService.isDepartmentLeader(ctx, t.getDepartment())) {
            return "Department Head";
        }
        if (ctx.role() == MembershipRole.MANAGER && accessService.isTeamInManagerScope(ctx, t)) {
            return "Assigned Manager";
        }
        if (ctx.employee() != null && t.getTeamLead() != null
                && Objects.equals(ctx.employee().getId(), t.getTeamLead().getId())) {
            return ROLE_TEAM_LEAD;
        }
        if (ctx.employee() != null && t.getAssistantTeamLead() != null
                && Objects.equals(ctx.employee().getId(), t.getAssistantTeamLead().getId())) {
            return ROLE_ASSISTANT_LEAD;
        }
        if (accessService.isTeamLeader(ctx, t)) {
            return ROLE_TEAM_LEAD;
        }
        return ROLE_MEMBER;
    }

    private String resolveEffectiveRoleLabel(
            boolean isOwner, boolean isAdmin, boolean isManager, boolean isDeptHead, boolean isTeamLead) {
        if (isOwner) return "Business Unit Owner";
        if (isAdmin) return "Organization Admin";
        if (isManager) return "Assigned Manager";
        if (isDeptHead) return "Department Head";
        if (isTeamLead) return "Team Lead";
        return "Team Member";
    }

    private Capabilities buildCapabilities(AccessContext ctx, Team team) {
        boolean active = STATUS_ACTIVE.equalsIgnoreCase(team.getStatus());
        boolean canEdit = active && accessService.canEditTeam(ctx, team);
        return Capabilities.builder()
                .canView(accessService.canViewTeam(ctx, team))
                .canEdit(canEdit)
                .canManageMembers(active && accessService.canManageTeamMembers(ctx, team))
                .canAssignTasks(active && accessService.canAssignTeamTasks(ctx, team))
                .canChangeLead(active && accessService.canChangeTeamLead(ctx, team))
                .canTransfer(active && accessService.canTransferTeam(ctx, team))
                .canArchive(accessService.canArchiveTeam(ctx, team))
                .canEditSettings(canEdit)
                .canEditPermissions(active && accessService.canEditTeamPermissions(ctx, team))
                .canViewReports(accessService.canViewTeamReports(ctx, team))
                .build();
    }

    private void requireActiveEmployee(Employee emp, String roleLabel) {
        if (emp != null && emp.getStatus() != null && !STATUS_ACTIVE.equalsIgnoreCase(emp.getStatus())) {
            throw new BadRequestException(roleLabel + " employee \"" + emp.getFullName() + "\" is not active");
        }
    }

    private void demoteAssistantMemberRole(UUID teamId, Employee oldAssist) {
        if (oldAssist == null) return;
        teamMemberRepository.findByTeamIdAndEmployeeIdAndStatus(teamId, oldAssist.getId(), STATUS_ACTIVE)
                .ifPresent(tm -> {
                    if (ROLE_ASSISTANT_LEAD.equalsIgnoreCase(tm.getMemberRole())) {
                        tm.setMemberRole(ROLE_MEMBER);
                        teamMemberRepository.save(tm);
                    }
                });
    }

    private TeamDto toSummaryDto(AccessContext ctx, Team t, TeamMetricsSnapshot metrics) {
        int memberCount = metrics.memberCountByTeam().getOrDefault(t.getId(), 0);
        int projectCount = metrics.projectCountByTeam().getOrDefault(t.getId(), 0);
        int openTaskCount = metrics.openTaskCountByTeam().getOrDefault(t.getId(), 0);
        return TeamDto.builder()
                .id(t.getId())
                .name(t.getName())
                .code(t.getCode())
                .description(t.getDescription())
                .departmentId(t.getDepartment() != null ? t.getDepartment().getId() : null)
                .departmentCode(t.getDepartment() != null ? t.getDepartment().getDepartmentCode() : null)
                .departmentName(t.getDepartment() != null ? t.getDepartment().getName() : "")
                .category(t.getCategory())
                .status(t.getStatus())
                .icon(t.getIcon())
                .logoUrl(t.getLogoUrl())
                .visibility(t.getVisibility())
                .teamLeadId(t.getTeamLead() != null ? t.getTeamLead().getId() : null)
                .teamLeadName(t.getTeamLead() != null ? t.getTeamLead().getFullName() : "")
                .teamLeadInitials(t.getTeamLead() != null ? t.getTeamLead().getInitials() : "")
                .teamLeadJobTitle(t.getTeamLead() != null ? t.getTeamLead().getJobTitle() : "")
                .assistantTeamLeadId(t.getAssistantTeamLead() != null ? t.getAssistantTeamLead().getId() : null)
                .assistantTeamLeadName(t.getAssistantTeamLead() != null ? t.getAssistantTeamLead().getFullName() : null)
                .reportingManagerId(t.getReportingManager() != null ? t.getReportingManager().getId() : null)
                .reportingManagerName(t.getReportingManager() != null ? t.getReportingManager().getFullName() : null)
                .memberCount(memberCount)
                .projectCount(projectCount)
                .openTaskCount(openTaskCount)
                .myTeam(isMyTeam(ctx, t))
                .currentUserRole(resolveCurrentUserRoleInTeam(ctx, t))
                .capabilities(buildCapabilities(ctx, t))
                .archivedAt(t.getArchivedAt())
                .createdAt(t.getCreatedAt())
                .createdByName(t.getCreatedBy() != null ? t.getCreatedBy().getFullName() : "System")
                .build();
    }

    private TeamDto toFullDto(
            AccessContext ctx, Team t, List<TeamMember> members, List<TeamPermission> permissions,
            Map<UUID, List<String>> empTeamsMap, TeamMetricsSnapshot metrics) {
        List<TeamMemberDto> memberDtos = members.stream()
                .map(m -> toTeamMemberDto(m, empTeamsMap))
                .toList();

        List<String> permKeys = permissions.stream()
                .filter(p -> !"DISABLED".equalsIgnoreCase(p.getPermissionValue()))
                .map(TeamPermission::getPermissionKey)
                .toList();

        TeamDto dto = toSummaryDto(ctx, t, metrics);
        dto.setMembers(memberDtos);
        dto.setMemberCount(memberDtos.size());
        dto.setPermissions(permKeys);
        return dto;
    }

    private TeamMemberDto toTeamMemberDto(TeamMember m, Map<UUID, List<String>> empTeamsMap) {
        Employee e = m.getEmployee();
        return TeamMemberDto.builder()
                .id(m.getId())
                .employeeId(e != null ? e.getId() : null)
                .userId(e != null && e.getUser() != null ? e.getUser().getId() : null)
                .fullName(e != null ? e.getFullName() : "")
                .initials(e != null ? e.getInitials() : "")
                .jobTitle(e != null ? e.getJobTitle() : "")
                .departmentId(e != null && e.getDepartment() != null ? e.getDepartment().getId() : null)
                .departmentName(e != null ? e.getDepartmentName() : "")
                .email(e != null ? e.getEmail() : "")
                .cardTheme(e != null ? e.getCardTheme() : "pk")
                .memberRole(m.getMemberRole())
                .status(m.getStatus())
                .joinedDate(m.getJoinedDate())
                .leftAt(m.getLeftAt())
                .existingTeams(e != null ? empTeamsMap.getOrDefault(e.getId(), List.of()) : List.of())
                .build();
    }

    private TeamLeadHistoryDto toLeadHistoryDto(TeamLeadAssignment tla) {
        return TeamLeadHistoryDto.builder()
                .id(tla.getId())
                .leadEmployeeId(tla.getLeadEmployee().getId())
                .leadName(tla.getLeadEmployee().getFullName())
                .leadInitials(tla.getLeadEmployee().getInitials())
                .roleType(tla.getRoleType())
                .active(tla.isActive())
                .assignedByName(tla.getAssignedBy() != null ? tla.getAssignedBy().getFullName() : "System")
                .assignedAt(tla.getAssignedAt())
                .endedAt(tla.getEndedAt())
                .changeReason(tla.getChangeReason())
                .build();
    }

    private TeamActivityDto toActivityDto(TeamActivity act) {
        return TeamActivityDto.builder()
                .id(act.getId())
                .teamId(act.getTeam().getId())
                .actorUserId(act.getActorUser() != null ? act.getActorUser().getId() : null)
                .actorName(act.getActorName())
                .actionType(act.getActionType())
                .summary(act.getSummary())
                .metadataJson(act.getMetadataJson())
                .createdAt(act.getCreatedAt())
                .build();
    }

    private DepartmentProjectDto toProjectDto(Project p, Team team) {
        return DepartmentProjectDto.builder()
                .id(p.getId())
                .projectCode(p.getProjectCode())
                .name(p.getName())
                .description(p.getDescription())
                .ownerName(p.getOwner() != null ? p.getOwner().getFullName() : "Unassigned")
                .ownerInitials(p.getOwner() != null ? OrganizationAccessService.computeInitials(p.getOwner().getFullName()) : "--")
                .teamId(team.getId())
                .teamName(team.getName())
                .priority(p.getPriority())
                .status(p.getStatus() != null ? p.getStatus().name() : null)
                .health(p.getHealth())
                .dueDate(p.getDueDate())
                .progress(p.getProgress() != null ? p.getProgress() : 0)
                .build();
    }
}
