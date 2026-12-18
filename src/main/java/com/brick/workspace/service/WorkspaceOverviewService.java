package com.brick.workspace.service;

import com.brick.activity.entity.AuditLog;
import com.brick.activity.repository.AuditLogRepository;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.UnauthorizedException;
import com.brick.department.entity.DepartmentMember;
import com.brick.department.repository.DepartmentMemberRepository;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.entity.OrganizationStatus;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.entity.ProjectTeamAssignment;
import com.brick.project.repository.ProjectRepository;
import com.brick.project.repository.ProjectTeamAssignmentRepository;
import com.brick.security.CustomUserDetails;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.security.SecurityUtils;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamMember;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
import com.brick.workspace.dto.WorkspaceOverviewDto;
import com.brick.workspace.dto.WorkspaceOverviewDto.*;
import com.brick.workspace.service.WorkspaceScopeService.ResolvedWorkspaceScope;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Permission-scoped read model for Brick's Workspace Overview dashboard.
 * Computes live organizational structure, workforce distribution, health checks,
 * and audit timeline directly from PostgreSQL records without entity duplication.
 */
@Service
@RequiredArgsConstructor
public class WorkspaceOverviewService {

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_ARCHIVED = "ARCHIVED";
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("MMM dd, yyyy · HH:mm");

    private final OrganizationRepository organizationRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final DepartmentMemberRepository departmentMemberRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final ProjectRepository projectRepository;
    private final ProjectTeamAssignmentRepository projectTeamAssignmentRepository;
    private final AuditLogRepository auditLogRepository;
    private final OrganizationAccessService accessService;
    private final WorkspaceScopeService workspaceScopeService;

    private record ResolvedWorkspace(
            AccessContext ctx,
            List<OrganizationMembership> userMemberships
    ) {}

    private record DateWindow(
            String rangeKey,
            LocalDate fromDate,
            LocalDate toDate,
            Instant fromInstant,
            Instant toInstant,
            LocalDate prevFromDate,
            LocalDate prevToDate,
            Instant prevFromInstant,
            Instant prevToInstant
    ) {}

    private record RoleScope(
            String effectiveRoleLabel,
            String statisticsScope,
            boolean orgWideView,
            Set<UUID> ledDepartmentIds,
            Set<UUID> ledTeamIds,
            Set<UUID> memberDepartmentIds,
            Set<UUID> memberTeamIds
    ) {}

    private record OrgSnapshot(
            AccessContext ctx,
            RoleScope roleScope,
            WorkspacePermissionsDto permissions,
            List<Department> allDepartments,
            List<Department> visibleDepartments,
            List<Team> allTeams,
            List<Team> visibleTeams,
            List<Employee> allEmployees,
            List<Employee> activeEmployees,
            List<Employee> scopedActiveEmployees,
            Map<UUID, Set<UUID>> activeMembersByDept,
            Set<UUID> distinctDeptAssignedEmployeeIds,
            List<Employee> unassignedActiveEmployees,
            Map<UUID, List<TeamMember>> activeMembersByTeam,
            Map<UUID, Integer> teamCountByEmployee,
            List<Project> allProjects,
            Map<UUID, Set<UUID>> activeProjectsByDept,
            Map<UUID, Set<UUID>> allProjectsByTeam,
            Map<UUID, Set<UUID>> activeProjectsByTeam,
            Set<UUID> visibleActiveProjectIds,
            List<Object> validPendingInvitations,
            List<Object> expiringPendingInvitations
    ) {}

    // =========================================================================
    // Public Endpoints
    // =========================================================================

    @Transactional(readOnly = true)
    public WorkspaceOverviewDto getOverview(UUID organizationId, String range, String fromDate, String toDate) {
        return getOverview(organizationId, range, fromDate, toDate, null, null, null);
    }

    @Transactional(readOnly = true)
    public WorkspaceOverviewDto getOverview(
            UUID organizationId,
            String range,
            String fromDate,
            String toDate,
            String scopeType,
            UUID departmentId,
            UUID teamId) {
        ResolvedWorkspace rw = resolveWorkspace(organizationId);
        ResolvedWorkspaceScope scopeFilter = (scopeType != null || departmentId != null || teamId != null)
                ? workspaceScopeService.validateRequestedScope(rw.ctx(), scopeType, departmentId, teamId)
                : null;
        DateWindow window = resolveDateWindow(range, fromDate, toDate);
        OrgSnapshot snap = buildSnapshot(rw.ctx(), scopeFilter);

        SummaryDto summary = buildSummary(snap, window);
        List<DepartmentDistributionItemDto> deptDist = buildDepartmentDistribution(snap);
        List<TeamDistributionItemDto> teamDist = buildTeamDistribution(snap);
        List<UnassignedEmployeeDto> unassignedDtos = snap.permissions().isCanViewUnassignedEmployees()
                ? buildUnassignedEmployeeDtos(snap)
                : List.of();
        List<DepartmentOverviewRowDto> deptRows = buildDepartmentRows(snap);
        List<TeamOverviewRowDto> teamRows = buildTeamRows(snap);
        List<AttentionItemDto> attentionItems = snap.permissions().isCanViewAttentionItems()
                ? buildAttentionItemsFromSnapshot(snap)
                : List.of();
        List<ActivityItemDto> recentActivity = snap.permissions().isCanViewRecentActivity()
                ? loadActivityItems(snap, window, null, null, null, null, 12)
                : List.of();
        List<LeaderContactDto> leadership = buildLeadershipContacts(snap);

        Organization org = rw.ctx().organization();
        List<OrganizationOptionDto> orgOptions = rw.userMemberships().stream()
                .map(m -> OrganizationOptionDto.builder()
                        .id(m.getOrganization().getId())
                        .name(m.getOrganization().getName())
                        .role(m.getRole().name())
                        .status(m.getOrganization().getStatus().name())
                        .active(Objects.equals(m.getOrganization().getId(), org.getId()))
                        .build())
                .toList();

        return WorkspaceOverviewDto.builder()
                .organization(OrganizationSummaryDto.builder()
                        .id(org.getId())
                        .name(org.getName())
                        .legalName(org.getLegalName())
                        .industry(org.getIndustry())
                        .companySize(org.getCompanySize())
                        .status(org.getStatus().name())
                        .archivedOrSuspended(snap.permissions().isOrganizationArchived())
                        .currentUserRole(snap.permissions().getEffectiveRoleLabel())
                        .build())
                .availableOrganizations(orgOptions)
                .dateRange(DateRangeDto.builder()
                        .rangeKey(window.rangeKey())
                        .fromDate(window.fromDate())
                        .toDate(window.toDate())
                        .previousFromDate(window.prevFromDate())
                        .previousToDate(window.prevToDate())
                        .build())
                .summary(summary)
                .departmentDistribution(deptDist)
                .teamDistribution(teamDist)
                .departments(deptRows)
                .teams(teamRows)
                .unassignedEmployees(unassignedDtos)
                .attentionItems(attentionItems)
                .recentActivity(recentActivity)
                .leadership(leadership)
                .permissions(snap.permissions())
                .build();
    }

    @Transactional(readOnly = true)
    public StructureDto getStructure(UUID organizationId, String search) {
        return getStructure(organizationId, search, null, null, null);
    }

    @Transactional(readOnly = true)
    public StructureDto getStructure(
            UUID organizationId,
            String search,
            String scopeType,
            UUID departmentId,
            UUID teamId) {
        ResolvedWorkspace rw = resolveWorkspace(organizationId);
        ResolvedWorkspaceScope scopeFilter = (scopeType != null || departmentId != null || teamId != null)
                ? workspaceScopeService.validateRequestedScope(rw.ctx(), scopeType, departmentId, teamId)
                : null;
        OrgSnapshot snap = buildSnapshot(rw.ctx(), scopeFilter);
        String q = search != null ? search.trim().toLowerCase(Locale.ROOT) : "";

        Map<UUID, List<Team>> visibleTeamsByDept = snap.visibleTeams().stream()
                .filter(t -> t.getDepartment() != null)
                .collect(Collectors.groupingBy(t -> t.getDepartment().getId()));

        Set<UUID> distinctTreeEmployees = new HashSet<>();
        int totalMembershipsInTree = 0;
        int totalTeamsInTree = 0;

        List<StructureDepartmentDto> deptNodes = new ArrayList<>();
        for (Department d : snap.visibleDepartments()) {
            List<Team> deptTeams = visibleTeamsByDept.getOrDefault(d.getId(), List.of());
            List<StructureTeamDto> teamNodes = new ArrayList<>();

            for (Team t : deptTeams) {
                List<TeamMember> teamMembers = snap.activeMembersByTeam().getOrDefault(t.getId(), List.of());
                List<StructureMemberDto> memberNodes = new ArrayList<>();

                for (TeamMember tm : teamMembers) {
                    Employee emp = tm.getEmployee();
                    if (!matchesStructureSearch(q, d, t, emp)) {
                        continue;
                    }
                    distinctTreeEmployees.add(emp.getId());
                    totalMembershipsInTree++;
                    memberNodes.add(StructureMemberDto.builder()
                            .employeeId(emp.getId())
                            .fullName(emp.getFullName())
                            .initials(resolveInitials(emp.getInitials(), emp.getFullName()))
                            .jobTitle(emp.getJobTitle())
                            .memberRole(tm.getMemberRole())
                            .primaryDepartmentName(emp.getDepartment() != null ? emp.getDepartment().getName() : emp.getDepartmentName())
                            .multiTeamCount(snap.teamCountByEmployee().getOrDefault(emp.getId(), 1))
                            .detailUrl("/workspace/employees/" + emp.getId())
                            .build());
                }

                if (!q.isEmpty() && memberNodes.isEmpty()
                        && !containsIgnoreCase(d.getName(), q)
                        && !containsIgnoreCase(t.getName(), q)
                        && !containsIgnoreCase(t.getCode(), q)) {
                    continue;
                }

                totalTeamsInTree++;
                Employee lead = t.getTeamLead();
                teamNodes.add(StructureTeamDto.builder()
                        .id(t.getId())
                        .name(t.getName())
                        .code(t.getCode())
                        .status(t.getStatus())
                        .teamLeadId(lead != null ? lead.getId() : null)
                        .teamLeadUserId(lead != null && lead.getUser() != null ? lead.getUser().getId() : null)
                        .teamLeadName(lead != null ? lead.getFullName() : "Unassigned")
                        .teamLeadInitials(lead != null ? resolveInitials(lead.getInitials(), lead.getFullName()) : "--")
                        .teamLeadEmail(lead != null ? resolveEmployeeEmail(lead) : null)
                        .memberCount(teamMembers.size())
                        .projectCount(snap.allProjectsByTeam().getOrDefault(t.getId(), Set.of()).size())
                        .detailUrl("/workspace/teams/" + t.getId())
                        .members(memberNodes)
                        .build());
            }

            if (!q.isEmpty() && teamNodes.isEmpty() && !containsIgnoreCase(d.getName(), q) && !containsIgnoreCase(d.getDepartmentCode(), q)) {
                continue;
            }

            LeaderInfo headInfo = resolveHeadInfo(d, snap.allEmployees());
            deptNodes.add(StructureDepartmentDto.builder()
                    .id(d.getId())
                    .name(d.getName())
                    .code(d.getDepartmentCode())
                    .status(d.getStatus())
                    .headEmployeeId(headInfo != null ? headInfo.employeeId() : null)
                    .headUserId(headInfo != null ? headInfo.userId() : null)
                    .headName(headInfo != null && headInfo.fullName() != null ? headInfo.fullName() : "Not assigned")
                    .headInitials(headInfo != null && headInfo.fullName() != null
                            ? OrganizationAccessService.computeInitials(headInfo.fullName()) : "--")
                    .headEmail(headInfo != null ? headInfo.email() : null)
                    .employeeCount(snap.activeMembersByDept().getOrDefault(d.getId(), Set.of()).size())
                    .detailUrl("/workspace/departments/" + d.getId())
                    .teams(teamNodes)
                    .build());
        }

        String ownerName = resolveOwnerDisplayName(rw.ctx().organization(), snap.allEmployees());
        return StructureDto.builder()
                .organizationId(rw.ctx().organization().getId())
                .organizationName(rw.ctx().organization().getName())
                .ownerName(ownerName)
                .totalDepartments(deptNodes.size())
                .totalTeams(totalTeamsInTree)
                .distinctEmployeesInTree(distinctTreeEmployees.size())
                .totalTeamMembershipsInTree(totalMembershipsInTree)
                .departments(deptNodes)
                .build();
    }

    @Transactional(readOnly = true)
    public DistributionDto getDistribution(UUID organizationId) {
        return getDistribution(organizationId, null, null, null);
    }

    @Transactional(readOnly = true)
    public DistributionDto getDistribution(
            UUID organizationId,
            String scopeType,
            UUID departmentId,
            UUID teamId) {
        ResolvedWorkspace rw = resolveWorkspace(organizationId);
        ResolvedWorkspaceScope scopeFilter = (scopeType != null || departmentId != null || teamId != null)
                ? workspaceScopeService.validateRequestedScope(rw.ctx(), scopeType, departmentId, teamId)
                : null;
        OrgSnapshot snap = buildSnapshot(rw.ctx(), scopeFilter);

        long assignedCount = snap.distinctDeptAssignedEmployeeIds().size();
        long totalTeamMemberships = snap.visibleTeams().stream()
                .mapToLong(t -> snap.activeMembersByTeam().getOrDefault(t.getId(), List.of()).size())
                .sum();
        long multiTeamCount = snap.teamCountByEmployee().values().stream().filter(c -> c > 1).count();

        return DistributionDto.builder()
                .assignedEmployeesCount(assignedCount)
                .unassignedEmployeesCount(snap.permissions().isCanViewUnassignedEmployees()
                        ? snap.unassignedActiveEmployees().size() : 0)
                .totalTeamMemberships(totalTeamMemberships)
                .multiTeamEmployeesCount(multiTeamCount)
                .departmentDistribution(buildDepartmentDistribution(snap))
                .teamDistribution(buildTeamDistribution(snap))
                .unassignedEmployees(snap.permissions().isCanViewUnassignedEmployees()
                        ? buildUnassignedEmployeeDtos(snap) : List.of())
                .build();
    }

    @Transactional(readOnly = true)
    public List<AttentionItemDto> getAttentionItems(UUID organizationId) {
        ResolvedWorkspace rw = resolveWorkspace(organizationId);
        OrgSnapshot snap = buildSnapshot(rw.ctx());
        if (!snap.permissions().isCanViewAttentionItems()) {
            return List.of();
        }
        return buildAttentionItemsFromSnapshot(snap);
    }

    @Transactional(readOnly = true)
    public ActivityPageDto getActivity(
            UUID organizationId,
            String range,
            String fromDate,
            String toDate,
            UUID employeeId,
            UUID departmentId,
            UUID teamId,
            String eventType,
            int page,
            int size) {
        ResolvedWorkspace rw = resolveWorkspace(organizationId);
        DateWindow window = resolveDateWindow(range, fromDate, toDate);
        OrgSnapshot snap = buildSnapshot(rw.ctx());

        if (!snap.permissions().isCanViewRecentActivity()) {
            return ActivityPageDto.builder().page(0).size(size).totalElements(0).totalPages(1).build();
        }

        List<ActivityItemDto> filtered = loadActivityItems(snap, window, employeeId, departmentId, teamId, eventType, 200);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        int fromIdx = Math.min(safePage * safeSize, filtered.size());
        int toIdx = Math.min(fromIdx + safeSize, filtered.size());
        int totalPages = filtered.isEmpty() ? 1 : (int) Math.ceil((double) filtered.size() / safeSize);

        Set<String> eventTypes = new TreeSet<>();
        filtered.forEach(i -> eventTypes.add(i.getActionType()));

        List<FilterOptionDto> empOpts = snap.scopedActiveEmployees().stream()
                .map(e -> new FilterOptionDto(e.getId().toString(), e.getFullName()))
                .toList();
        List<FilterOptionDto> deptOpts = snap.visibleDepartments().stream()
                .map(d -> new FilterOptionDto(d.getId().toString(), d.getName()))
                .toList();
        List<FilterOptionDto> teamOpts = snap.visibleTeams().stream()
                .map(t -> new FilterOptionDto(t.getId().toString(), t.getName()))
                .toList();

        return ActivityPageDto.builder()
                .items(filtered.subList(fromIdx, toIdx))
                .page(safePage)
                .size(safeSize)
                .totalElements(filtered.size())
                .totalPages(totalPages)
                .availableEventTypes(new ArrayList<>(eventTypes))
                .availableEmployees(empOpts)
                .availableDepartments(deptOpts)
                .availableTeams(teamOpts)
                .build();
    }

    @Transactional(readOnly = true)
    public WorkspacePermissionsDto getPermissions(UUID organizationId) {
        ResolvedWorkspace rw = resolveWorkspace(organizationId);
        OrgSnapshot snap = buildSnapshot(rw.ctx());
        return snap.permissions();
    }

    // =========================================================================
    // Workspace Resolution & Security Scoping
    // =========================================================================

    private ResolvedWorkspace resolveWorkspace(UUID requestedOrgId) {
        CustomUserDetails principal = SecurityUtils.getRequiredAuthenticatedUser();
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new UnauthorizedException("Authenticated user not found"));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException("User account is not active");
        }

        List<OrganizationMembership> activeMemberships = membershipRepository
                .findActiveMembershipsByUserId(user.getId(), MembershipStatus.ACTIVE);

        UUID targetOrgId = requestedOrgId != null ? requestedOrgId : principal.getActiveOrganizationId();
        if (targetOrgId == null) {
            throw new UnauthorizedException("User has no active organization");
        }

        OrganizationMembership targetMembership = activeMemberships.stream()
                .filter(m -> m.getOrganization() != null && Objects.equals(m.getOrganization().getId(), targetOrgId))
                .findFirst()
                .orElseGet(() -> membershipRepository.findByOrganizationIdAndUserId(targetOrgId, user.getId())
                        .filter(m -> m.getStatus() == MembershipStatus.ACTIVE)
                        .orElseThrow(() -> new ForbiddenException("You do not have access to this organization")));

        Organization targetOrg = organizationRepository.findById(targetOrgId)
                .orElseThrow(() -> new UnauthorizedException("Organization not found: " + targetOrgId));
        Employee emp = employeeRepository.findByOrganizationIdAndUserId(targetOrgId, user.getId()).orElse(null);

        AccessContext ctx = new AccessContext(targetOrg, user, targetMembership, targetMembership.getRole(), emp);
        return new ResolvedWorkspace(ctx, activeMemberships);
    }

    private DateWindow resolveDateWindow(String rangeKeyRaw, String fromStr, String toStr) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        String key = rangeKeyRaw != null ? rangeKeyRaw.trim().toLowerCase(Locale.ROOT) : "30d";

        if ("all".equals(key)) {
            return new DateWindow("all", null, null, null, null, null, null, null, null);
        }

        LocalDate fromDate;
        LocalDate toDate = today;

        if ("custom".equals(key) && fromStr != null && !fromStr.isBlank() && toStr != null && !toStr.isBlank()) {
            fromDate = LocalDate.parse(fromStr.trim());
            toDate = LocalDate.parse(toStr.trim());
            if (toDate.isBefore(fromDate)) {
                LocalDate tmp = fromDate;
                fromDate = toDate;
                toDate = tmp;
            }
        } else {
            long daysBack = switch (key) {
                case "7d" -> 6;
                case "90d" -> 89;
                default -> {
                    key = "30d";
                    yield 29;
                }
            };
            fromDate = today.minusDays(daysBack);
        }

        long spanDays = ChronoUnit.DAYS.between(fromDate, toDate) + 1;
        LocalDate prevToDate = fromDate.minusDays(1);
        LocalDate prevFromDate = prevToDate.minusDays(Math.max(0, spanDays - 1));

        Instant fromInst = fromDate.atStartOfDay(zone).toInstant();
        Instant toInst = toDate.plusDays(1).atStartOfDay(zone).toInstant().minusNanos(1);
        Instant prevFromInst = prevFromDate.atStartOfDay(zone).toInstant();
        Instant prevToInst = prevToDate.plusDays(1).atStartOfDay(zone).toInstant().minusNanos(1);

        return new DateWindow(key, fromDate, toDate, fromInst, toInst, prevFromDate, prevToDate, prevFromInst, prevToInst);
    }

    // =========================================================================
    // Single-Pass Snapshot Assembly
    // =========================================================================

    private OrgSnapshot buildSnapshot(AccessContext ctx) {
        return buildSnapshot(ctx, null);
    }

    private OrgSnapshot buildSnapshot(AccessContext ctx, ResolvedWorkspaceScope scopeFilter) {
        UUID orgId = ctx.organization().getId();

        List<Department> allDepartments = departmentRepository.findByOrganizationIdWithDetails(orgId);
        List<Team> allTeams = teamRepository.findByOrganizationIdWithDetails(orgId);
        List<Employee> allEmployees = employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(orgId);
        List<Employee> activeEmployees = allEmployees.stream()
                .filter(e -> STATUS_ACTIVE.equalsIgnoreCase(e.getStatus()))
                .toList();
        Map<UUID, Employee> activeEmpById = activeEmployees.stream()
                .collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));

        // Department active members (deduplicated per department, counting each employee once)
        Map<UUID, Set<UUID>> activeMembersByDept = new HashMap<>();
        Set<UUID> distinctDeptAssignedIds = new HashSet<>();
        for (DepartmentMember dm : departmentMemberRepository.findAllActiveByOrganizationId(orgId)) {
            UUID empId = dm.getEmployee().getId();
            if (!activeEmpById.containsKey(empId)) {
                continue;
            }
            UUID deptId = dm.getDepartment().getId();
            activeMembersByDept.computeIfAbsent(deptId, k -> new HashSet<>()).add(empId);
            distinctDeptAssignedIds.add(empId);
        }
        for (Employee e : activeEmployees) {
            if (e.getDepartment() != null && !distinctDeptAssignedIds.contains(e.getId())) {
                activeMembersByDept.computeIfAbsent(e.getDepartment().getId(), k -> new HashSet<>()).add(e.getId());
                distinctDeptAssignedIds.add(e.getId());
            }
        }

        List<Employee> unassignedActive = activeEmployees.stream()
                .filter(e -> !distinctDeptAssignedIds.contains(e.getId()) && e.getDepartment() == null)
                .toList();

        // Active team members & per-employee team counts
        Map<UUID, List<TeamMember>> activeMembersByTeam = new HashMap<>();
        Map<UUID, Set<UUID>> teamIdsByEmployee = new HashMap<>();
        for (TeamMember tm : teamMemberRepository.findAllActiveByOrganizationId(orgId)) {
            UUID empId = tm.getEmployee().getId();
            if (!activeEmpById.containsKey(empId)) {
                continue;
            }
            UUID teamId = tm.getTeam().getId();
            List<TeamMember> list = activeMembersByTeam.computeIfAbsent(teamId, k -> new ArrayList<>());
            if (list.stream().noneMatch(existing -> Objects.equals(existing.getEmployee().getId(), empId))) {
                list.add(tm);
            }
            teamIdsByEmployee.computeIfAbsent(empId, k -> new HashSet<>()).add(teamId);
        }
        Map<UUID, Integer> teamCountByEmployee = new HashMap<>();
        teamIdsByEmployee.forEach((k, v) -> teamCountByEmployee.put(k, v.size()));

        Map<UUID, UUID> teamToDept = allTeams.stream()
                .filter(t -> t.getDepartment() != null)
                .collect(Collectors.toMap(Team::getId, t -> t.getDepartment().getId(), (a, b) -> a));

        // Determine user's effective leadership / role scope
        final RoleScope baseRoleScope = evaluateRoleScope(ctx, allDepartments, allTeams, activeMembersByDept, activeMembersByTeam);
        WorkspacePermissionsDto permissions = buildPermissionsDto(ctx, baseRoleScope, allDepartments);

        // Filter visible departments & teams according to permissions + scope
        List<Department> visibleDepartments = allDepartments.stream()
                .filter(d -> isDepartmentInScope(ctx, baseRoleScope, teamToDept, d))
                .filter(d -> scopeFilter == null || scopeFilter.isSelfOnly()
                        ? scopeFilter == null
                        : (WorkspaceScopeService.SCOPE_ORGANIZATION.equals(scopeFilter.requestedScopeType())
                            || scopeFilter.authorizedDepartmentIds().contains(d.getId())))
                .toList();
        Set<UUID> visibleDeptIds = visibleDepartments.stream().map(Department::getId).collect(Collectors.toSet());

        List<Team> visibleTeams = allTeams.stream()
                .filter(t -> isTeamInScope(ctx, baseRoleScope, visibleDeptIds, t))
                .filter(t -> {
                    if (scopeFilter == null) return true;
                    if (scopeFilter.isSelfOnly()) return false;
                    if (WorkspaceScopeService.SCOPE_TEAM.equals(scopeFilter.requestedScopeType())) {
                        return Objects.equals(t.getId(), scopeFilter.selectedTeamId());
                    }
                    if (WorkspaceScopeService.SCOPE_DEPARTMENT.equals(scopeFilter.requestedScopeType())) {
                        return t.getDepartment() != null
                                && Objects.equals(t.getDepartment().getId(), scopeFilter.selectedDepartmentId());
                    }
                    return true;
                })
                .toList();
        Set<UUID> visibleTeamIds = visibleTeams.stream().map(Team::getId).collect(Collectors.toSet());

        boolean narrowScope = scopeFilter != null
                && !WorkspaceScopeService.SCOPE_ORGANIZATION.equals(scopeFilter.requestedScopeType());
        final RoleScope roleScope = (narrowScope && baseRoleScope.orgWideView())
                ? new RoleScope(
                        baseRoleScope.effectiveRoleLabel(),
                        scopeFilter.requestedScopeType(),
                        false,
                        baseRoleScope.ledDepartmentIds(),
                        baseRoleScope.ledTeamIds(),
                        baseRoleScope.memberDepartmentIds(),
                        baseRoleScope.memberTeamIds()
                )
                : baseRoleScope;
        if (narrowScope && baseRoleScope.orgWideView()) {
            unassignedActive = List.of();
        }

        List<Employee> scopedActiveEmployees;
        if (roleScope.orgWideView()) {
            scopedActiveEmployees = activeEmployees;
        } else {
            Set<UUID> allowedEmpIds = new HashSet<>();
            for (UUID dId : visibleDeptIds) {
                if ("DEPARTMENT".equals(roleScope.statisticsScope())) {
                    allowedEmpIds.addAll(activeMembersByDept.getOrDefault(dId, Set.of()));
                }
            }
            for (UUID tId : visibleTeamIds) {
                for (TeamMember tm : activeMembersByTeam.getOrDefault(tId, List.of())) {
                    allowedEmpIds.add(tm.getEmployee().getId());
                }
            }
            if (scopeFilter == null && ctx.employee() != null && activeEmpById.containsKey(ctx.employee().getId())) {
                allowedEmpIds.add(ctx.employee().getId());
            }
            if (scopeFilter != null && scopeFilter.isSelfOnly() && ctx.employee() != null && activeEmpById.containsKey(ctx.employee().getId())) {
                allowedEmpIds.add(ctx.employee().getId());
            }
            scopedActiveEmployees = activeEmployees.stream()
                    .filter(e -> allowedEmpIds.contains(e.getId()))
                    .toList();
        }

        // Projects mapped to departments & teams
        List<Project> allProjects = projectRepository.findByOrganizationIdWithDetails(orgId);

        Map<UUID, Set<UUID>> allProjectsByTeam = new HashMap<>();
        Map<UUID, Set<UUID>> activeProjectsByTeam = new HashMap<>();
        Map<UUID, Set<UUID>> activeProjectsByDept = new HashMap<>();
        Set<UUID> visibleActiveProjectIds = new HashSet<>();

        List<UUID> allTeamIds = allTeams.stream().map(Team::getId).toList();
        if (!allTeamIds.isEmpty()) {
            for (ProjectTeamAssignment pta : projectTeamAssignmentRepository
                    .findByOrganizationIdAndTeamIdInWithDetails(orgId, allTeamIds)) {
                Project p = pta.getProject();
                Team t = pta.getTeam();
                if (p == null || t == null || !accessService.canViewProject(ctx, p)) continue;
                allProjectsByTeam.computeIfAbsent(t.getId(), k -> new HashSet<>()).add(p.getId());
                if (p.getStatus() == ProjectStatus.ACTIVE) {
                    activeProjectsByTeam.computeIfAbsent(t.getId(), k -> new HashSet<>()).add(p.getId());
                    UUID deptId = teamToDept.get(t.getId());
                    if (deptId != null) {
                        activeProjectsByDept.computeIfAbsent(deptId, k -> new HashSet<>()).add(p.getId());
                    }
                    if (isProjectInScope(ctx, roleScope, visibleTeamIds, visibleDeptIds, p, t.getId(), deptId)) {
                        visibleActiveProjectIds.add(p.getId());
                    }
                }
            }
        }

        for (Project p : allProjects) {
            if (!accessService.canViewProject(ctx, p)) continue;
            if (p.getTeamId() != null) {
                allProjectsByTeam.computeIfAbsent(p.getTeamId(), k -> new HashSet<>()).add(p.getId());
                if (p.getStatus() == ProjectStatus.ACTIVE) {
                    activeProjectsByTeam.computeIfAbsent(p.getTeamId(), k -> new HashSet<>()).add(p.getId());
                }
            }
            UUID deptId = p.getDepartmentId() != null ? p.getDepartmentId()
                    : (p.getTeamId() != null ? teamToDept.get(p.getTeamId()) : null);
            if (deptId != null && p.getStatus() == ProjectStatus.ACTIVE) {
                activeProjectsByDept.computeIfAbsent(deptId, k -> new HashSet<>()).add(p.getId());
            }
            if (p.getStatus() == ProjectStatus.ACTIVE
                    && isProjectInScope(ctx, roleScope, visibleTeamIds, visibleDeptIds, p, p.getTeamId(), deptId)) {
                visibleActiveProjectIds.add(p.getId());
            }
        }

        List<Object> validPendingInvitations = List.of();
        List<Object> expiringInvitations = List.of();

        return new OrgSnapshot(
                ctx,
                roleScope,
                permissions,
                allDepartments,
                visibleDepartments,
                allTeams,
                visibleTeams,
                allEmployees,
                activeEmployees,
                scopedActiveEmployees,
                activeMembersByDept,
                distinctDeptAssignedIds,
                unassignedActive,
                activeMembersByTeam,
                teamCountByEmployee,
                allProjects,
                activeProjectsByDept,
                allProjectsByTeam,
                activeProjectsByTeam,
                visibleActiveProjectIds,
                validPendingInvitations,
                expiringInvitations
        );
    }

    private RoleScope evaluateRoleScope(
            AccessContext ctx,
            List<Department> allDepartments,
            List<Team> allTeams,
            Map<UUID, Set<UUID>> activeMembersByDept,
            Map<UUID, List<TeamMember>> activeMembersByTeam) {
        Set<UUID> ledDeptIds = new HashSet<>();
        Set<UUID> memberDeptIds = new HashSet<>();
        for (Department d : allDepartments) {
            if (accessService.isDepartmentLeader(ctx, d)) {
                ledDeptIds.add(d.getId());
            }
            if (ctx.employee() != null && activeMembersByDept.getOrDefault(d.getId(), Set.of()).contains(ctx.employee().getId())) {
                memberDeptIds.add(d.getId());
            }
        }

        Set<UUID> ledTeamIds = new HashSet<>();
        Set<UUID> memberTeamIds = new HashSet<>();
        for (Team t : allTeams) {
            if (accessService.isTeamLeader(ctx, t)) {
                ledTeamIds.add(t.getId());
            }
            if (ctx.employee() != null && activeMembersByTeam.getOrDefault(t.getId(), List.of()).stream()
                    .anyMatch(tm -> Objects.equals(tm.getEmployee().getId(), ctx.employee().getId()))) {
                memberTeamIds.add(t.getId());
                if (t.getDepartment() != null) {
                    memberDeptIds.add(t.getDepartment().getId());
                }
            }
        }

        MembershipRole role = ctx.role();
        if (role == MembershipRole.OWNER) {
            return new RoleScope("OWNER", "FULL", true, ledDeptIds, ledTeamIds, memberDeptIds, memberTeamIds);
        }
        if (role == MembershipRole.ADMIN) {
            return new RoleScope("ADMIN", "AUTHORIZED",
                    accessService.hasModulePermission(ctx, OrganizationAccessService.MODULE_DEPARTMENTS, OrganizationAccessService.ACTION_VIEW),
                    ledDeptIds, ledTeamIds, memberDeptIds, memberTeamIds);
        }
        if (role == MembershipRole.MANAGER) {
            var managerScope = accessService.loadManagerScope(ctx);
            boolean orgWide = managerScope.orgWide();
            boolean canViewDept = accessService.hasModulePermission(ctx,
                    OrganizationAccessService.MODULE_DEPARTMENTS, OrganizationAccessService.ACTION_VIEW);
            return new RoleScope("MANAGER", orgWide ? "AUTHORIZED" : "ASSIGNED", canViewDept, ledDeptIds, ledTeamIds, memberDeptIds, memberTeamIds);
        }
        if (!ledDeptIds.isEmpty()) {
            return new RoleScope("DEPARTMENT_HEAD", "DEPARTMENT", false, ledDeptIds, ledTeamIds, memberDeptIds, memberTeamIds);
        }
        if (!ledTeamIds.isEmpty()) {
            return new RoleScope("TEAM_LEAD", "TEAM", false, ledDeptIds, ledTeamIds, memberDeptIds, memberTeamIds);
        }
        return new RoleScope("MEMBER", "LIMITED", false, ledDeptIds, ledTeamIds, memberDeptIds, memberTeamIds);
    }

    private WorkspacePermissionsDto buildPermissionsDto(
            AccessContext ctx,
            RoleScope scope,
            List<Department> allDepartments) {
        boolean orgArchived = ctx.organization().getStatus() != OrganizationStatus.ACTIVE;
        MembershipRole role = ctx.role();
        boolean isOwnerOrAdmin = role == MembershipRole.OWNER || role == MembershipRole.ADMIN;
        boolean managerOrgWide = role == MembershipRole.MANAGER && accessService.loadManagerScope(ctx).orgWide();
        boolean canManageOrgEmployees = isOwnerOrAdmin
                || (managerOrgWide && accessService.hasModulePermission(ctx,
                OrganizationAccessService.MODULE_EMPLOYEES, OrganizationAccessService.ACTION_EDIT));

        boolean canCreateDept = !orgArchived && accessService.canCreateDepartment(ctx);
        boolean canCreateAnyTeam = !orgArchived && (allDepartments.stream().anyMatch(d -> accessService.canCreateTeam(ctx, d))
                || (role == MembershipRole.OWNER || role == MembershipRole.ADMIN
                || (managerOrgWide && accessService.hasModulePermission(ctx,
                OrganizationAccessService.MODULE_TEAMS, OrganizationAccessService.ACTION_CREATE))));
        boolean canCreateProject = !orgArchived && accessService.hasModulePermission(ctx,
                OrganizationAccessService.MODULE_PROJECTS, OrganizationAccessService.ACTION_CREATE);
        boolean canInvite = !orgArchived && accessService.canCreateOrganizationEmployee(ctx);
        boolean canAssignDept = !orgArchived && (isOwnerOrAdmin || canManageOrgEmployees);

        boolean canViewWorkforce = isOwnerOrAdmin || role == MembershipRole.MANAGER
                || "DEPARTMENT_HEAD".equals(scope.effectiveRoleLabel())
                || "TEAM_LEAD".equals(scope.effectiveRoleLabel());
        boolean canViewUnassigned = isOwnerOrAdmin || managerOrgWide;
        boolean canViewInvites = false;
        boolean canViewAttention = isOwnerOrAdmin || role == MembershipRole.MANAGER
                || "DEPARTMENT_HEAD".equals(scope.effectiveRoleLabel())
                || "TEAM_LEAD".equals(scope.effectiveRoleLabel());
        boolean canViewActivity = isOwnerOrAdmin || role == MembershipRole.MANAGER
                || "DEPARTMENT_HEAD".equals(scope.effectiveRoleLabel())
                || "TEAM_LEAD".equals(scope.effectiveRoleLabel());

        return WorkspacePermissionsDto.builder()
                .effectiveRoleLabel(scope.effectiveRoleLabel())
                .statisticsScope(scope.statisticsScope())
                .organizationArchived(orgArchived)
                .canViewAllDepartments(isOwnerOrAdmin || managerOrgWide)
                .canViewAllTeams(isOwnerOrAdmin || managerOrgWide)
                .canViewWorkforceDetails(canViewWorkforce)
                .canViewUnassignedEmployees(canViewUnassigned)
                .canViewPendingInvitations(canViewInvites)
                .canViewAttentionItems(canViewAttention)
                .canViewRecentActivity(canViewActivity)
                .canInviteEmployee(canInvite)
                .canAssignDepartment(canAssignDept)
                .canTransferEmployee(canAssignDept)
                .canCreateDepartment(canCreateDept)
                .canCreateTeam(canCreateAnyTeam)
                .canManageTeamMembers(!orgArchived && (isOwnerOrAdmin
                        || !scope.ledDepartmentIds().isEmpty()
                        || !scope.ledTeamIds().isEmpty()))
                .canCreateProject(canCreateProject)
                .canManageOrganization(!orgArchived && isOwnerOrAdmin)
                .build();
    }

    private boolean isDepartmentInScope(AccessContext ctx, RoleScope scope, Map<UUID, UUID> teamToDept, Department d) {
        if (ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER) {
            return accessService.canViewDepartment(ctx, d);
        }
        if ("DEPARTMENT_HEAD".equals(scope.effectiveRoleLabel())) {
            return scope.ledDepartmentIds().contains(d.getId());
        }
        if ("TEAM_LEAD".equals(scope.effectiveRoleLabel())) {
            return scope.memberDepartmentIds().contains(d.getId())
                    || scope.ledTeamIds().stream().anyMatch(tid -> d.getId() != null && hasTeamInDept(teamToDept, d, tid));
        }
        return scope.memberDepartmentIds().contains(d.getId());
    }

    private boolean hasTeamInDept(Map<UUID, UUID> teamToDept, Department d, UUID teamId) {
        return d.getId() != null && teamId != null && Objects.equals(d.getId(), teamToDept.get(teamId));
    }

    private boolean isTeamInScope(AccessContext ctx, RoleScope scope, Set<UUID> visibleDeptIds, Team t) {
        if (ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER) {
            return accessService.canViewTeam(ctx, t);
        }
        if ("DEPARTMENT_HEAD".equals(scope.effectiveRoleLabel())) {
            UUID deptId = t.getDepartment() != null ? t.getDepartment().getId() : null;
            return (deptId != null && scope.ledDepartmentIds().contains(deptId)) || scope.ledTeamIds().contains(t.getId());
        }
        if ("TEAM_LEAD".equals(scope.effectiveRoleLabel())) {
            return scope.ledTeamIds().contains(t.getId()) || scope.memberTeamIds().contains(t.getId());
        }
        return scope.memberTeamIds().contains(t.getId())
                || (t.getDepartment() != null && visibleDeptIds.contains(t.getDepartment().getId())
                && accessService.canViewTeam(ctx, t));
    }

    private boolean isProjectInScope(
            AccessContext ctx,
            RoleScope scope,
            Set<UUID> visibleTeamIds,
            Set<UUID> visibleDeptIds,
            Project p,
            UUID assignedTeamId,
            UUID assignedDeptId) {
        if (ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER) {
            return accessService.canViewProject(ctx, p);
        }
        if (assignedTeamId != null && visibleTeamIds.contains(assignedTeamId)) {
            return true;
        }
        if ("DEPARTMENT_HEAD".equals(scope.effectiveRoleLabel()) && assignedDeptId != null && visibleDeptIds.contains(assignedDeptId)) {
            return true;
        }
        return accessService.canViewProject(ctx, p);
    }

    // =========================================================================
    // Section Builders
    // =========================================================================

    private SummaryDto buildSummary(OrgSnapshot snap, DateWindow window) {
        UUID orgId = snap.ctx().organization().getId();
        long activeDepts = snap.visibleDepartments().stream()
                .filter(d -> STATUS_ACTIVE.equalsIgnoreCase(d.getStatus()))
                .count();
        long activeTeams = snap.visibleTeams().stream()
                .filter(t -> STATUS_ACTIVE.equalsIgnoreCase(t.getStatus()))
                .count();

        Set<UUID> scopedEmpIds = snap.scopedActiveEmployees().stream().map(Employee::getId).collect(Collectors.toSet());
        long assignedCount = snap.visibleDepartments().stream()
                .flatMap(d -> snap.activeMembersByDept().getOrDefault(d.getId(), Set.of()).stream())
                .filter(scopedEmpIds::contains)
                .distinct()
                .count();
        long totalTeamMemberships = snap.visibleTeams().stream()
                .mapToLong(t -> snap.activeMembersByTeam().getOrDefault(t.getId(), List.of()).size())
                .sum();
        long multiTeamEmps = scopedEmpIds.stream()
                .filter(id -> snap.teamCountByEmployee().getOrDefault(id, 0) > 1)
                .count();

        long newEmpsInRange = 0;
        long newEmpsPrev = 0;
        long invitesInRange = 0;
        long projectsInRange = 0;
        long projectsPrev = 0;
        long activityInRange = 0;

        if (window.fromInstant() != null && window.toInstant() != null) {
            if (snap.roleScope().orgWideView()) {
                newEmpsInRange = employeeRepository.countByOrganizationIdAndStatusAndCreatedAtBetween(
                        orgId, STATUS_ACTIVE, window.fromInstant(), window.toInstant());
                newEmpsPrev = employeeRepository.countByOrganizationIdAndStatusAndCreatedAtBetween(
                        orgId, STATUS_ACTIVE, window.prevFromInstant(), window.prevToInstant());
                invitesInRange = 0;
                projectsInRange = projectRepository.countByOrganizationIdAndCreatedAtBetween(
                        orgId, window.fromInstant(), window.toInstant());
                projectsPrev = projectRepository.countByOrganizationIdAndCreatedAtBetween(
                        orgId, window.prevFromInstant(), window.prevToInstant());
                activityInRange = auditLogRepository.countByOrganizationIdAndCreatedAtBetween(
                        orgId, window.fromInstant(), window.toInstant());
            } else {
                newEmpsInRange = snap.scopedActiveEmployees().stream()
                        .filter(e -> inRange(e.getCreatedAt(), window.fromInstant(), window.toInstant()))
                        .count();
                projectsInRange = snap.allProjects().stream()
                        .filter(p -> snap.visibleActiveProjectIds().contains(p.getId()))
                        .filter(p -> inRange(p.getCreatedAt(), window.fromInstant(), window.toInstant()))
                        .count();
                activityInRange = loadActivityItems(snap, window, null, null, null, null, 200).size();
            }
        } else {
            newEmpsInRange = snap.scopedActiveEmployees().size();
            invitesInRange = snap.permissions().isCanViewPendingInvitations() ? snap.validPendingInvitations().size() : 0;
            projectsInRange = snap.visibleActiveProjectIds().size();
            activityInRange = loadActivityItems(snap, window, null, null, null, null, 200).size();
        }

        return SummaryDto.builder()
                .totalEmployees(snap.scopedActiveEmployees().size())
                .activeEmployees(snap.scopedActiveEmployees().size())
                .pendingInvitations(snap.permissions().isCanViewPendingInvitations() ? snap.validPendingInvitations().size() : 0)
                .expiringInvitations(snap.permissions().isCanViewPendingInvitations() ? snap.expiringPendingInvitations().size() : 0)
                .unassignedEmployees(snap.permissions().isCanViewUnassignedEmployees() ? snap.unassignedActiveEmployees().size() : 0)
                .totalDepartments(snap.visibleDepartments().size())
                .activeDepartments(activeDepts)
                .totalTeams(snap.visibleTeams().size())
                .activeTeams(activeTeams)
                .activeProjects(snap.visibleActiveProjectIds().size())
                .assignedDepartmentEmployees(assignedCount)
                .totalTeamMemberships(totalTeamMemberships)
                .multiTeamEmployees(multiTeamEmps)
                .newEmployeesInRange(newEmpsInRange)
                .newEmployeesPreviousRange(newEmpsPrev)
                .invitationsSentInRange(invitesInRange)
                .projectsCreatedInRange(projectsInRange)
                .projectsCreatedPreviousRange(projectsPrev)
                .activityChangesInRange(activityInRange)
                .build();
    }

    private List<DepartmentOverviewRowDto> buildDepartmentRows(OrgSnapshot snap) {
        Map<UUID, List<Team>> teamsByDept = snap.visibleTeams().stream()
                .filter(t -> t.getDepartment() != null)
                .collect(Collectors.groupingBy(t -> t.getDepartment().getId()));
        boolean orgArchived = snap.permissions().isOrganizationArchived();

        return snap.visibleDepartments().stream().map(d -> {
            List<Team> deptTeams = teamsByDept.getOrDefault(d.getId(), List.of());
            int activeTeamCount = (int) deptTeams.stream()
                    .filter(t -> STATUS_ACTIVE.equalsIgnoreCase(t.getStatus()))
                    .count();
            int empCount = snap.activeMembersByDept().getOrDefault(d.getId(), Set.of()).size();
            int activeProjCount = snap.activeProjectsByDept().getOrDefault(d.getId(), Set.of()).size();
            String headName = resolveHeadName(d);
            UUID headEmpId = d.getHeadEmployee() != null ? d.getHeadEmployee().getId() : null;

            boolean canEdit = !orgArchived && accessService.canEditDepartment(snap.ctx(), d);
            boolean canArchive = !orgArchived && accessService.canArchiveDepartment(snap.ctx(), d);
            boolean canCreateTeam = !orgArchived && accessService.canCreateTeam(snap.ctx(), d);

            return DepartmentOverviewRowDto.builder()
                    .id(d.getId())
                    .name(d.getName())
                    .code(d.getDepartmentCode())
                    .category(d.getCategory())
                    .status(d.getStatus())
                    .visibility(d.getVisibility())
                    .icon(d.getIcon())
                    .coverImageUrl(d.getCoverImageUrl())
                    .headEmployeeId(headEmpId)
                    .headName(headName)
                    .headInitials(headName != null ? OrganizationAccessService.computeInitials(headName) : null)
                    .teamCount(deptTeams.size())
                    .activeTeamCount(activeTeamCount)
                    .employeeCount(empCount)
                    .activeProjectCount(activeProjCount)
                    .canEdit(canEdit)
                    .canManageEmployees(canEdit)
                    .canCreateTeam(canCreateTeam)
                    .canArchive(canArchive)
                    .detailUrl("/workspace/departments/" + d.getId())
                    .build();
        }).toList();
    }

    private List<TeamOverviewRowDto> buildTeamRows(OrgSnapshot snap) {
        boolean orgArchived = snap.permissions().isOrganizationArchived();

        return snap.visibleTeams().stream().map(t -> {
            Employee lead = t.getTeamLead();
            int memberCount = snap.activeMembersByTeam().getOrDefault(t.getId(), List.of()).size();
            int projectCount = snap.allProjectsByTeam().getOrDefault(t.getId(), Set.of()).size();
            int activeProjectCount = snap.activeProjectsByTeam().getOrDefault(t.getId(), Set.of()).size();

            boolean canEdit = !orgArchived && accessService.canEditTeam(snap.ctx(), t);
            boolean canManageMembers = !orgArchived && accessService.canManageTeamMembers(snap.ctx(), t);
            boolean canChangeLead = !orgArchived && accessService.canChangeTeamLead(snap.ctx(), t);
            boolean canArchive = !orgArchived && accessService.canArchiveTeam(snap.ctx(), t);

            return TeamOverviewRowDto.builder()
                    .id(t.getId())
                    .name(t.getName())
                    .code(t.getCode())
                    .category(t.getCategory())
                    .status(t.getStatus())
                    .visibility(t.getVisibility())
                    .icon(t.getIcon())
                    .logoUrl(t.getLogoUrl())
                    .departmentId(t.getDepartment() != null ? t.getDepartment().getId() : null)
                    .departmentName(t.getDepartment() != null ? t.getDepartment().getName() : "Unassigned")
                    .teamLeadId(lead != null ? lead.getId() : null)
                    .teamLeadName(lead != null ? lead.getFullName() : null)
                    .teamLeadInitials(lead != null ? resolveInitials(lead.getInitials(), lead.getFullName()) : null)
                    .memberCount(memberCount)
                    .projectCount(projectCount)
                    .activeProjectCount(activeProjectCount)
                    .canEdit(canEdit)
                    .canManageMembers(canManageMembers)
                    .canChangeLead(canChangeLead)
                    .canArchive(canArchive)
                    .detailUrl("/workspace/teams/" + t.getId())
                    .build();
        }).toList();
    }

    private List<DepartmentDistributionItemDto> buildDepartmentDistribution(OrgSnapshot snap) {
        List<Department> activeDepts = snap.visibleDepartments().stream()
                .filter(d -> STATUS_ACTIVE.equalsIgnoreCase(d.getStatus()))
                .toList();

        long totalAssignedAcrossVisible = activeDepts.stream()
                .mapToLong(d -> snap.activeMembersByDept().getOrDefault(d.getId(), Set.of()).size())
                .sum();
        Map<UUID, Integer> activeTeamCountByDept = snap.visibleTeams().stream()
                .filter(t -> STATUS_ACTIVE.equalsIgnoreCase(t.getStatus()) && t.getDepartment() != null)
                .collect(Collectors.groupingBy(t -> t.getDepartment().getId(), Collectors.collectingAndThen(Collectors.counting(), Long::intValue)));

        return activeDepts.stream()
                .map(d -> {
                    int count = snap.activeMembersByDept().getOrDefault(d.getId(), Set.of()).size();
                    double share = totalAssignedAcrossVisible > 0
                            ? Math.round(((count * 100.0) / totalAssignedAcrossVisible) * 10.0) / 10.0
                            : 0.0;
                    return DepartmentDistributionItemDto.builder()
                            .departmentId(d.getId())
                            .departmentName(d.getName())
                            .departmentCode(d.getDepartmentCode())
                            .employeeCount(count)
                            .sharePercent(share)
                            .activeTeamCount(activeTeamCountByDept.getOrDefault(d.getId(), 0))
                            .activeProjectCount(snap.activeProjectsByDept().getOrDefault(d.getId(), Set.of()).size())
                            .build();
                })
                .sorted(Comparator.comparingInt(DepartmentDistributionItemDto::getEmployeeCount).reversed()
                        .thenComparing(DepartmentDistributionItemDto::getDepartmentName))
                .toList();
    }

    private List<TeamDistributionItemDto> buildTeamDistribution(OrgSnapshot snap) {
        return snap.visibleTeams().stream()
                .filter(t -> STATUS_ACTIVE.equalsIgnoreCase(t.getStatus()))
                .map(t -> {
                    Employee lead = t.getTeamLead();
                    return TeamDistributionItemDto.builder()
                            .teamId(t.getId())
                            .teamName(t.getName())
                            .teamCode(t.getCode())
                            .departmentId(t.getDepartment() != null ? t.getDepartment().getId() : null)
                            .departmentName(t.getDepartment() != null ? t.getDepartment().getName() : "Unassigned")
                            .teamLeadName(lead != null ? lead.getFullName() : "Unassigned")
                            .teamLeadInitials(lead != null ? resolveInitials(lead.getInitials(), lead.getFullName()) : "--")
                            .memberCount(snap.activeMembersByTeam().getOrDefault(t.getId(), List.of()).size())
                            .projectCount(snap.allProjectsByTeam().getOrDefault(t.getId(), Set.of()).size())
                            .build();
                })
                .sorted(Comparator.comparingInt(TeamDistributionItemDto::getMemberCount).reversed()
                        .thenComparing(TeamDistributionItemDto::getTeamName))
                .toList();
    }

    private List<UnassignedEmployeeDto> buildUnassignedEmployeeDtos(OrgSnapshot snap) {
        Map<UUID, List<String>> teamNamesByEmp = new HashMap<>();
        for (Team t : snap.allTeams()) {
            for (TeamMember tm : snap.activeMembersByTeam().getOrDefault(t.getId(), List.of())) {
                teamNamesByEmp.computeIfAbsent(tm.getEmployee().getId(), k -> new ArrayList<>()).add(t.getName());
            }
        }

        return snap.unassignedActiveEmployees().stream()
                .map(e -> UnassignedEmployeeDto.builder()
                        .employeeId(e.getId())
                        .employeeIdNumber(e.getEmployeeIdNumber())
                        .fullName(e.getFullName())
                        .initials(resolveInitials(e.getInitials(), e.getFullName()))
                        .email(e.getEmail())
                        .jobTitle(e.getJobTitle())
                        .status(e.getStatus())
                        .joiningDate(e.getJoiningDate())
                        .teamNames(teamNamesByEmp.getOrDefault(e.getId(), List.of()))
                        .detailUrl("/workspace/employees/" + e.getId())
                        .build())
                .toList();
    }

    private List<AttentionItemDto> buildAttentionItemsFromSnapshot(OrgSnapshot snap) {
        List<AttentionItemDto> items = new ArrayList<>();
        List<Department> activeDepts = snap.visibleDepartments().stream()
                .filter(d -> STATUS_ACTIVE.equalsIgnoreCase(d.getStatus()))
                .toList();
        List<Team> activeTeams = snap.visibleTeams().stream()
                .filter(t -> STATUS_ACTIVE.equalsIgnoreCase(t.getStatus()))
                .toList();

        // Action required: Active teams missing lead or department, or lead not active/not in team's department
        long teamsMissingLead = activeTeams.stream()
                .filter(t -> t.getTeamLead() == null || !STATUS_ACTIVE.equalsIgnoreCase(t.getTeamLead().getStatus()))
                .count();
        if (teamsMissingLead > 0) {
            items.add(AttentionItemDto.builder()
                    .key("teams-without-lead")
                    .severity("ACTION_REQUIRED")
                    .title("Teams without eligible Team Lead")
                    .description(teamsMissingLead + " active team(s) need an active Team Lead from their department.")
                    .count(teamsMissingLead)
                    .actionLabel("Assign Lead")
                    .actionType("NAVIGATE")
                    .targetUrl("/workspace/teams")
                    .build());
        }

        long teamsMissingDept = activeTeams.stream().filter(t -> t.getDepartment() == null).count();
        if (teamsMissingDept > 0) {
            items.add(AttentionItemDto.builder()
                    .key("teams-without-department")
                    .severity("ACTION_REQUIRED")
                    .title("Teams without a department")
                    .description(teamsMissingDept + " active team(s) are not linked to an active department.")
                    .count(teamsMissingDept)
                    .actionLabel("Resolve Assignment")
                    .actionType("NAVIGATE")
                    .targetUrl("/workspace/teams")
                    .build());
        }

        // Needs attention: Unassigned active employees
        if (snap.permissions().isCanViewUnassignedEmployees() && !snap.unassignedActiveEmployees().isEmpty()) {
            long count = snap.unassignedActiveEmployees().size();
            items.add(AttentionItemDto.builder()
                    .key("unassigned-employees")
                    .severity("NEEDS_ATTENTION")
                    .title("Employees without primary department")
                    .description(count + " active employee(s) are unassigned to any primary department.")
                    .count(count)
                    .actionLabel("Assign Department")
                    .actionType(snap.permissions().isCanAssignDepartment() ? "MODAL_ASSIGN_DEPT" : "NAVIGATE")
                    .targetUrl("/pages/workspace/employees/employees.html")
                    .build());
        }

        // Needs attention: Active departments without Department Head
        long deptsWithoutHead = activeDepts.stream()
                .filter(d -> resolveHeadName(d) == null)
                .count();
        if (deptsWithoutHead > 0) {
            items.add(AttentionItemDto.builder()
                    .key("departments-without-head")
                    .severity("NEEDS_ATTENTION")
                    .title("Departments without Department Head")
                    .description(deptsWithoutHead + " active department(s) currently have no Department Head assigned.")
                    .count(deptsWithoutHead)
                    .actionLabel("Assign Head")
                    .actionType("NAVIGATE")
                    .targetUrl("/workspace/departments")
                    .build());
        }

        // Needs attention: Active teams with zero active members
        long teamsWithoutMembers = activeTeams.stream()
                .filter(t -> snap.activeMembersByTeam().getOrDefault(t.getId(), List.of()).isEmpty())
                .count();
        if (teamsWithoutMembers > 0) {
            items.add(AttentionItemDto.builder()
                    .key("teams-without-members")
                    .severity("NEEDS_ATTENTION")
                    .title("Teams with zero active members")
                    .description(teamsWithoutMembers + " active team(s) have no active team memberships yet.")
                    .count(teamsWithoutMembers)
                    .actionLabel("Add Members")
                    .actionType("NAVIGATE")
                    .targetUrl("/workspace/teams")
                    .build());
        }

        // Informational: Newly created / active departments without teams yet
        Map<UUID, Long> teamsPerDept = snap.visibleTeams().stream()
                .filter(t -> t.getDepartment() != null && STATUS_ACTIVE.equalsIgnoreCase(t.getStatus()))
                .collect(Collectors.groupingBy(t -> t.getDepartment().getId(), Collectors.counting()));
        long deptsWithoutTeams = activeDepts.stream()
                .filter(d -> teamsPerDept.getOrDefault(d.getId(), 0L) == 0L)
                .count();
        if (deptsWithoutTeams > 0) {
            items.add(AttentionItemDto.builder()
                    .key("departments-without-teams")
                    .severity("INFO")
                    .title("Departments without teams yet")
                    .description(deptsWithoutTeams + " active department(s) have 0 teams. Create teams when ready.")
                    .count(deptsWithoutTeams)
                    .actionLabel("Create Team")
                    .actionType(snap.permissions().isCanCreateTeam() ? "MODAL_CREATE_TEAM" : "NAVIGATE")
                    .targetUrl("/workspace/teams")
                    .build());
        }

        // Informational: Archived departments / teams
        long archivedCount = snap.visibleDepartments().stream().filter(d -> STATUS_ARCHIVED.equalsIgnoreCase(d.getStatus())).count()
                + snap.visibleTeams().stream().filter(t -> STATUS_ARCHIVED.equalsIgnoreCase(t.getStatus())).count();
        if (archivedCount > 0) {
            items.add(AttentionItemDto.builder()
                    .key("archived-records")
                    .severity("INFO")
                    .title("Archived organizational records")
                    .description(archivedCount + " archived department/team record(s) retained for history.")
                    .count(archivedCount)
                    .actionLabel("View Archived")
                    .actionType("NAVIGATE")
                    .targetUrl("/workspace/departments")
                    .build());
        }

        return items;
    }

    private List<ActivityItemDto> loadActivityItems(
            OrgSnapshot snap,
            DateWindow window,
            UUID employeeIdFilter,
            UUID departmentIdFilter,
            UUID teamIdFilter,
            String eventTypeFilter,
            int limit) {
        UUID orgId = snap.ctx().organization().getId();
        int fetchSize = Math.max(limit * 4, 1000);
        List<AuditLog> logs = (window.fromInstant() != null && window.toInstant() != null)
                ? auditLogRepository.findRecentWithActorBetween(
                orgId, window.fromInstant(), window.toInstant(), PageRequest.of(0, fetchSize))
                : auditLogRepository.findRecentWithActor(orgId, PageRequest.of(0, fetchSize));

        Map<UUID, Department> deptMap = snap.allDepartments().stream()
                .collect(Collectors.toMap(Department::getId, d -> d, (a, b) -> a));
        Map<UUID, Team> teamMap = snap.allTeams().stream()
                .collect(Collectors.toMap(Team::getId, t -> t, (a, b) -> a));
        Map<UUID, Employee> empMap = snap.allEmployees().stream()
                .collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Set<UUID> visibleDeptIds = snap.visibleDepartments().stream().map(Department::getId).collect(Collectors.toSet());
        Set<UUID> visibleTeamIds = snap.visibleTeams().stream().map(Team::getId).collect(Collectors.toSet());
        Set<UUID> scopedEmpIds = snap.scopedActiveEmployees().stream().map(Employee::getId).collect(Collectors.toSet());

        ZoneId zone = ZoneId.systemDefault();
        List<ActivityItemDto> result = new ArrayList<>();

        for (AuditLog log : logs) {
            if (!isAuditLogVisible(snap, visibleDeptIds, visibleTeamIds, scopedEmpIds, deptMap, teamMap, log)) {
                continue;
            }
            if (eventTypeFilter != null && !eventTypeFilter.isBlank() && !"ALL".equalsIgnoreCase(eventTypeFilter)
                    && !eventTypeFilter.equalsIgnoreCase(log.getAction())) {
                continue;
            }
            if (!matchesActivityFilters(log, teamMap, employeeIdFilter, departmentIdFilter, teamIdFilter)) {
                continue;
            }

            String entityType = log.getEntityType() != null ? log.getEntityType().toUpperCase(Locale.ROOT) : "WORKSPACE";
            UUID entityId = log.getEntityId();
            String targetName = resolveTargetName(entityType, entityId, deptMap, teamMap, empMap);
            String targetUrl = resolveTargetUrl(entityType, entityId);
            String actorName = log.getActorUser() != null && log.getActorUser().getFullName() != null
                    ? log.getActorUser().getFullName()
                    : (log.getActorEmail() != null ? log.getActorEmail() : "System");
            String details = resolveActivityDetails(log);
            String formattedTime = log.getCreatedAt() != null
                    ? log.getCreatedAt().atZone(zone).format(TS_FMT)
                    : "--";

            result.add(ActivityItemDto.builder()
                    .id(log.getId().toString())
                    .actionType(log.getAction())
                    .actionLabel(humanizeAction(log.getAction()))
                    .actorName(actorName)
                    .actorRole(log.getActorRole())
                    .targetType(entityType)
                    .targetId(entityId != null ? entityId.toString() : null)
                    .targetName(targetName)
                    .details(details)
                    .timestamp(log.getCreatedAt())
                    .formattedTime(formattedTime)
                    .targetUrl(targetUrl)
                    .build());

            if (result.size() >= limit) {
                break;
            }
        }
        return result;
    }

    private boolean isAuditLogVisible(
            OrgSnapshot snap,
            Set<UUID> visibleDeptIds,
            Set<UUID> visibleTeamIds,
            Set<UUID> scopedEmpIds,
            Map<UUID, Department> deptMap,
            Map<UUID, Team> teamMap,
            AuditLog log) {
        if (snap.roleScope().orgWideView()) {
            return true;
        }
        String entityType = log.getEntityType() != null ? log.getEntityType().toUpperCase(Locale.ROOT) : "";
        UUID id = log.getEntityId();
        if ("DEPARTMENT".equals(entityType)) {
            return id != null && visibleDeptIds.contains(id);
        }
        if ("TEAM".equals(entityType)) {
            if (id == null) return false;
            if (visibleTeamIds.contains(id)) return true;
            Team t = teamMap.get(id);
            return t != null && t.getDepartment() != null && visibleDeptIds.contains(t.getDepartment().getId());
        }
        if ("EMPLOYEE".equals(entityType)) {
            return id != null && scopedEmpIds.contains(id);
        }
        return false;
    }

    private boolean matchesActivityFilters(
            AuditLog log,
            Map<UUID, Team> teamMap,
            UUID employeeIdFilter,
            UUID departmentIdFilter,
            UUID teamIdFilter) {
        UUID entityId = log.getEntityId();
        String entityType = log.getEntityType() != null ? log.getEntityType().toUpperCase(Locale.ROOT) : "";
        if (employeeIdFilter != null && (!"EMPLOYEE".equals(entityType) || !Objects.equals(entityId, employeeIdFilter))) {
            // Also check afterJson / beforeJson containing the employee UUID string if recorded
            String needle = employeeIdFilter.toString();
            boolean mentioned = (log.getAfterJson() != null && log.getAfterJson().contains(needle))
                    || (log.getBeforeJson() != null && log.getBeforeJson().contains(needle));
            if (!mentioned) return false;
        }
        if (departmentIdFilter != null) {
            boolean direct = "DEPARTMENT".equals(entityType) && Objects.equals(entityId, departmentIdFilter);
            Team t = "TEAM".equals(entityType) && entityId != null ? teamMap.get(entityId) : null;
            boolean viaTeam = t != null && t.getDepartment() != null && Objects.equals(t.getDepartment().getId(), departmentIdFilter);
            boolean mentioned = log.getAfterJson() != null && log.getAfterJson().contains(departmentIdFilter.toString());
            if (!direct && !viaTeam && !mentioned) return false;
        }
        if (teamIdFilter != null && (!"TEAM".equals(entityType) || !Objects.equals(entityId, teamIdFilter))) {
            boolean mentioned = log.getAfterJson() != null && log.getAfterJson().contains(teamIdFilter.toString());
            if (!mentioned) return false;
        }
        return true;
    }

    // =========================================================================
    // Small Helpers
    // =========================================================================

    private record LeaderInfo(UUID employeeId, UUID userId, String fullName, String email, String jobTitle) {}

    private String resolveEmployeeEmail(Employee emp) {
        if (emp == null) return null;
        if (emp.getEmail() != null && !emp.getEmail().isBlank()) return emp.getEmail();
        return emp.getUser() != null ? emp.getUser().getEmail() : null;
    }

    private LeaderInfo resolveHeadInfo(Department d, List<Employee> allEmployees) {
        if (d == null) return null;
        if (d.getHeadEmployee() != null && d.getHeadEmployee().getFullName() != null) {
            Employee he = d.getHeadEmployee();
            return new LeaderInfo(
                    he.getId(),
                    he.getUser() != null ? he.getUser().getId() : (d.getDepartmentHead() != null ? d.getDepartmentHead().getId() : null),
                    he.getFullName(),
                    resolveEmployeeEmail(he),
                    he.getJobTitle());
        }
        if (d.getDepartmentHead() != null && d.getDepartmentHead().getFullName() != null) {
            User hu = d.getDepartmentHead();
            Employee matchedEmp = allEmployees.stream()
                    .filter(e -> e.getUser() != null && Objects.equals(e.getUser().getId(), hu.getId()))
                    .findFirst()
                    .orElse(null);
            return new LeaderInfo(
                    matchedEmp != null ? matchedEmp.getId() : null,
                    hu.getId(),
                    hu.getFullName(),
                    hu.getEmail(),
                    matchedEmp != null ? matchedEmp.getJobTitle() : "Department Head");
        }
        return null;
    }

    private List<LeaderContactDto> buildLeadershipContacts(OrgSnapshot snap) {
        List<LeaderContactDto> result = new ArrayList<>();
        Set<String> seenKeys = new LinkedHashSet<>();

        for (Team t : snap.visibleTeams()) {
            Employee lead = t.getTeamLead();
            if (lead == null || lead.getFullName() == null) continue;
            String key = "TEAM:" + t.getId() + ":" + lead.getId();
            if (!seenKeys.add(key)) continue;
            result.add(LeaderContactDto.builder()
                    .roleLabel("Team Lead")
                    .unitType("TEAM")
                    .unitId(t.getId())
                    .unitName(t.getName())
                    .employeeId(lead.getId())
                    .userId(lead.getUser() != null ? lead.getUser().getId() : null)
                    .fullName(lead.getFullName())
                    .initials(resolveInitials(lead.getInitials(), lead.getFullName()))
                    .email(resolveEmployeeEmail(lead))
                    .jobTitle(lead.getJobTitle() != null ? lead.getJobTitle() : "Team Lead")
                    .build());
        }

        for (Department d : snap.visibleDepartments()) {
            LeaderInfo head = resolveHeadInfo(d, snap.allEmployees());
            if (head == null || head.fullName() == null) continue;
            String key = "DEPT:" + d.getId() + ":" + (head.userId() != null ? head.userId() : head.employeeId());
            if (!seenKeys.add(key)) continue;
            result.add(LeaderContactDto.builder()
                    .roleLabel("Department Head")
                    .unitType("DEPARTMENT")
                    .unitId(d.getId())
                    .unitName(d.getName())
                    .employeeId(head.employeeId())
                    .userId(head.userId())
                    .fullName(head.fullName())
                    .initials(OrganizationAccessService.computeInitials(head.fullName()))
                    .email(head.email())
                    .jobTitle(head.jobTitle() != null ? head.jobTitle() : "Department Head")
                    .build());
        }
        return result;
    }

    private String resolveHeadName(Department d) {
        if (d.getHeadEmployee() != null && d.getHeadEmployee().getFullName() != null) {
            return d.getHeadEmployee().getFullName();
        }
        if (d.getDepartmentHead() != null && d.getDepartmentHead().getFullName() != null) {
            return d.getDepartmentHead().getFullName();
        }
        return null;
    }

    private String resolveOwnerDisplayName(Organization org, List<Employee> allEmployees) {
        List<OrganizationMembership> activeUsers = membershipRepository.findByOrganizationIdAndStatusWithUser(
                org.getId(), MembershipStatus.ACTIVE);
        return activeUsers.stream()
                .filter(m -> m.getRole() == MembershipRole.OWNER && m.getUser() != null)
                .map(m -> m.getUser().getFullName())
                .findFirst()
                .orElseGet(() -> allEmployees.stream().findFirst().map(Employee::getFullName).orElse("Organization Owner"));
    }

    private String resolveTargetName(
            String entityType,
            UUID entityId,
            Map<UUID, Department> deptMap,
            Map<UUID, Team> teamMap,
            Map<UUID, Employee> empMap) {
        if (entityId == null) return entityType;
        if ("DEPARTMENT".equals(entityType) && deptMap.containsKey(entityId)) {
            return deptMap.get(entityId).getName();
        }
        if ("TEAM".equals(entityType) && teamMap.containsKey(entityId)) {
            return teamMap.get(entityId).getName();
        }
        if ("EMPLOYEE".equals(entityType) && empMap.containsKey(entityId)) {
            return empMap.get(entityId).getFullName();
        }
        return entityType;
    }

    private String resolveTargetUrl(String entityType, UUID entityId) {
        if (entityId == null) return "/pages/activity/activity.html";
        return switch (entityType) {
            case "DEPARTMENT" -> "/workspace/departments/" + entityId;
            case "TEAM" -> "/workspace/teams/" + entityId;
            case "EMPLOYEE" -> "/workspace/employees/" + entityId;
            case "PROJECT" -> "/pages/projects/project-tabs/project-detail/project-detail.html?id=" + entityId;
            default -> "/pages/activity/activity.html";
        };
    }

    private String resolveActivityDetails(AuditLog log) {
        if (log.getReason() != null && !log.getReason().isBlank()) {
            return log.getReason().trim();
        }
        if (log.getAfterJson() != null && !log.getAfterJson().isBlank()) {
            String compact = log.getAfterJson().replaceAll("[\\{\\}\"]", "").replace(",", " · ").trim();
            return compact.length() > 140 ? compact.substring(0, 137) + "..." : compact;
        }
        return "";
    }

    private String humanizeAction(String action) {
        if (action == null || action.isBlank()) return "Updated record";
        return Arrays.stream(action.toLowerCase(Locale.ROOT).split("_"))
                .filter(s -> !s.isEmpty())
                .map(s -> Character.toUpperCase(s.charAt(0)) + s.substring(1))
                .collect(Collectors.joining(" "));
    }

    private String resolveInitials(String currentInitials, String fullName) {
        if (currentInitials != null && !currentInitials.isBlank()) {
            return currentInitials.trim().toUpperCase(Locale.ROOT);
        }
        return OrganizationAccessService.computeInitials(fullName);
    }

    private boolean matchesStructureSearch(String q, Department d, Team t, Employee emp) {
        if (q.isEmpty()) return true;
        return containsIgnoreCase(d.getName(), q)
                || containsIgnoreCase(d.getDepartmentCode(), q)
                || containsIgnoreCase(t.getName(), q)
                || containsIgnoreCase(t.getCode(), q)
                || containsIgnoreCase(emp.getFullName(), q)
                || containsIgnoreCase(emp.getJobTitle(), q)
                || containsIgnoreCase(emp.getEmail(), q);
    }

    private boolean containsIgnoreCase(String value, String needleLower) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needleLower);
    }

    private boolean inRange(Instant ts, Instant from, Instant to) {
        return ts != null && !ts.isBefore(from) && !ts.isAfter(to);
    }
}
