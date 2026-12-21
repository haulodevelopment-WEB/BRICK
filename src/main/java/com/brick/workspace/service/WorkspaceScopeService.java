package com.brick.workspace.service;

import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.employee.entity.Department;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.security.entity.OrgRole;
import com.brick.security.entity.RoleScopeAssignment;
import com.brick.security.entity.UserRoleAssignment;
import com.brick.security.repository.RoleScopeAssignmentRepository;
import com.brick.security.repository.UserRoleAssignmentRepository;
import com.brick.team.entity.Team;
import com.brick.team.repository.TeamRepository;
import com.brick.workspace.dto.WorkspaceScopeResponseDto;
import com.brick.workspace.dto.WorkspaceScopeResponseDto.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class WorkspaceScopeService {

    public static final String SCOPE_ORGANIZATION = "ORGANIZATION";
    public static final String SCOPE_DEPARTMENT = "DEPARTMENT";
    public static final String SCOPE_TEAM = "TEAM";
    public static final String SCOPE_SELF = "SELF";

    private static final String STATUS_ACTIVE = "ACTIVE";

    private final OrganizationAccessService accessService;
    private final DepartmentRepository departmentRepository;
    private final TeamRepository teamRepository;
    private final UserRoleAssignmentRepository userRoleAssignmentRepository;
    private final RoleScopeAssignmentRepository roleScopeAssignmentRepository;

    public record ResolvedWorkspaceScope(
            String accessLevel,
            String effectiveRoleLabel,
            boolean orgWideAllowed,
            String requestedScopeType,
            UUID selectedDepartmentId,
            UUID selectedTeamId,
            Set<UUID> authorizedDepartmentIds,
            Set<UUID> authorizedTeamIds
    ) {
        public boolean isSelfOnly() {
            return SCOPE_SELF.equals(requestedScopeType);
        }
    }

    private record ScopeAuthority(
            String accessLevel,
            String effectiveRoleLabel,
            boolean orgWideAllowed,
            Set<UUID> authorizedDepartmentIds,
            Set<UUID> authorizedTeamIds,
            List<Department> authorizedDepartments,
            List<Team> authorizedTeams,
            ScopeSelectionDto defaultScope
    ) {}

    @Transactional(readOnly = true)
    public WorkspaceScopeResponseDto getAvailableScopes() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        ScopeAuthority auth = computeAuthority(ctx);

        Map<UUID, List<TeamNodeDto>> teamsByDept = new LinkedHashMap<>();
        for (Team t : auth.authorizedTeams()) {
            if (t.getDepartment() == null) {
                continue;
            }
            teamsByDept.computeIfAbsent(t.getDepartment().getId(), k -> new ArrayList<>())
                    .add(TeamNodeDto.builder()
                            .id(t.getId())
                            .departmentId(t.getDepartment().getId())
                            .departmentName(t.getDepartment().getName())
                            .code(t.getCode())
                            .name(t.getName())
                            .build());
        }

        List<DepartmentNodeDto> deptNodes = auth.authorizedDepartments().stream()
                .map(d -> DepartmentNodeDto.builder()
                        .id(d.getId())
                        .name(d.getName())
                        .teams(teamsByDept.getOrDefault(d.getId(), List.of()))
                        .build())
                .toList();

        List<ScopeOptionDto> options = new ArrayList<>();
        if (auth.orgWideAllowed()) {
            options.add(ScopeOptionDto.builder()
                    .scopeType(SCOPE_ORGANIZATION)
                    .label("Entire Organization")
                    .build());
        }
        for (Department d : auth.authorizedDepartments()) {
            options.add(ScopeOptionDto.builder()
                    .scopeType(SCOPE_DEPARTMENT)
                    .departmentId(d.getId())
                    .label(d.getName())
                    .build());
            for (TeamNodeDto tn : teamsByDept.getOrDefault(d.getId(), List.of())) {
                options.add(ScopeOptionDto.builder()
                        .scopeType(SCOPE_TEAM)
                        .departmentId(d.getId())
                        .teamId(tn.getId())
                        .label(tn.getName())
                        .build());
            }
        }
        if (SCOPE_TEAM.equals(auth.accessLevel())) {
            // Team Lead might have teams without department node in options if dept list is empty
            for (Team t : auth.authorizedTeams()) {
                boolean exists = options.stream().anyMatch(o -> SCOPE_TEAM.equals(o.getScopeType()) && Objects.equals(o.getTeamId(), t.getId()));
                if (!exists) {
                    options.add(ScopeOptionDto.builder()
                            .scopeType(SCOPE_TEAM)
                            .departmentId(t.getDepartment() != null ? t.getDepartment().getId() : null)
                            .teamId(t.getId())
                            .label(t.getName())
                            .build());
                }
            }
        }
        if (SCOPE_SELF.equals(auth.accessLevel())) {
            options.add(ScopeOptionDto.builder()
                    .scopeType(SCOPE_SELF)
                    .label("My Workspace")
                    .build());
        }

        boolean canSelectDepartment = auth.orgWideAllowed() || auth.authorizedDepartments().size() > 1;
        boolean canSelectTeam = auth.orgWideAllowed()
                || SCOPE_DEPARTMENT.equals(auth.accessLevel())
                || auth.authorizedTeams().size() > 1;

        OrgRole assignedRole = resolveAssignedOrgRole(ctx);
        int assignedLevel = assignedRole != null && assignedRole.getAccessLevel() != null
                ? assignedRole.getAccessLevel() : 1;

        boolean canViewEmployees = !SCOPE_SELF.equals(auth.accessLevel())
                || accessService.hasModulePermission(ctx, OrganizationAccessService.MODULE_EMPLOYEES, OrganizationAccessService.ACTION_VIEW);
        boolean canViewDepartments = auth.orgWideAllowed()
                || SCOPE_DEPARTMENT.equals(auth.accessLevel())
                || assignedLevel >= 3;
        boolean canViewTeams = !SCOPE_SELF.equals(auth.accessLevel())
                || accessService.hasModulePermission(ctx, OrganizationAccessService.MODULE_TEAMS, OrganizationAccessService.ACTION_VIEW);
        boolean canManageRoles = ctx.role() == MembershipRole.OWNER
                || accessService.hasModulePermission(ctx, OrganizationAccessService.MODULE_PERMISSIONS, OrganizationAccessService.ACTION_EDIT);
        boolean canViewStructure = !SCOPE_SELF.equals(auth.accessLevel())
                || assignedLevel >= 2
                || ctx.role() == MembershipRole.MANAGER
                || ctx.role() == MembershipRole.ADMIN
                || ctx.role() == MembershipRole.OWNER;
        boolean canManageInvitations = ctx.role() == MembershipRole.OWNER
                || ctx.role() == MembershipRole.ADMIN
                || accessService.hasModulePermission(ctx, OrganizationAccessService.MODULE_EMPLOYEES, OrganizationAccessService.ACTION_CREATE);

        return WorkspaceScopeResponseDto.builder()
                .organizationId(ctx.organization().getId())
                .organizationName(ctx.organization().getName())
                .accessLevel(auth.accessLevel())
                .effectiveRoleLabel(auth.effectiveRoleLabel())
                .canSelectDepartment(canSelectDepartment)
                .canSelectTeam(canSelectTeam)
                .canViewEmployees(canViewEmployees)
                .canViewDepartments(canViewDepartments)
                .canViewTeams(canViewTeams)
                .canManageRoles(canManageRoles)
                .canViewStructure(canViewStructure)
                .canManageInvitations(canManageInvitations)
                .defaultScope(auth.defaultScope())
                .departments(deptNodes)
                .availableScopes(options)
                .build();
    }

    @Transactional(readOnly = true)
    public ResolvedWorkspaceScope validateRequestedScope(
            AccessContext ctx,
            String scopeType,
            UUID departmentId,
            UUID teamId
    ) {
        ScopeAuthority auth = computeAuthority(ctx);
        UUID orgId = ctx.organization().getId();

        String normalized = scopeType != null && !scopeType.isBlank()
                ? scopeType.trim().toUpperCase(Locale.ROOT)
                : null;
        if (normalized == null) {
            if (teamId != null) {
                normalized = SCOPE_TEAM;
            } else if (departmentId != null) {
                normalized = SCOPE_DEPARTMENT;
            } else {
                normalized = auth.defaultScope().getScopeType();
                departmentId = auth.defaultScope().getDepartmentId();
                teamId = auth.defaultScope().getTeamId();
            }
        }

        if (SCOPE_ORGANIZATION.equals(normalized)) {
            if (!auth.orgWideAllowed()) {
                throw new ForbiddenException("You do not have organization-wide workspace access");
            }
            return new ResolvedWorkspaceScope(
                    auth.accessLevel(), auth.effectiveRoleLabel(), true,
                    SCOPE_ORGANIZATION, null, null,
                    auth.authorizedDepartmentIds(), auth.authorizedTeamIds());
        }

        if (SCOPE_DEPARTMENT.equals(normalized)) {
            if (departmentId == null) {
                if (auth.authorizedDepartments().size() == 1) {
                    departmentId = auth.authorizedDepartments().get(0).getId();
                } else {
                    throw new BadRequestException("Department ID is required for department scope");
                }
            }
            Department dept = departmentRepository.findByIdAndOrganizationId(departmentId, orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Department not found"));
            if (!auth.orgWideAllowed() && !auth.authorizedDepartmentIds().contains(dept.getId())) {
                throw new ForbiddenException("You do not have access to this department scope");
            }
            return new ResolvedWorkspaceScope(
                    auth.accessLevel(), auth.effectiveRoleLabel(), auth.orgWideAllowed(),
                    SCOPE_DEPARTMENT, dept.getId(), null,
                    Set.of(dept.getId()), auth.authorizedTeamIds());
        }

        if (SCOPE_TEAM.equals(normalized)) {
            if (teamId == null) {
                if (auth.authorizedTeams().size() == 1) {
                    teamId = auth.authorizedTeams().get(0).getId();
                } else {
                    throw new BadRequestException("Team ID is required for team scope");
                }
            }
            Team team = teamRepository.findByIdAndOrganizationIdWithDetails(teamId, orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Team not found"));
            if (!STATUS_ACTIVE.equalsIgnoreCase(team.getStatus())) {
                throw new BadRequestException("Selected team is not active");
            }
            if (departmentId != null && (team.getDepartment() == null
                    || !Objects.equals(team.getDepartment().getId(), departmentId))) {
                throw new ForbiddenException("Selected team does not belong to the selected department");
            }
            if (!auth.orgWideAllowed() && !auth.authorizedTeamIds().contains(team.getId())) {
                throw new ForbiddenException("You do not have access to this team scope");
            }
            UUID resolvedDeptId = team.getDepartment() != null ? team.getDepartment().getId() : null;
            return new ResolvedWorkspaceScope(
                    auth.accessLevel(), auth.effectiveRoleLabel(), auth.orgWideAllowed(),
                    SCOPE_TEAM, resolvedDeptId, team.getId(),
                    resolvedDeptId != null ? Set.of(resolvedDeptId) : Set.of(),
                    Set.of(team.getId()));
        }

        if (SCOPE_SELF.equals(normalized)) {
            return new ResolvedWorkspaceScope(
                    auth.accessLevel(), auth.effectiveRoleLabel(), auth.orgWideAllowed(),
                    SCOPE_SELF, null, null, Set.of(), auth.authorizedTeamIds());
        }

        throw new BadRequestException("Unsupported workspace scopeType: " + scopeType);
    }

    private ScopeAuthority computeAuthority(AccessContext ctx) {
        UUID orgId = ctx.organization().getId();
        List<Department> allActiveDepts = departmentRepository.findByOrganizationIdWithDetails(orgId).stream()
                .filter(d -> STATUS_ACTIVE.equalsIgnoreCase(d.getStatus()))
                .toList();
        List<Team> allActiveTeams = teamRepository.findByOrganizationIdWithDetails(orgId).stream()
                .filter(t -> STATUS_ACTIVE.equalsIgnoreCase(t.getStatus()))
                .toList();

        OrgRole assignedRole = resolveAssignedOrgRole(ctx);
        String assignedCode = assignedRole != null && assignedRole.getCode() != null
                ? assignedRole.getCode().toUpperCase(Locale.ROOT) : "";
        String assignedScope = assignedRole != null && assignedRole.getAccessScope() != null
                ? assignedRole.getAccessScope().toUpperCase(Locale.ROOT) : "";
        String assignedName = assignedRole != null && assignedRole.getName() != null && !assignedRole.getName().isBlank()
                ? assignedRole.getName() : null;

        // 1. Organization Owner -> full org-wide scope
        if (ctx.role() == MembershipRole.OWNER) {
            Set<UUID> deptIds = collectIds(allActiveDepts.stream().map(Department::getId).toList());
            Set<UUID> teamIds = collectIds(allActiveTeams.stream().map(Team::getId).toList());
            return new ScopeAuthority(
                    SCOPE_ORGANIZATION,
                    "Organization Owner",
                    true,
                    deptIds,
                    teamIds,
                    allActiveDepts,
                    allActiveTeams,
                    ScopeSelectionDto.builder().scopeType(SCOPE_ORGANIZATION).label("Entire Organization").build()
            );
        }

        // 2. Organization Admin or custom role with ORGANIZATION access scope -> check V38 role scope assignments
        if (ctx.role() == MembershipRole.ADMIN || SCOPE_ORGANIZATION.equals(assignedScope)) {
            boolean canViewDepts = accessService.hasModulePermission(
                    ctx, OrganizationAccessService.MODULE_DEPARTMENTS, OrganizationAccessService.ACTION_VIEW);
            Set<UUID> v38DeptIds = new LinkedHashSet<>();
            Set<UUID> v38TeamIds = new LinkedHashSet<>();
            boolean hasUnrestrictedOrgRole = resolveV38AdminScope(ctx, v38DeptIds, v38TeamIds);
            String adminLabel = assignedName != null ? assignedName : "Organization Admin";

            if (canViewDepts && hasUnrestrictedOrgRole && v38DeptIds.isEmpty() && v38TeamIds.isEmpty()) {
                Set<UUID> deptIds = collectIds(allActiveDepts.stream().map(Department::getId).toList());
                Set<UUID> teamIds = collectIds(allActiveTeams.stream().map(Team::getId).toList());
                return new ScopeAuthority(
                        SCOPE_ORGANIZATION,
                        adminLabel,
                        true,
                        deptIds,
                        teamIds,
                        allActiveDepts,
                        allActiveTeams,
                        ScopeSelectionDto.builder().scopeType(SCOPE_ORGANIZATION).label("Entire Organization").build()
                );
            }
            if (!v38DeptIds.isEmpty() || !v38TeamIds.isEmpty()) {
                List<Department> scopedDepts = allActiveDepts.stream()
                        .filter(d -> v38DeptIds.contains(d.getId()))
                        .toList();
                List<Team> scopedTeams = allActiveTeams.stream()
                        .filter(t -> v38TeamIds.contains(t.getId())
                                || (t.getDepartment() != null && v38DeptIds.contains(t.getDepartment().getId())))
                        .toList();
                Set<UUID> deptIdSet = collectIds(scopedDepts.stream().map(Department::getId).toList());
                Set<UUID> teamIdSet = collectIds(scopedTeams.stream().map(Team::getId).toList());
                ScopeSelectionDto def = !scopedDepts.isEmpty()
                        ? ScopeSelectionDto.builder()
                                .scopeType(SCOPE_DEPARTMENT)
                                .departmentId(scopedDepts.get(0).getId())
                                .label(scopedDepts.get(0).getName())
                                .build()
                        : (!scopedTeams.isEmpty()
                                ? ScopeSelectionDto.builder()
                                        .scopeType(SCOPE_TEAM)
                                        .teamId(scopedTeams.get(0).getId())
                                        .departmentId(scopedTeams.get(0).getDepartment() != null ? scopedTeams.get(0).getDepartment().getId() : null)
                                        .label(scopedTeams.get(0).getName())
                                        .build()
                                : ScopeSelectionDto.builder().scopeType(SCOPE_SELF).label("My Workspace").build());
                String lvl = !scopedDepts.isEmpty() ? SCOPE_DEPARTMENT : (!scopedTeams.isEmpty() ? SCOPE_TEAM : SCOPE_SELF);
                return new ScopeAuthority(lvl, adminLabel, false, deptIdSet, teamIdSet, scopedDepts, scopedTeams, def);
            }
        }

        // 3. Department Head (led departments + all active teams in those departments)
        List<Department> ledDepts = allActiveDepts.stream()
                .filter(d -> accessService.isDepartmentLeader(ctx, d))
                .toList();
        if (!ledDepts.isEmpty()) {
            Set<UUID> ledDeptIds = collectIds(ledDepts.stream().map(Department::getId).toList());
            List<Team> deptTeams = allActiveTeams.stream()
                    .filter(t -> t.getDepartment() != null && ledDeptIds.contains(t.getDepartment().getId()))
                    .toList();
            Set<UUID> teamIds = collectIds(deptTeams.stream().map(Team::getId).toList());
            Department primaryDept = ledDepts.get(0);
            return new ScopeAuthority(
                    SCOPE_DEPARTMENT,
                    "Department Head",
                    false,
                    ledDeptIds,
                    teamIds,
                    ledDepts,
                    deptTeams,
                    ScopeSelectionDto.builder()
                            .scopeType(SCOPE_DEPARTMENT)
                            .departmentId(primaryDept.getId())
                            .label(primaryDept.getName())
                            .build()
            );
        }
        if ("DEPARTMENT_HEAD".equals(assignedCode) || SCOPE_DEPARTMENT.equals(assignedScope)) {
            return new ScopeAuthority(
                    SCOPE_SELF,
                    assignedName != null ? assignedName : "Department Head",
                    false,
                    Set.of(),
                    Set.of(),
                    List.of(),
                    List.of(),
                    ScopeSelectionDto.builder().scopeType(SCOPE_SELF).label("My Workspace").build()
            );
        }

        // 4. Team Lead (led teams only)
        List<Team> ledTeams = allActiveTeams.stream()
                .filter(t -> accessService.isTeamLeader(ctx, t))
                .toList();
        if (!ledTeams.isEmpty()) {
            Set<UUID> ledTeamIds = collectIds(ledTeams.stream().map(Team::getId).toList());
            Team primaryTeam = ledTeams.get(0);
            UUID deptId = primaryTeam.getDepartment() != null ? primaryTeam.getDepartment().getId() : null;
            return new ScopeAuthority(
                    SCOPE_TEAM,
                    "Team Lead",
                    false,
                    Set.of(),
                    ledTeamIds,
                    List.of(),
                    ledTeams,
                    ScopeSelectionDto.builder()
                            .scopeType(SCOPE_TEAM)
                            .departmentId(deptId)
                            .teamId(primaryTeam.getId())
                            .label(primaryTeam.getName())
                            .build()
            );
        }
        if ("TEAM_LEAD".equals(assignedCode) || "ASSIGNED_TEAM".equals(assignedScope)) {
            return new ScopeAuthority(
                    SCOPE_SELF,
                    assignedName != null ? assignedName : "Team Lead",
                    false,
                    Set.of(),
                    Set.of(),
                    List.of(),
                    List.of(),
                    ScopeSelectionDto.builder().scopeType(SCOPE_SELF).label("My Workspace").build()
            );
        }

        // 5. Employee / Member (SELF scope)
        return new ScopeAuthority(
                SCOPE_SELF,
                assignedName != null ? assignedName : "Employee",
                false,
                Set.of(),
                Set.of(),
                List.of(),
                List.of(),
                ScopeSelectionDto.builder().scopeType(SCOPE_SELF).label("My Workspace").build()
        );
    }

    private OrgRole resolveAssignedOrgRole(AccessContext ctx) {
        List<UserRoleAssignment> assignments = userRoleAssignmentRepository
                .findActiveByOrganizationIdAndUserId(ctx.organization().getId(), ctx.user().getId());
        if (assignments.isEmpty()) {
            return null;
        }
        OrgRole role = assignments.get(0).getRole();
        if (role != null && STATUS_ACTIVE.equalsIgnoreCase(role.getStatus())) {
            return role;
        }
        return null;
    }

    private boolean resolveV38AdminScope(AccessContext ctx, Set<UUID> deptIds, Set<UUID> teamIds) {
        List<UserRoleAssignment> assignments = userRoleAssignmentRepository
                .findActiveByOrganizationIdAndUserId(ctx.organization().getId(), ctx.user().getId());
        if (assignments.isEmpty()) {
            return true;
        }
        boolean orgWide = false;
        for (UserRoleAssignment ura : assignments) {
            OrgRole role = ura.getRole();
            if (role == null || !STATUS_ACTIVE.equalsIgnoreCase(role.getStatus())) {
                continue;
            }
            String accessScope = role.getAccessScope() != null ? role.getAccessScope().toUpperCase(Locale.ROOT) : "PERSONAL";
            List<RoleScopeAssignment> scopeRows = roleScopeAssignmentRepository.findByRoleIdOrderByCreatedAtAsc(role.getId());
            if ("ORGANIZATION".equals(accessScope) && scopeRows.isEmpty()) {
                orgWide = true;
            }
            for (RoleScopeAssignment row : scopeRows) {
                if ("ORGANIZATION".equalsIgnoreCase(row.getScopeType())) {
                    orgWide = true;
                } else if ("DEPARTMENT".equalsIgnoreCase(row.getScopeType()) && row.getScopeResourceId() != null) {
                    deptIds.add(row.getScopeResourceId());
                } else if (("TEAM".equalsIgnoreCase(row.getScopeType()) || "ASSIGNED_TEAM".equalsIgnoreCase(row.getScopeType()))
                        && row.getScopeResourceId() != null) {
                    teamIds.add(row.getScopeResourceId());
                }
            }
        }
        return orgWide;
    }

    private static Set<UUID> collectIds(List<UUID> ids) {
        return new LinkedHashSet<>(ids);
    }
}
