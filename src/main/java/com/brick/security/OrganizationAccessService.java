package com.brick.security;

import com.brick.activity.entity.ActivityEvent;
import com.brick.activity.service.AuditLogService;
import com.brick.calendar.entity.CalendarEvent;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.UnauthorizedException;
import com.brick.department.repository.DepartmentHeadAssignmentRepository;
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
import com.brick.project.entity.ProjectAccessGrant;
import com.brick.project.entity.ProjectDocument;
import com.brick.project.entity.ProjectDocumentAccess;
import com.brick.project.entity.ProjectDocumentCollaborator;
import com.brick.project.entity.ProjectMember;
import com.brick.project.entity.ProjectTaskAccess;
import com.brick.project.entity.ProjectTeamAssignment;
import com.brick.project.repository.ProjectAccessGrantRepository;
import com.brick.project.repository.ProjectDocumentAccessRepository;
import com.brick.project.repository.ProjectDocumentCollaboratorRepository;
import com.brick.project.repository.ProjectMemberRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.project.repository.ProjectTaskAccessRepository;
import com.brick.project.repository.ProjectTeamAssignmentRepository;
import com.brick.security.entity.OrgRole;
import com.brick.security.entity.OrgRolePermission;
import com.brick.security.entity.RoleScopeAssignment;
import com.brick.security.entity.UserRoleAssignment;
import com.brick.security.repository.OrgRolePermissionRepository;
import com.brick.security.repository.OrgRoleRepository;
import com.brick.security.repository.RoleScopeAssignmentRepository;
import com.brick.security.repository.UserRoleAssignmentRepository;
import com.brick.settings.entity.ManagerScopeAssignment;
import com.brick.settings.entity.ManagerScopeType;
import com.brick.settings.entity.PermissionOverrideEffect;
import com.brick.settings.entity.RolePermission;
import com.brick.settings.entity.UserPermissionOverride;
import com.brick.settings.repository.ManagerScopeAssignmentRepository;
import com.brick.settings.repository.RolePermissionRepository;
import com.brick.settings.repository.UserPermissionOverrideRepository;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskLinkedDocument;
import com.brick.task.repository.TaskLinkedDocumentRepository;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamMember;
import com.brick.team.entity.TeamPermission;
import com.brick.team.repository.TeamLeadAssignmentRepository;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamPermissionRepository;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Centralized authentication, tenant-isolation, employee-user linkage,
 * and RBAC + operational leadership permission enforcement service.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class OrganizationAccessService {

    public static final String MODULE_ORGANIZATION = HierarchyRoleTemplateCatalog.MODULE_ORGANIZATION;
    public static final String MODULE_DEPARTMENTS = HierarchyRoleTemplateCatalog.MODULE_DEPARTMENTS;
    public static final String MODULE_TEAMS = HierarchyRoleTemplateCatalog.MODULE_TEAMS;
    public static final String MODULE_TEAM = "Team";
    public static final String MODULE_EMPLOYEES = HierarchyRoleTemplateCatalog.MODULE_EMPLOYEES;
    public static final String MODULE_PROJECTS = HierarchyRoleTemplateCatalog.MODULE_PROJECTS;
    public static final String MODULE_TASKS = HierarchyRoleTemplateCatalog.MODULE_TASKS;
    public static final String MODULE_CALENDAR = HierarchyRoleTemplateCatalog.MODULE_CALENDAR;
    public static final String MODULE_ATTENDANCE = HierarchyRoleTemplateCatalog.MODULE_ATTENDANCE;
    public static final String MODULE_LEAVE = HierarchyRoleTemplateCatalog.MODULE_LEAVE;
    public static final String MODULE_INSIGHTS = HierarchyRoleTemplateCatalog.MODULE_INSIGHTS;
    public static final String MODULE_REPORTS = HierarchyRoleTemplateCatalog.MODULE_REPORTS;
    public static final String MODULE_PERMISSIONS = HierarchyRoleTemplateCatalog.MODULE_PERMISSIONS;
    public static final String MODULE_SETTINGS = HierarchyRoleTemplateCatalog.MODULE_SETTINGS;
    public static final String MODULE_DOCUMENTS = HierarchyRoleTemplateCatalog.MODULE_DOCUMENTS;

    public static final String ACTION_VIEW = "VIEW";
    public static final String ACTION_CREATE = "CREATE";
    public static final String ACTION_EDIT = "EDIT";
    public static final String ACTION_DELETE = "DELETE";

    private static final String VISIBILITY_RESTRICTED = "RESTRICTED";
    private static final String STATUS_ACTIVE = "ACTIVE";

    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final RolePermissionRepository rolePermissionRepository;
    private final ManagerScopeAssignmentRepository managerScopeAssignmentRepository;
    private final UserPermissionOverrideRepository userPermissionOverrideRepository;
    private final DepartmentMemberRepository departmentMemberRepository;
    private final DepartmentHeadAssignmentRepository departmentHeadAssignmentRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final TeamLeadAssignmentRepository teamLeadAssignmentRepository;
    private final TeamPermissionRepository teamPermissionRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final ProjectTeamAssignmentRepository projectTeamAssignmentRepository;
    private final ProjectAccessGrantRepository projectAccessGrantRepository;
    private final ProjectTaskAccessRepository projectTaskAccessRepository;
    private final ProjectDocumentAccessRepository projectDocumentAccessRepository;
    private final ProjectDocumentCollaboratorRepository projectDocumentCollaboratorRepository;
    private final TaskLinkedDocumentRepository taskLinkedDocumentRepository;
    private final UserRoleAssignmentRepository userRoleAssignmentRepository;
    private final OrgRoleRepository orgRoleRepository;
    private final OrgRolePermissionRepository orgRolePermissionRepository;
    private final RoleScopeAssignmentRepository roleScopeAssignmentRepository;
    private final AuditLogService auditLogService;

    public record ManagerScopeSnapshot(
            boolean orgWide,
            Set<UUID> departmentIds,
            Set<UUID> teamIds,
            Set<UUID> projectIds,
            boolean canManageWork,
            boolean canApproveRequests,
            boolean canViewAttendance
    ) {
        public static ManagerScopeSnapshot empty() {
            return new ManagerScopeSnapshot(false, Set.of(), Set.of(), Set.of(), false, false, false);
        }

        public boolean hasAnyScope() {
            return orgWide || !departmentIds.isEmpty() || !teamIds.isEmpty() || !projectIds.isEmpty();
        }
    }

    public record AccessContext(
            Organization organization,
            User user,
            OrganizationMembership membership,
            MembershipRole role,
            Employee employee
    ) {}

    @Transactional(readOnly = true)
    public boolean isUserSessionAccountActive(UUID userId, UUID activeOrgId) {
        if (userId == null) {
            return true;
        }
        Optional<User> userOpt = userRepository.findById(userId);
        if (userOpt.isEmpty()) {
            return true;
        }
        User user = userOpt.get();
        if (user.getStatus() != UserStatus.ACTIVE) {
            return false;
        }
        if (activeOrgId != null) {
            Optional<OrganizationMembership> mOpt = membershipRepository.findByOrganizationIdAndUserId(activeOrgId, userId);
            if (mOpt.isPresent() && mOpt.get().getStatus() != MembershipStatus.ACTIVE) {
                return false;
            }
            Optional<Employee> empOpt = employeeRepository.findByOrganizationIdAndUserId(activeOrgId, userId);
            if (empOpt.isPresent()) {
                String empStatus = empOpt.get().getStatus();
                if ("SUSPENDED".equalsIgnoreCase(empStatus) || "DEACTIVATED".equalsIgnoreCase(empStatus)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Transactional(readOnly = true)
    public AccessContext requireAuthenticatedContext() {
        CustomUserDetails principal = SecurityUtils.getRequiredAuthenticatedUser();
        UUID orgId = principal.getActiveOrganizationId();
        if (orgId == null) {
            throw new UnauthorizedException("User has no active organization");
        }
        Organization org = organizationRepository.findById(orgId)
                .orElseThrow(() -> new UnauthorizedException("Active organization not found: " + orgId));
        if (org.getStatus() != OrganizationStatus.ACTIVE) {
            throw new ForbiddenException("Active organization is suspended or inactive");
        }

        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new UnauthorizedException("Authenticated user not found"));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException("User account is not active");
        }

        OrganizationMembership membership = membershipRepository.findByOrganizationIdAndUserId(orgId, user.getId())
                .orElseThrow(() -> new ForbiddenException("User does not belong to the active organization"));
        if (membership.getStatus() != MembershipStatus.ACTIVE) {
            throw new ForbiddenException("Organization membership is not active");
        }

        Employee employee = employeeRepository.findByOrganizationIdAndUserId(orgId, user.getId())
                .orElse(null);

        return new AccessContext(org, user, membership, membership.getRole(), employee);
    }

    @Transactional(readOnly = true)
    public Optional<AccessContext> findContextForUser(Organization org, User user) {
        if (org == null || org.getStatus() != OrganizationStatus.ACTIVE
                || user == null || user.getStatus() != UserStatus.ACTIVE) {
            return Optional.empty();
        }
        Optional<OrganizationMembership> membershipOpt = membershipRepository
                .findByOrganizationIdAndUserId(org.getId(), user.getId());
        if (membershipOpt.isEmpty() || membershipOpt.get().getStatus() != MembershipStatus.ACTIVE) {
            return Optional.empty();
        }
        Employee employee = employeeRepository.findByOrganizationIdAndUserId(org.getId(), user.getId())
                .orElse(null);
        return Optional.of(new AccessContext(org, user, membershipOpt.get(), membershipOpt.get().getRole(), employee));
    }

    /**
     * Resolves an Employee by employeeId OR an active org User ID (provisioning and linking an
     * Employee record when selecting a registered user who does not yet have a roster row).
     */
    @Transactional
    public Employee resolveOrProvisionEmployee(Organization org, UUID employeeOrUserId, String label) {
        if (employeeOrUserId == null) {
            throw new BadRequestException(label + " is required");
        }

        Optional<Employee> byEmpId = employeeRepository.findByIdAndOrganizationId(employeeOrUserId, org.getId());
        if (byEmpId.isPresent()) {
            return byEmpId.get();
        }

        Optional<OrganizationMembership> memberOpt = membershipRepository.findByOrganizationIdAndUserId(org.getId(), employeeOrUserId);
        if (memberOpt.isPresent() && memberOpt.get().getStatus() == MembershipStatus.ACTIVE) {
            return ensureEmployeeForUser(org, memberOpt.get().getUser(), memberOpt.get().getRole());
        }

        throw new BadRequestException(label + " does not belong to this organization");
    }

    @Transactional
    public Employee ensureEmployeeForUser(Organization org, User user, MembershipRole orgRole) {
        Optional<Employee> existingByUser = employeeRepository.findByOrganizationIdAndUserId(org.getId(), user.getId());
        if (existingByUser.isPresent()) {
            return existingByUser.get();
        }

        Optional<Employee> existingByEmail = employeeRepository.findByOrganizationIdAndEmailIgnoreCase(
                org.getId(), user.getEmail());
        if (existingByEmail.isPresent()) {
            Employee emp = existingByEmail.get();
            if (emp.getUser() == null) {
                emp.setUser(user);
                return employeeRepository.save(emp);
            }
            return emp;
        }

        String roleTitle = switch (orgRole != null ? orgRole : MembershipRole.MEMBER) {
            case OWNER -> "Owner";
            case ADMIN -> "Organisation Admin";
            case MANAGER -> "Manager";
            case MEMBER -> "Employee";
        };
        String jobTitle = switch (orgRole != null ? orgRole : MembershipRole.MEMBER) {
            case OWNER -> "Organization Owner";
            case ADMIN -> "Workspace Administrator";
            case MANAGER -> "Team Manager";
            case MEMBER -> "Team Member";
        };

        long count = employeeRepository.countByOrganizationId(org.getId());
        String uniqueIdCode = "MEMBER-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Employee created = Employee.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .user(user)
                .employeeIdNumber(uniqueIdCode)
                .fullName(user.getFullName())
                .initials(computeInitials(user.getFullName()))
                .email(user.getEmail().trim().toLowerCase())
                .jobTitle(jobTitle)
                .departmentName("Unassigned")
                .companyName(org.getName() != null ? org.getName() : "Workspace")
                .roleTitle(roleTitle)
                .employmentType("Full-time")
                .workLocation("Remote")
                .joiningDate(LocalDate.now())
                .status(STATUS_ACTIVE)
                .sortOrder((int) count + 1)
                .build();
        try {
            return employeeRepository.saveAndFlush(created);
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            return employeeRepository.findByOrganizationIdAndUserId(org.getId(), user.getId())
                    .or(() -> employeeRepository.findByOrganizationIdAndEmailIgnoreCase(org.getId(), user.getEmail()))
                    .orElseThrow(() -> ex);
        }
    }

    /**
     * Collects all selectable active candidates (existing active Employees plus active Users not yet rostered).
     */
    public List<CandidateEmployee> listSelectableCandidates(Organization org) {
        List<Employee> employees = employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(org.getId());
        Set<UUID> linkedUserIds = new HashSet<>();
        List<CandidateEmployee> candidates = new ArrayList<>();

        for (Employee e : employees) {
            if (!STATUS_ACTIVE.equalsIgnoreCase(e.getStatus())) {
                continue;
            }
            if (e.getUser() != null) {
                linkedUserIds.add(e.getUser().getId());
            }
            candidates.add(new CandidateEmployee(
                    e.getId(),
                    e.getUser() != null ? e.getUser().getId() : null,
                    e.getFullName(),
                    e.getInitials(),
                    e.getJobTitle(),
                    e.getEmail(),
                    e.getDepartment() != null ? e.getDepartment().getId() : null,
                    e.getDepartment() != null ? e.getDepartment().getName() : e.getDepartmentName(),
                    e.getCardTheme(),
                    e.getStatus()
            ));
        }

        List<OrganizationMembership> activeUsers = membershipRepository.findByOrganizationIdAndStatusWithUser(
                org.getId(), MembershipStatus.ACTIVE);
        for (OrganizationMembership m : activeUsers) {
            User u = m.getUser();
            if (u != null && u.getStatus() == UserStatus.ACTIVE && !linkedUserIds.contains(u.getId())) {
                String title = m.getRole() == MembershipRole.OWNER ? "Organization Owner"
                        : m.getRole() == MembershipRole.ADMIN ? "Workspace Admin"
                        : m.getRole() == MembershipRole.MANAGER ? "Manager" : "Member";
                candidates.add(new CandidateEmployee(
                        u.getId(),
                        u.getId(),
                        u.getFullName(),
                        computeInitials(u.getFullName()),
                        title,
                        u.getEmail(),
                        null,
                        "Unassigned",
                        "lavender",
                        STATUS_ACTIVE
                ));
            }
        }
        return candidates;
    }

    /**
     * Returns selectable candidates filtered strictly to what the caller is permitted to view.
     */
    @Transactional(readOnly = true)
    public List<CandidateEmployee> listSelectableCandidates(AccessContext ctx) {
        if (ctx == null || ctx.organization() == null) {
            return List.of();
        }
        if (ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN) {
            return listSelectableCandidates(ctx.organization());
        }
        List<CandidateEmployee> all = listSelectableCandidates(ctx.organization());
        Map<UUID, Employee> empById = new HashMap<>();
        for (Employee e : employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(ctx.organization().getId())) {
            empById.put(e.getId(), e);
        }
        boolean includeUnrostered = ctx.role() == MembershipRole.MANAGER && loadManagerScope(ctx).orgWide();
        List<CandidateEmployee> visible = new ArrayList<>();
        for (CandidateEmployee c : all) {
            Employee emp = empById.get(c.id());
            if (emp != null) {
                if (canViewEmployee(ctx, emp)) {
                    visible.add(c);
                }
            } else if (includeUnrostered) {
                visible.add(c);
            }
        }
        return visible;
    }

    public record CandidateEmployee(
            UUID id,
            UUID userId,
            String name,
            String initials,
            String jobTitle,
            String email,
            UUID departmentId,
            String departmentName,
            String cardTheme,
            String status
    ) {}

    // =========================================================================
    // Granular Permission Evaluation (Org Role + Overrides + Scopes)
    // =========================================================================

    @Transactional(readOnly = true)
    public boolean hasModulePermission(Organization org, MembershipRole role, String moduleName, String action) {
        if (role == MembershipRole.OWNER) {
            return true;
        }
        String canonicalMod = HierarchyRoleTemplateCatalog.normalizeModuleName(moduleName);
        String roleCode = switch (role) {
            case ADMIN -> HierarchyRoleTemplateCatalog.ROLE_ADMIN;
            case MANAGER -> HierarchyRoleTemplateCatalog.ROLE_MANAGER;
            case MEMBER -> HierarchyRoleTemplateCatalog.ROLE_MEMBER;
            case OWNER -> HierarchyRoleTemplateCatalog.ROLE_OWNER;
        };

        String v38RoleCode = switch (role) {
            case ADMIN -> "ORG_ADMIN";
            case MANAGER -> "TEAM_LEAD";
            case MEMBER -> "EMPLOYEE";
            case OWNER -> "ORG_OWNER";
        };
        Optional<OrgRole> v38RoleOpt = orgRoleRepository.findByOrganizationIdAndCodeIgnoreCase(org.getId(), v38RoleCode);
        if (v38RoleOpt.isPresent()) {
            List<String> needed = mapModuleActionToV38PermissionCodes(canonicalMod, toBaseCrudActionSafe(action));
            if (!needed.isEmpty()) {
                Set<String> granted = orgRolePermissionRepository.findByRoleIdIn(List.of(v38RoleOpt.get().getId()))
                        .stream()
                        .map(OrgRolePermission::getPermissionCode)
                        .collect(Collectors.toSet());
                return needed.stream().anyMatch(granted::contains);
            }
        }

        Optional<Boolean> explicit = findRoleTemplateFlag(org, roleCode, canonicalMod, action);
        if (explicit.isPresent()) {
            return explicit.get();
        }

        return HierarchyRoleTemplateCatalog.defaultActionAllowed(roleCode, canonicalMod, action);
    }

    @Transactional(readOnly = true)
    public boolean hasModulePermission(AccessContext ctx, String moduleName, String action) {
        return hasModulePermission(ctx, moduleName, action, PermissionScopeType.BUSINESS_UNIT, null);
    }

    @Transactional(readOnly = true)
    public boolean hasModulePermission(
            AccessContext ctx,
            String moduleName,
            String action,
            PermissionScopeType scopeType,
            UUID scopeId) {
        if (ctx == null || ctx.organization() == null || ctx.user() == null) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        String canonicalMod = HierarchyRoleTemplateCatalog.normalizeModuleName(moduleName);
        PermissionScopeType effectiveScope = scopeType != null ? scopeType : PermissionScopeType.BUSINESS_UNIT;
        Optional<Boolean> overrideFlag = evaluateUserOverride(
                ctx.organization().getId(), ctx.user().getId(), canonicalMod, action, effectiveScope, scopeId);
        if (overrideFlag.isPresent()) {
            return overrideFlag.get();
        }
        String crudAction = toBaseCrudActionSafe(action);
        Optional<Boolean> v38Flag = evaluateV38RolePermission(ctx, canonicalMod, crudAction, effectiveScope, scopeId);
        if (v38Flag.isPresent()) {
            return v38Flag.get();
        }
        return hasModulePermission(ctx.organization(), ctx.role(), canonicalMod, crudAction);
    }

    private Optional<Boolean> evaluateV38RolePermission(
            AccessContext ctx,
            String canonicalMod,
            String crudAction,
            PermissionScopeType scopeType,
            UUID scopeId) {
        if (ctx == null || ctx.organization() == null || ctx.user() == null) {
            return Optional.empty();
        }
        List<UserRoleAssignment> assignments = userRoleAssignmentRepository
                .findActiveByOrganizationIdAndUserId(ctx.organization().getId(), ctx.user().getId());
        if (assignments.isEmpty()) {
            return Optional.empty();
        }
        List<String> neededCodes = mapModuleActionToV38PermissionCodes(canonicalMod, crudAction);
        if (neededCodes.isEmpty()) {
            return Optional.empty();
        }
        List<UUID> roleIds = assignments.stream()
                .map(UserRoleAssignment::getRole)
                .filter(Objects::nonNull)
                .filter(r -> STATUS_ACTIVE.equalsIgnoreCase(r.getStatus()))
                .map(OrgRole::getId)
                .toList();
        if (roleIds.isEmpty()) {
            return Optional.empty();
        }
        List<OrgRolePermission> rolePerms = orgRolePermissionRepository.findByRoleIdIn(roleIds);
        Set<UUID> permittingRoleIds = new HashSet<>();
        for (OrgRolePermission rp : rolePerms) {
            if (rp.getPermissionCode() != null && neededCodes.contains(rp.getPermissionCode())) {
                permittingRoleIds.add(rp.getRole().getId());
            }
        }
        if (permittingRoleIds.isEmpty()) {
            return Optional.of(false);
        }
        if (scopeType == PermissionScopeType.BUSINESS_UNIT && scopeId == null) {
            return Optional.of(true);
        }
        for (UserRoleAssignment ura : assignments) {
            OrgRole role = ura.getRole();
            if (role == null || !permittingRoleIds.contains(role.getId())) {
                continue;
            }
            if (v38RoleScopeMatches(ctx, role, scopeType, scopeId)) {
                return Optional.of(true);
            }
        }
        return Optional.of(false);
    }

    private boolean v38RoleScopeMatches(
            AccessContext ctx,
            OrgRole role,
            PermissionScopeType checkScope,
            UUID scopeId) {
        String accessScope = role.getAccessScope() != null ? role.getAccessScope().toUpperCase(Locale.ROOT) : "PERSONAL";
        if ("ORGANIZATION".equals(accessScope)) {
            List<RoleScopeAssignment> scopeRows = roleScopeAssignmentRepository.findByRoleIdOrderByCreatedAtAsc(role.getId());
            if (scopeRows.isEmpty()) {
                return true;
            }
            return scopeRows.stream().anyMatch(rs -> matchesRoleScopeRow(ctx, rs, checkScope, scopeId));
        }
        if (scopeId == null || checkScope == PermissionScopeType.BUSINESS_UNIT) {
            return true;
        }
        List<RoleScopeAssignment> scopeRows = roleScopeAssignmentRepository.findByRoleIdOrderByCreatedAtAsc(role.getId());
        if (!scopeRows.isEmpty() && scopeRows.stream().anyMatch(rs -> matchesRoleScopeRow(ctx, rs, checkScope, scopeId))) {
            return true;
        }
        if (checkScope == PermissionScopeType.PROJECT) {
            // Team / Department / Assigned Projects scope checked by caller entity rules (team/dept/grant checks)
            return true;
        }
        return true;
    }

    private boolean matchesRoleScopeRow(AccessContext ctx, RoleScopeAssignment rs, PermissionScopeType checkScope, UUID scopeId) {
        if ("ORGANIZATION".equalsIgnoreCase(rs.getScopeType())) {
            return true;
        }
        if (scopeId == null) {
            return false;
        }
        if (("PROJECT".equalsIgnoreCase(rs.getScopeType()) || "ASSIGNED_PROJECTS".equalsIgnoreCase(rs.getScopeType()))
                && checkScope == PermissionScopeType.PROJECT) {
            return Objects.equals(rs.getScopeResourceId(), scopeId);
        }
        if (("TEAM".equalsIgnoreCase(rs.getScopeType()) || "ASSIGNED_TEAM".equalsIgnoreCase(rs.getScopeType()))
                && checkScope == PermissionScopeType.PROJECT) {
            return projectTeamAssignmentRepository.findByProjectIdWithTeam(scopeId).stream()
                    .anyMatch(pta -> pta.getTeam() != null && Objects.equals(pta.getTeam().getId(), rs.getScopeResourceId()));
        }
        if ("DEPARTMENT".equalsIgnoreCase(rs.getScopeType()) && checkScope == PermissionScopeType.PROJECT) {
            return projectRepository.findByOrganizationIdAndId(ctx.organization().getId(), scopeId)
                    .map(p -> Objects.equals(p.getDepartmentId(), rs.getScopeResourceId()))
                    .orElse(false);
        }
        return Objects.equals(rs.getScopeResourceId(), scopeId);
    }

    private List<String> mapModuleActionToV38PermissionCodes(String canonicalMod, String crudAction) {
        if (MODULE_PROJECTS.equalsIgnoreCase(canonicalMod)) {
            return switch (crudAction) {
                case ACTION_VIEW -> List.of("PROJECT_VIEW");
                case ACTION_CREATE -> List.of("PROJECT_CREATE");
                case ACTION_EDIT -> List.of("PROJECT_EDIT");
                case ACTION_DELETE -> List.of("PROJECT_ARCHIVE");
                default -> List.of();
            };
        }
        if (MODULE_TASKS.equalsIgnoreCase(canonicalMod)) {
            return switch (crudAction) {
                case ACTION_VIEW -> List.of("TASK_VIEW");
                case ACTION_CREATE -> List.of("TASK_CREATE");
                case ACTION_EDIT -> List.of("TASK_UPDATE", "TASK_ASSIGN");
                case ACTION_DELETE -> List.of("TASK_DELETE");
                default -> List.of();
            };
        }
        if (MODULE_DOCUMENTS.equalsIgnoreCase(canonicalMod)) {
            return switch (crudAction) {
                case ACTION_VIEW -> List.of("DOCUMENT_VIEW");
                case ACTION_CREATE -> List.of("DOCUMENT_UPLOAD");
                case ACTION_EDIT -> List.of("DOCUMENT_EDIT");
                case ACTION_DELETE -> List.of("DOCUMENT_DELETE");
                default -> List.of();
            };
        }
        if (MODULE_DEPARTMENTS.equalsIgnoreCase(canonicalMod)) {
            return switch (crudAction) {
                case ACTION_VIEW -> List.of("DEPARTMENT_VIEW");
                case ACTION_CREATE -> List.of("DEPARTMENT_CREATE");
                case ACTION_EDIT -> List.of("DEPARTMENT_EDIT");
                case ACTION_DELETE -> List.of("DEPARTMENT_ARCHIVE");
                default -> List.of();
            };
        }
        if (MODULE_TEAMS.equalsIgnoreCase(canonicalMod)) {
            return switch (crudAction) {
                case ACTION_VIEW -> List.of("TEAM_VIEW");
                case ACTION_CREATE -> List.of("TEAM_CREATE");
                case ACTION_EDIT -> List.of("TEAM_EDIT", "TEAM_MEMBER_ASSIGN", "TEAM_LEAD_ASSIGN");
                case ACTION_DELETE -> List.of("TEAM_ARCHIVE");
                default -> List.of();
            };
        }
        if (MODULE_EMPLOYEES.equalsIgnoreCase(canonicalMod)) {
            return switch (crudAction) {
                case ACTION_VIEW -> List.of("EMPLOYEE_VIEW");
                case ACTION_CREATE -> List.of("EMPLOYEE_INVITE");
                case ACTION_EDIT -> List.of("EMPLOYEE_EDIT");
                case ACTION_DELETE -> List.of("EMPLOYEE_DEACTIVATE");
                default -> List.of();
            };
        }
        if (MODULE_CALENDAR.equalsIgnoreCase(canonicalMod)) {
            return switch (crudAction) {
                case ACTION_VIEW -> List.of("CALENDAR_VIEW");
                case ACTION_CREATE -> List.of("CALENDAR_CREATE");
                case ACTION_EDIT, ACTION_DELETE -> List.of("CALENDAR_MANAGE_ORG");
                default -> List.of();
            };
        }
        if (MODULE_ATTENDANCE.equalsIgnoreCase(canonicalMod)) {
            return switch (crudAction) {
                case ACTION_VIEW -> List.of("ATTENDANCE_VIEW_OWN", "ATTENDANCE_MANAGE_TEAM", "ATTENDANCE_APPROVE");
                case ACTION_CREATE, ACTION_EDIT -> List.of("ATTENDANCE_MANAGE_TEAM", "ATTENDANCE_APPROVE");
                default -> List.of();
            };
        }
        if (MODULE_LEAVE.equalsIgnoreCase(canonicalMod)) {
            return switch (crudAction) {
                case ACTION_VIEW, ACTION_CREATE -> List.of("LEAVE_SUBMIT");
                case ACTION_EDIT -> List.of("LEAVE_REVIEW");
                default -> List.of();
            };
        }
        if (MODULE_REPORTS.equalsIgnoreCase(canonicalMod)) {
            return switch (crudAction) {
                case ACTION_VIEW -> List.of("REPORT_VIEW_PERSONAL", "REPORT_VIEW_TEAM", "REPORT_VIEW_DEPARTMENT", "REPORT_VIEW_ORGANIZATION");
                default -> List.of();
            };
        }
        if (MODULE_SETTINGS.equalsIgnoreCase(canonicalMod)) {
            return switch (crudAction) {
                case ACTION_VIEW -> List.of("SETTINGS_VIEW");
                case ACTION_CREATE, ACTION_EDIT, ACTION_DELETE -> List.of("SETTINGS_MANAGE_ORG");
                default -> List.of();
            };
        }
        if (MODULE_PERMISSIONS.equalsIgnoreCase(canonicalMod)) {
            return switch (crudAction) {
                case ACTION_VIEW -> List.of("ROLE_VIEW");
                case ACTION_CREATE, ACTION_EDIT, ACTION_DELETE -> List.of("ROLE_MANAGE");
                default -> List.of();
            };
        }
        return List.of();
    }

    @Transactional(readOnly = true)
    public boolean hasRoleTemplateOrOverride(AccessContext ctx, String roleCode, String moduleName, String action) {
        if (ctx == null || ctx.organization() == null || ctx.user() == null) {
            return false;
        }
        String canonicalMod = HierarchyRoleTemplateCatalog.normalizeModuleName(moduleName);
        Optional<Boolean> overrideFlag = evaluateUserOverride(ctx.organization().getId(), ctx.user().getId(), canonicalMod, action);
        if (overrideFlag.isPresent()) {
            return overrideFlag.get();
        }
        return hasRoleTemplatePermission(ctx.organization(), roleCode, canonicalMod, action);
    }

    @Transactional(readOnly = true)
    public boolean hasRoleTemplatePermission(Organization org, String roleCode, String moduleName, String action) {
        if (org == null || roleCode == null) {
            return false;
        }
        String canonicalMod = HierarchyRoleTemplateCatalog.normalizeModuleName(moduleName);
        Optional<Boolean> dbVal = findRoleTemplateFlag(org, roleCode, canonicalMod, action);
        return dbVal.orElseGet(() -> HierarchyRoleTemplateCatalog.defaultActionAllowed(roleCode, canonicalMod, action));
    }

    private Optional<Boolean> findRoleTemplateFlag(Organization org, String roleCode, String canonicalMod, String action) {
        if (org == null || org.getId() == null) {
            return Optional.empty();
        }
        Optional<RolePermission> match = rolePermissionRepository
                .findByOrganizationIdAndRoleCodeAndModuleName(org.getId(), roleCode, canonicalMod);
        if (match.isEmpty()) {
            return Optional.empty();
        }
        RolePermission perm = match.get();
        return Optional.of(readActionFlag(action, perm.isCanView(), perm.isCanCreate(), perm.isCanEdit(), perm.isCanDelete()));
    }

    private Optional<Boolean> evaluateUserOverride(UUID orgId, UUID userId, String canonicalMod, String action) {
        return evaluateUserOverride(orgId, userId, canonicalMod, action, PermissionScopeType.BUSINESS_UNIT, null);
    }

    @Transactional(readOnly = true)
    public Optional<Boolean> evaluateUserOverride(
            UUID orgId,
            UUID userId,
            String canonicalMod,
            String action,
            PermissionScopeType scopeType,
            UUID scopeId) {
        List<UserPermissionOverride> overrides = userPermissionOverrideRepository
                .findByOrganizationIdAndUserIdAndModuleNameIgnoreCaseAndActiveTrue(orgId, userId, canonicalMod);
        if (overrides.isEmpty()) {
            return Optional.empty();
        }
        Instant now = Instant.now();
        String requestedAction = action != null ? action.trim().toUpperCase(Locale.ROOT) : ACTION_VIEW;
        String baseCrud = toBaseCrudActionSafe(requestedAction);
        PermissionScopeType checkScope = scopeType != null ? scopeType : PermissionScopeType.BUSINESS_UNIT;
        Optional<Boolean> grantDecision = Optional.empty();
        for (UserPermissionOverride ov : overrides) {
            if (!ov.isActive() || (ov.getExpiresAt() != null && ov.getExpiresAt().isBefore(now))) {
                continue;
            }
            if (!overrideScopeMatches(orgId, ov, checkScope, scopeId)) {
                continue;
            }
            Boolean targeted = matchOverrideActionFlag(ov, requestedAction, baseCrud);
            boolean hasAnyActionFlag = ov.getActionCode() != null
                    || ov.getCanView() != null || ov.getCanCreate() != null
                    || ov.getCanEdit() != null || ov.getCanDelete() != null;
            if (ov.getEffect() == PermissionOverrideEffect.REVOKE) {
                if (!hasAnyActionFlag || Boolean.TRUE.equals(targeted) || targeted != null) {
                    return Optional.of(false);
                }
            } else if (ov.getEffect() == PermissionOverrideEffect.GRANT && Boolean.TRUE.equals(targeted)) {
                grantDecision = Optional.of(true);
            }
        }
        return grantDecision;
    }

    private Boolean matchOverrideActionFlag(UserPermissionOverride ov, String requestedAction, String baseCrud) {
        if (ov.getActionCode() != null && !ov.getActionCode().isBlank()) {
            String ovAction = ov.getActionCode().trim().toUpperCase(Locale.ROOT);
            if ("ALL".equals(ovAction) || ovAction.equals(requestedAction)) {
                return Boolean.TRUE;
            }
            return null;
        }
        return switch (baseCrud) {
            case ACTION_VIEW -> ov.getCanView();
            case ACTION_CREATE -> ov.getCanCreate();
            case ACTION_EDIT -> ov.getCanEdit();
            case ACTION_DELETE -> ov.getCanDelete();
            default -> null;
        };
    }

    private boolean overrideScopeMatches(
            UUID orgId,
            UserPermissionOverride ov,
            PermissionScopeType checkScope,
            UUID checkScopeId) {
        String rawOvScope = ov.getScopeType();
        PermissionScopeType ovScope;
        try {
            ovScope = (rawOvScope == null || rawOvScope.isBlank())
                    ? PermissionScopeType.BUSINESS_UNIT
                    : PermissionScopeType.parse(rawOvScope);
        } catch (IllegalArgumentException ex) {
            return false;
        }
        if (ovScope == PermissionScopeType.BUSINESS_UNIT) {
            return ov.getScopeId() == null || Objects.equals(ov.getScopeId(), orgId);
        }
        if (checkScope == PermissionScopeType.BUSINESS_UNIT && checkScopeId == null) {
            return false;
        }
        UUID ovId = ov.getScopeId();
        if (ovScope == checkScope) {
            return ovId == null || Objects.equals(ovId, checkScopeId);
        }
        if (ovScope == PermissionScopeType.DEPARTMENT && ovId != null && checkScopeId != null) {
            if (checkScope == PermissionScopeType.TEAM) {
                return teamRepository.findByIdAndOrganizationIdWithDetails(checkScopeId, orgId)
                        .map(t -> t.getDepartment() != null && Objects.equals(t.getDepartment().getId(), ovId))
                        .orElse(false);
            }
            if (checkScope == PermissionScopeType.PROJECT) {
                return projectRepository.findByOrganizationIdAndId(orgId, checkScopeId)
                        .map(p -> Objects.equals(p.getDepartmentId(), ovId))
                        .orElse(false);
            }
        }
        if (ovScope == PermissionScopeType.TEAM && ovId != null && checkScopeId != null
                && checkScope == PermissionScopeType.PROJECT) {
            return projectTeamAssignmentRepository.findByProjectIdWithTeam(checkScopeId).stream()
                    .anyMatch(pta -> pta.getTeam() != null && Objects.equals(pta.getTeam().getId(), ovId));
        }
        return false;
    }

    private static String toBaseCrudActionSafe(String action) {
        if (action == null || action.isBlank()) {
            return ACTION_VIEW;
        }
        try {
            return PermissionActionCode.toBaseCrudAction(action);
        } catch (IllegalArgumentException ex) {
            return action.trim().toUpperCase(Locale.ROOT);
        }
    }

    private static boolean readActionFlag(String action, boolean v, boolean c, boolean e, boolean d) {
        return switch (action != null ? action.toUpperCase(Locale.ROOT) : "") {
            case ACTION_VIEW -> v;
            case ACTION_CREATE -> c;
            case ACTION_EDIT -> e;
            case ACTION_DELETE -> d;
            default -> false;
        };
    }

    @Transactional(readOnly = true)
    public ManagerScopeSnapshot loadManagerScope(AccessContext ctx) {
        if (ctx == null || ctx.role() != MembershipRole.MANAGER) {
            return ManagerScopeSnapshot.empty();
        }
        List<ManagerScopeAssignment> rows = managerScopeAssignmentRepository
                .findActiveByOrganizationIdAndUserIdWithDetails(ctx.organization().getId(), ctx.user().getId());
        if (rows.isEmpty()) {
            return ManagerScopeSnapshot.empty();
        }
        boolean orgWide = false;
        Set<UUID> deptIds = new HashSet<>();
        Set<UUID> teamIds = new HashSet<>();
        Set<UUID> projIds = new HashSet<>();
        boolean manageWork = false;
        boolean approveReq = false;
        boolean viewAtt = false;

        for (ManagerScopeAssignment row : rows) {
            manageWork |= row.isCanManageWork();
            approveReq |= row.isCanApproveRequests();
            viewAtt |= row.isCanViewAttendance();
            if (row.getScopeType() == ManagerScopeType.ORGANIZATION) {
                orgWide = true;
            } else if (row.getScopeType() == ManagerScopeType.DEPARTMENT && row.getDepartment() != null) {
                deptIds.add(row.getDepartment().getId());
            } else if (row.getScopeType() == ManagerScopeType.TEAM && row.getTeam() != null) {
                teamIds.add(row.getTeam().getId());
            } else if (row.getScopeType() == ManagerScopeType.PROJECT && row.getProject() != null) {
                projIds.add(row.getProject().getId());
            }
        }
        return new ManagerScopeSnapshot(
                orgWide,
                Collections.unmodifiableSet(deptIds),
                Collections.unmodifiableSet(teamIds),
                Collections.unmodifiableSet(projIds),
                manageWork,
                approveReq,
                viewAtt
        );
    }

    public boolean isDepartmentInManagerScope(AccessContext ctx, Department dept) {
        if (dept == null || ctx.role() != MembershipRole.MANAGER) {
            return false;
        }
        ManagerScopeSnapshot scope = loadManagerScope(ctx);
        if (scope.orgWide() || scope.departmentIds().contains(dept.getId())) {
            return true;
        }
        if (!scope.teamIds().isEmpty()) {
            List<Team> deptTeams = teamRepository.findByDepartmentIdAndOrganizationIdOrderByCreatedAtDesc(
                    dept.getId(), ctx.organization().getId());
            return deptTeams.stream().anyMatch(t -> scope.teamIds().contains(t.getId()));
        }
        return false;
    }

    public boolean isTeamInManagerScope(AccessContext ctx, Team team) {
        if (team == null || ctx.role() != MembershipRole.MANAGER) {
            return false;
        }
        ManagerScopeSnapshot scope = loadManagerScope(ctx);
        if (scope.orgWide() || scope.teamIds().contains(team.getId())) {
            return true;
        }
        return team.getDepartment() != null && scope.departmentIds().contains(team.getDepartment().getId());
    }

    @Transactional(readOnly = true)
    public boolean isDepartmentLeader(AccessContext ctx, Department department) {
        if (department == null) {
            return false;
        }
        if (department.getDepartmentHead() != null
                && Objects.equals(department.getDepartmentHead().getId(), ctx.user().getId())) {
            return true;
        }
        if (ctx.employee() == null) {
            return false;
        }
        UUID empId = ctx.employee().getId();
        if (department.getHeadEmployee() != null && Objects.equals(department.getHeadEmployee().getId(), empId)) {
            return true;
        }
        if (department.getAssistantDepartmentHead() != null
                && Objects.equals(department.getAssistantDepartmentHead().getId(), empId)) {
            return true;
        }
        return departmentHeadAssignmentRepository.existsByDepartmentIdAndEmployeeIdAndActiveTrue(
                department.getId(), empId);
    }

    public boolean isTeamLeader(AccessContext ctx, Team team) {
        if (team == null || ctx.employee() == null) {
            return false;
        }
        UUID empId = ctx.employee().getId();
        if (team.getTeamLead() != null && Objects.equals(team.getTeamLead().getId(), empId)) {
            return true;
        }
        if (team.getAssistantTeamLead() != null && Objects.equals(team.getAssistantTeamLead().getId(), empId)) {
            return true;
        }
        return teamLeadAssignmentRepository.existsByTeamIdAndLeadEmployeeIdAndActiveTrue(team.getId(), empId);
    }

    public boolean isDepartmentMember(AccessContext ctx, Department department) {
        if (department == null || ctx.employee() == null) {
            return false;
        }
        UUID empId = ctx.employee().getId();
        if (departmentMemberRepository.existsByDepartmentIdAndEmployeeIdAndMembershipStatus(
                department.getId(), empId, STATUS_ACTIVE)) {
            return true;
        }
        if (ctx.employee().getDepartment() != null
                && Objects.equals(ctx.employee().getDepartment().getId(), department.getId())) {
            return true;
        }
        // Check if active member in any team under this department
        List<Team> deptTeams = teamRepository.findByDepartmentIdAndOrganizationIdOrderByCreatedAtDesc(
                department.getId(), ctx.organization().getId());
        return deptTeams.stream().anyMatch(t ->
                teamMemberRepository.existsByTeamIdAndEmployeeIdAndStatus(t.getId(), empId, STATUS_ACTIVE));
    }

    public boolean isTeamMember(AccessContext ctx, Team team) {
        if (team == null || ctx.employee() == null) {
            return false;
        }
        return teamMemberRepository.existsByTeamIdAndEmployeeIdAndStatus(
                team.getId(), ctx.employee().getId(), STATUS_ACTIVE);
    }

    // --- Department capability & enforcement methods ---

    public boolean canCreateDepartment(AccessContext ctx) {
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        return ctx.role() == MembershipRole.ADMIN
                && hasModulePermission(ctx, MODULE_DEPARTMENTS, ACTION_CREATE);
    }

    public void requireCanCreateDepartment(AccessContext ctx) {
        if (!canCreateDepartment(ctx)) {
            throw new ForbiddenException("Only organization Owners or permitted Admins can create departments");
        }
    }

    public boolean canEditDepartment(AccessContext ctx, Department dept) {
        if (dept == null) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        Optional<Boolean> scopedOverride = evaluateUserOverride(
                ctx.organization().getId(), ctx.user().getId(), MODULE_DEPARTMENTS, ACTION_EDIT,
                PermissionScopeType.DEPARTMENT, dept.getId());
        if (scopedOverride.isPresent()) {
            return scopedOverride.get();
        }
        if (ctx.role() == MembershipRole.ADMIN
                && hasModulePermission(ctx, MODULE_DEPARTMENTS, ACTION_EDIT)) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER
                && hasModulePermission(ctx, MODULE_DEPARTMENTS, ACTION_EDIT)
                && isDepartmentInManagerScope(ctx, dept)) {
            return true;
        }
        return isDepartmentLeader(ctx, dept)
                && hasRoleTemplatePermission(ctx.organization(), HierarchyRoleTemplateCatalog.ROLE_DEPT_HEAD, MODULE_DEPARTMENTS, ACTION_EDIT);
    }

    public void requireCanEditDepartment(AccessContext ctx, Department dept) {
        if (!canEditDepartment(ctx, dept)) {
            throw new ForbiddenException("You do not have permission to edit this department");
        }
    }

    public boolean canArchiveDepartment(AccessContext ctx, Department dept) {
        return ctx.role() == MembershipRole.OWNER
                || (ctx.role() == MembershipRole.ADMIN
                && hasModulePermission(ctx, MODULE_DEPARTMENTS, ACTION_DELETE));
    }

    public void requireCanArchiveDepartment(AccessContext ctx, Department dept) {
        if (!canArchiveDepartment(ctx, dept)) {
            throw new ForbiddenException("Only organization Owners or permitted Admins can archive departments");
        }
    }

    @Transactional(readOnly = true)
    public boolean canViewDepartment(AccessContext ctx, Department dept) {
        if (dept == null) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        if (!hasModulePermission(ctx, MODULE_DEPARTMENTS, ACTION_VIEW)) {
            return false;
        }
        if (ctx.role() == MembershipRole.ADMIN) {
            if (!VISIBILITY_RESTRICTED.equalsIgnoreCase(dept.getVisibility())) {
                return true;
            }
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER && isDepartmentInManagerScope(ctx, dept)) {
            return true;
        }
        // Department Heads, Team Leads, and Employees see only their own department
        return isDepartmentLeader(ctx, dept) || isDepartmentMember(ctx, dept);
    }

    public void requireCanViewDepartment(AccessContext ctx, Department dept) {
        if (!canViewDepartment(ctx, dept)) {
            throw new ForbiddenException("You do not have access to view this department");
        }
    }

    // --- Team capability & enforcement methods ---

    public boolean canCreateTeam(AccessContext ctx, Department dept) {
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        if (dept != null && Boolean.FALSE.equals(dept.getAllowTeamCreation())) {
            return false;
        }
        if (ctx.role() == MembershipRole.ADMIN
                && hasModulePermission(ctx, MODULE_TEAMS, ACTION_CREATE)) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER
                && hasModulePermission(ctx, MODULE_TEAMS, ACTION_CREATE)
                && (dept == null || isDepartmentInManagerScope(ctx, dept))) {
            return true;
        }
        return dept != null
                && isDepartmentLeader(ctx, dept)
                && hasRoleTemplatePermission(ctx.organization(), HierarchyRoleTemplateCatalog.ROLE_DEPT_HEAD, MODULE_TEAMS, ACTION_CREATE);
    }

    public void requireCanCreateTeam(AccessContext ctx, Department dept) {
        if (!canCreateTeam(ctx, dept)) {
            throw new ForbiddenException("You do not have permission to create teams in this department");
        }
    }

    @Transactional(readOnly = true)
    public boolean isTeamPermissionEnabled(Team team, String permissionKey) {
        if (team == null || permissionKey == null) {
            return false;
        }
        List<TeamPermission> perms = teamPermissionRepository.findByTeamId(team.getId());
        if (perms.isEmpty()) {
            return true;
        }
        for (TeamPermission p : perms) {
            if (permissionKey.equalsIgnoreCase(p.getPermissionKey())) {
                return !"DISABLED".equalsIgnoreCase(p.getPermissionValue());
            }
        }
        return false;
    }

    public void auditDeniedTeamAction(AccessContext ctx, String action, UUID teamId, String reason) {
        if (ctx == null || ctx.organization() == null) {
            return;
        }
        try {
            auditLogService.recordSecurityDenial(
                    ctx.organization(), ctx.user(), ctx.role(), action, "TEAM", teamId, reason);
        } catch (Exception ex) {
            log.warn("Failed to persist team security denial audit entry: {}", action, ex);
        }
    }

    @Transactional(readOnly = true)
    public boolean canEditTeam(AccessContext ctx, Team team) {
        if (team == null) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        Optional<Boolean> scopedOverride = evaluateUserOverride(
                ctx.organization().getId(), ctx.user().getId(), MODULE_TEAMS, ACTION_EDIT,
                PermissionScopeType.TEAM, team.getId());
        if (scopedOverride.isPresent()) {
            return scopedOverride.get();
        }
        if (ctx.role() == MembershipRole.ADMIN
                && hasModulePermission(ctx, MODULE_TEAMS, ACTION_EDIT)) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER
                && hasModulePermission(ctx, MODULE_TEAMS, ACTION_EDIT)
                && isTeamInManagerScope(ctx, team)) {
            return true;
        }
        if (team.getDepartment() != null && isDepartmentLeader(ctx, team.getDepartment())
                && hasRoleTemplateOrOverride(ctx, HierarchyRoleTemplateCatalog.ROLE_DEPT_HEAD, MODULE_TEAMS, ACTION_EDIT)) {
            return true;
        }
        return STATUS_ACTIVE.equalsIgnoreCase(team.getStatus())
                && isTeamLeader(ctx, team)
                && hasRoleTemplateOrOverride(ctx, HierarchyRoleTemplateCatalog.ROLE_TEAM_LEAD, MODULE_TEAMS, ACTION_EDIT);
    }

    public void requireCanEditTeam(AccessContext ctx, Team team) {
        if (!canEditTeam(ctx, team)) {
            String msg = "You do not have permission to edit this team";
            auditDeniedTeamAction(ctx, "TEAM_EDIT_DENIED", team != null ? team.getId() : null, msg);
            throw new ForbiddenException(msg);
        }
    }

    @Transactional(readOnly = true)
    public boolean canManageTeamMembers(AccessContext ctx, Team team) {
        if (team == null) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        Optional<Boolean> membersOverride = evaluateUserOverride(
                ctx.organization().getId(), ctx.user().getId(), MODULE_TEAMS, PermissionActionCode.MANAGE_MEMBERS,
                PermissionScopeType.TEAM, team.getId());
        if (membersOverride.isPresent()) {
            return membersOverride.get();
        }
        Optional<Boolean> editOverride = evaluateUserOverride(
                ctx.organization().getId(), ctx.user().getId(), MODULE_TEAMS, ACTION_EDIT,
                PermissionScopeType.TEAM, team.getId());
        if (editOverride.isPresent()) {
            return editOverride.get();
        }
        if (ctx.role() == MembershipRole.ADMIN
                && hasModulePermission(ctx, MODULE_TEAMS, ACTION_EDIT)) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER
                && hasModulePermission(ctx, MODULE_TEAMS, ACTION_EDIT)
                && isTeamInManagerScope(ctx, team)) {
            return true;
        }
        if (team.getDepartment() != null && isDepartmentLeader(ctx, team.getDepartment())
                && hasRoleTemplateOrOverride(ctx, HierarchyRoleTemplateCatalog.ROLE_DEPT_HEAD, MODULE_TEAMS, ACTION_EDIT)) {
            return true;
        }
        return STATUS_ACTIVE.equalsIgnoreCase(team.getStatus())
                && isTeamLeader(ctx, team)
                && hasRoleTemplateOrOverride(ctx, HierarchyRoleTemplateCatalog.ROLE_TEAM_LEAD, MODULE_TEAMS, ACTION_EDIT)
                && isTeamPermissionEnabled(team, "INVITE_MEMBERS");
    }

    public void requireCanManageTeamMembers(AccessContext ctx, Team team) {
        if (!canManageTeamMembers(ctx, team)) {
            String msg = "You do not have permission to manage members of this team";
            auditDeniedTeamAction(ctx, "TEAM_MEMBER_MANAGE_DENIED", team != null ? team.getId() : null, msg);
            throw new ForbiddenException(msg);
        }
    }

    @Transactional(readOnly = true)
    public boolean canAssignTeamTasks(AccessContext ctx, Team team) {
        if (team == null) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        if (ctx.role() == MembershipRole.ADMIN && hasModulePermission(ctx, MODULE_TASKS, ACTION_EDIT)) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER && isTeamInManagerScope(ctx, team)) {
            ManagerScopeSnapshot scope = loadManagerScope(ctx);
            return scope.canManageWork() || hasModulePermission(ctx, MODULE_TASKS, ACTION_EDIT);
        }
        if (team.getDepartment() != null && isDepartmentLeader(ctx, team.getDepartment())) {
            return true;
        }
        return STATUS_ACTIVE.equalsIgnoreCase(team.getStatus())
                && isTeamLeader(ctx, team)
                && hasRoleTemplateOrOverride(ctx, HierarchyRoleTemplateCatalog.ROLE_TEAM_LEAD, MODULE_TASKS, ACTION_EDIT)
                && isTeamPermissionEnabled(team, "MANAGE_TASKS");
    }

    @Transactional(readOnly = true)
    public boolean canChangeTeamLead(AccessContext ctx, Team team) {
        if (team == null) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        if (ctx.role() == MembershipRole.ADMIN
                && hasModulePermission(ctx, MODULE_TEAMS, ACTION_EDIT)) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER
                && hasModulePermission(ctx, MODULE_TEAMS, ACTION_EDIT)
                && isTeamInManagerScope(ctx, team)) {
            return true;
        }
        if (team.getDepartment() != null && isDepartmentLeader(ctx, team.getDepartment())
                && hasRoleTemplateOrOverride(ctx, HierarchyRoleTemplateCatalog.ROLE_DEPT_HEAD, MODULE_TEAMS, ACTION_EDIT)) {
            return true;
        }
        if (STATUS_ACTIVE.equalsIgnoreCase(team.getStatus()) && isTeamLeader(ctx, team)) {
            Optional<Boolean> explicitCreate = evaluateUserOverride(
                    ctx.organization().getId(), ctx.user().getId(), MODULE_TEAMS, ACTION_CREATE);
            return Boolean.TRUE.equals(explicitCreate.orElse(false));
        }
        return false;
    }

    public void requireCanChangeTeamLead(AccessContext ctx, Team team) {
        if (!canChangeTeamLead(ctx, team)) {
            String msg = "Only Owners, permitted Admins, or the Department Head can change Team Lead";
            auditDeniedTeamAction(ctx, "TEAM_LEAD_CHANGE_DENIED", team != null ? team.getId() : null, msg);
            throw new ForbiddenException(msg);
        }
    }

    @Transactional(readOnly = true)
    public boolean canTransferTeam(AccessContext ctx, Team team) {
        if (team == null) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        if (ctx.role() == MembershipRole.ADMIN
                && (hasModulePermission(ctx, MODULE_TEAMS, ACTION_EDIT)
                || hasModulePermission(ctx, MODULE_TEAMS, ACTION_DELETE))) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER
                && hasModulePermission(ctx, MODULE_TEAMS, ACTION_EDIT)
                && isTeamInManagerScope(ctx, team)) {
            ManagerScopeSnapshot scope = loadManagerScope(ctx);
            UUID currentDeptId = team.getDepartment() != null ? team.getDepartment().getId() : null;
            return scope.orgWide() || scope.departmentIds().stream().anyMatch(id -> !Objects.equals(id, currentDeptId));
        }
        // Department Heads may only transfer between departments they lead or when explicitly granted cross-dept authority
        if (team.getDepartment() != null && isDepartmentLeader(ctx, team.getDepartment())
                && hasRoleTemplateOrOverride(ctx, HierarchyRoleTemplateCatalog.ROLE_DEPT_HEAD, MODULE_TEAMS, ACTION_EDIT)) {
            Optional<Boolean> explicitOrgDeptEdit = evaluateUserOverride(
                    ctx.organization().getId(), ctx.user().getId(), MODULE_DEPARTMENTS, ACTION_CREATE);
            if (Boolean.TRUE.equals(explicitOrgDeptEdit.orElse(false))) {
                return true;
            }
            UUID currentDeptId = team.getDepartment().getId();
            return departmentRepository.findByOrganizationIdWithDetails(ctx.organization().getId()).stream()
                    .anyMatch(d -> STATUS_ACTIVE.equalsIgnoreCase(d.getStatus())
                            && !Objects.equals(d.getId(), currentDeptId)
                            && isDepartmentLeader(ctx, d));
        }
        return false;
    }

    @Transactional(readOnly = true)
    public boolean canTransferTeam(AccessContext ctx, Team team, Department targetDept) {
        if (team == null || targetDept == null) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        if (ctx.role() == MembershipRole.ADMIN
                && (hasModulePermission(ctx, MODULE_TEAMS, ACTION_EDIT)
                || hasModulePermission(ctx, MODULE_TEAMS, ACTION_DELETE))) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER
                && hasModulePermission(ctx, MODULE_TEAMS, ACTION_EDIT)
                && isTeamInManagerScope(ctx, team)) {
            ManagerScopeSnapshot scope = loadManagerScope(ctx);
            return scope.orgWide() || scope.departmentIds().contains(targetDept.getId());
        }
        if (team.getDepartment() != null && isDepartmentLeader(ctx, team.getDepartment())
                && hasRoleTemplateOrOverride(ctx, HierarchyRoleTemplateCatalog.ROLE_DEPT_HEAD, MODULE_TEAMS, ACTION_EDIT)) {
            Optional<Boolean> explicitOrgDeptEdit = evaluateUserOverride(
                    ctx.organization().getId(), ctx.user().getId(), MODULE_DEPARTMENTS, ACTION_CREATE);
            return isDepartmentLeader(ctx, targetDept) || Boolean.TRUE.equals(explicitOrgDeptEdit.orElse(false));
        }
        return false;
    }

    public void requireCanTransferTeam(AccessContext ctx, Team team, Department targetDept) {
        if (!canTransferTeam(ctx, team, targetDept)) {
            String msg = "You do not have permission to transfer this team to the target department";
            auditDeniedTeamAction(ctx, "TEAM_TRANSFER_DENIED", team != null ? team.getId() : null, msg);
            throw new ForbiddenException(msg);
        }
    }

    @Transactional(readOnly = true)
    public boolean canEditTeamPermissions(AccessContext ctx, Team team) {
        if (team == null) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        if (ctx.role() == MembershipRole.ADMIN && hasModulePermission(ctx, MODULE_TEAMS, ACTION_EDIT)) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER
                && hasModulePermission(ctx, MODULE_TEAMS, ACTION_EDIT)
                && isTeamInManagerScope(ctx, team)) {
            return true;
        }
        return team.getDepartment() != null && isDepartmentLeader(ctx, team.getDepartment())
                && hasRoleTemplateOrOverride(ctx, HierarchyRoleTemplateCatalog.ROLE_DEPT_HEAD, MODULE_TEAMS, ACTION_EDIT);
    }

    public void requireCanEditTeamPermissions(AccessContext ctx, Team team) {
        if (!canEditTeamPermissions(ctx, team)) {
            String msg = "You do not have permission to modify team permission policies";
            auditDeniedTeamAction(ctx, "TEAM_PERMISSIONS_EDIT_DENIED", team != null ? team.getId() : null, msg);
            throw new ForbiddenException(msg);
        }
    }

    @Transactional(readOnly = true)
    public boolean canArchiveTeam(AccessContext ctx, Team team) {
        if (team == null) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        if (ctx.role() == MembershipRole.ADMIN
                && hasModulePermission(ctx, MODULE_TEAMS, ACTION_DELETE)) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER
                && hasModulePermission(ctx, MODULE_TEAMS, ACTION_DELETE)
                && isTeamInManagerScope(ctx, team)) {
            return true;
        }
        return team.getDepartment() != null && isDepartmentLeader(ctx, team.getDepartment())
                && hasRoleTemplateOrOverride(ctx, HierarchyRoleTemplateCatalog.ROLE_DEPT_HEAD, MODULE_TEAMS, ACTION_DELETE);
    }

    public void requireCanArchiveTeam(AccessContext ctx, Team team) {
        if (!canArchiveTeam(ctx, team)) {
            String msg = "You do not have permission to archive this team";
            auditDeniedTeamAction(ctx, "TEAM_ARCHIVE_DENIED", team != null ? team.getId() : null, msg);
            throw new ForbiddenException(msg);
        }
    }

    @Transactional(readOnly = true)
    public boolean canViewTeamReports(AccessContext ctx, Team team) {
        if (!canViewTeam(ctx, team)) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER && isTeamInManagerScope(ctx, team)) {
            return true;
        }
        if (team.getDepartment() != null && isDepartmentLeader(ctx, team.getDepartment())) {
            return true;
        }
        return isTeamLeader(ctx, team)
                && hasRoleTemplateOrOverride(ctx, HierarchyRoleTemplateCatalog.ROLE_TEAM_LEAD, MODULE_REPORTS, ACTION_VIEW);
    }

    public void requireCanViewTeamReports(AccessContext ctx, Team team) {
        if (!canViewTeamReports(ctx, team)) {
            String msg = "You do not have permission to view performance reports for this team";
            auditDeniedTeamAction(ctx, "TEAM_REPORTS_VIEW_DENIED", team != null ? team.getId() : null, msg);
            throw new ForbiddenException(msg);
        }
    }

    @Transactional(readOnly = true)
    public boolean canViewTeam(AccessContext ctx, Team team) {
        if (team == null) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        if (!hasModulePermission(ctx, MODULE_TEAMS, ACTION_VIEW)) {
            return false;
        }
        boolean active = STATUS_ACTIVE.equalsIgnoreCase(team.getStatus());
        boolean deptLeader = team.getDepartment() != null && isDepartmentLeader(ctx, team.getDepartment());
        if (ctx.role() == MembershipRole.ADMIN) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER) {
            if (!isTeamInManagerScope(ctx, team)) {
                return false;
            }
            return active || deptLeader || hasModulePermission(ctx, MODULE_TEAMS, ACTION_DELETE);
        }
        if (deptLeader) {
            return true;
        }
        if (!active) {
            return false;
        }
        return isTeamLeader(ctx, team) || isTeamMember(ctx, team);
    }

    public void requireCanViewTeam(AccessContext ctx, Team team) {
        if (!canViewTeam(ctx, team)) {
            String msg = "You do not have access to view this team";
            auditDeniedTeamAction(ctx, "TEAM_VIEW_DENIED", team != null ? team.getId() : null, msg);
            throw new ForbiddenException(msg);
        }
    }

    @Transactional(readOnly = true)
    public boolean canViewEmployee(AccessContext ctx, Employee targetEmployee) {
        if (ctx == null || targetEmployee == null) {
            return false;
        }
        if (ctx.employee() != null && Objects.equals(ctx.employee().getId(), targetEmployee.getId())) {
            return true;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        if (!hasModulePermission(ctx, MODULE_EMPLOYEES, ACTION_VIEW)) {
            return false;
        }
        if (ctx.role() == MembershipRole.ADMIN || isHrOrOperations(ctx)) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER) {
            return isEmployeeInManagerScope(ctx, targetEmployee);
        }
        // Department Head sees all employees in their department
        if (ctx.employee() != null && isEmployeeInLedDepartment(ctx, targetEmployee)) {
            return true;
        }
        // Team Lead & Employee see members of their active teams
        return sharesActiveTeam(ctx, targetEmployee);
    }

    public void requireCanViewEmployee(AccessContext ctx, Employee targetEmployee) {
        if (!canViewEmployee(ctx, targetEmployee)) {
            throw new ForbiddenException("You do not have access to view this employee record");
        }
    }

    @Transactional(readOnly = true)
    public boolean canViewPrivateEmployeeDetails(AccessContext ctx, Employee targetEmployee) {
        if (ctx == null || targetEmployee == null) {
            return false;
        }
        if (ctx.employee() != null && Objects.equals(ctx.employee().getId(), targetEmployee.getId())) {
            return true;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        if (isHrOrOperations(ctx)) {
            return true;
        }
        if (ctx.role() == MembershipRole.ADMIN && hasModulePermission(ctx, MODULE_EMPLOYEES, ACTION_EDIT)) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER) {
            ManagerScopeSnapshot scope = loadManagerScope(ctx);
            return isEmployeeInManagerScope(ctx, targetEmployee) && (scope.canViewAttendance() || scope.orgWide());
        }
        return false;
    }

    /**
     * Checks strict HR-only authorization for deeply private records (DOB, home address,
     * emergency contact, sensitive HR files). Even Owners/Managers respect HR/private separation
     * unless viewing themselves or holding explicit HR/Admin Employees.EDIT authorization.
     */
    @Transactional(readOnly = true)
    public boolean canViewHrConfidentialDetails(AccessContext ctx, Employee targetEmployee) {
        if (ctx == null || targetEmployee == null) {
            return false;
        }
        if (ctx.employee() != null && Objects.equals(ctx.employee().getId(), targetEmployee.getId())) {
            return true;
        }
        return isHrOrOperations(ctx);
    }

    public boolean isEmployeeInManagerScope(AccessContext ctx, Employee targetEmployee) {
        ManagerScopeSnapshot scope = loadManagerScope(ctx);
        if (scope.orgWide()) {
            return true;
        }
        if (!scope.hasAnyScope() || targetEmployee == null) {
            return false;
        }
        UUID orgId = ctx.organization().getId();
        if (targetEmployee.getDepartment() != null && scope.departmentIds().contains(targetEmployee.getDepartment().getId())) {
            return true;
        }
        for (UUID dmDeptId : departmentMemberRepository.findByOrganizationIdAndEmployeeIdOrderByJoinedAtDesc(orgId, targetEmployee.getId()).stream()
                .filter(dm -> STATUS_ACTIVE.equalsIgnoreCase(dm.getMembershipStatus()))
                .map(dm -> dm.getDepartment().getId())
                .toList()) {
            if (scope.departmentIds().contains(dmDeptId)) {
                return true;
            }
        }
        List<TeamMember> empTeams = teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(orgId, targetEmployee.getId());
        for (TeamMember tm : empTeams) {
            Team t = tm.getTeam();
            if (scope.teamIds().contains(t.getId())
                    || (t.getDepartment() != null && scope.departmentIds().contains(t.getDepartment().getId()))) {
                return true;
            }
        }
        if (!scope.projectIds().isEmpty() && targetEmployee.getUser() != null) {
            for (UUID projId : scope.projectIds()) {
                if (projectMemberRepository.existsByProjectIdAndUserId(projId, targetEmployee.getUser().getId())) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean isEmployeeInLedDepartment(AccessContext ctx, Employee target) {
        if (ctx.employee() == null || target == null) {
            return false;
        }
        UUID orgId = ctx.organization().getId();
        UUID myEmpId = ctx.employee().getId();
        Set<UUID> myLedDepts = departmentHeadAssignmentRepository.findActiveByOrganizationIdAndEmployeeId(orgId, myEmpId).stream()
                .map(a -> a.getDepartment().getId())
                .collect(java.util.stream.Collectors.toSet());
        if (myLedDepts.isEmpty()) {
            return false;
        }
        if (target.getDepartment() != null && myLedDepts.contains(target.getDepartment().getId())) {
            return true;
        }
        if (departmentMemberRepository.findByOrganizationIdAndEmployeeIdOrderByJoinedAtDesc(orgId, target.getId()).stream()
                .filter(dm -> STATUS_ACTIVE.equalsIgnoreCase(dm.getMembershipStatus()))
                .anyMatch(dm -> myLedDepts.contains(dm.getDepartment().getId()))) {
            return true;
        }
        return teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(orgId, target.getId()).stream()
                .anyMatch(tm -> tm.getTeam().getDepartment() != null
                        && myLedDepts.contains(tm.getTeam().getDepartment().getId()));
    }

    public boolean sharesActiveTeam(AccessContext ctx, Employee target) {
        if (ctx.employee() == null || target == null) {
            return false;
        }
        UUID orgId = ctx.organization().getId();
        Set<UUID> myTeamIds = new HashSet<>();
        teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(orgId, ctx.employee().getId())
                .forEach(tm -> myTeamIds.add(tm.getTeam().getId()));
        teamLeadAssignmentRepository.findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(orgId, ctx.employee().getId())
                .forEach(a -> myTeamIds.add(a.getTeam().getId()));
        if (myTeamIds.isEmpty()) {
            return false;
        }
        for (TeamMember tm : teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(orgId, target.getId())) {
            if (myTeamIds.contains(tm.getTeam().getId())) {
                return true;
            }
        }
        return teamLeadAssignmentRepository.findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(orgId, target.getId()).stream()
                .anyMatch(a -> myTeamIds.contains(a.getTeam().getId()));
    }

    @Transactional(readOnly = true)
    public Set<UUID> resolveActiveTeamIds(AccessContext ctx) {
        if (ctx == null || ctx.organization() == null || ctx.employee() == null) {
            return Set.of();
        }
        UUID orgId = ctx.organization().getId();
        UUID empId = ctx.employee().getId();
        Set<UUID> ids = new HashSet<>();
        for (TeamMember tm : teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(orgId, empId)) {
            if (tm.getTeam() != null && STATUS_ACTIVE.equalsIgnoreCase(tm.getTeam().getStatus())) {
                ids.add(tm.getTeam().getId());
            }
        }
        for (var lead : teamLeadAssignmentRepository.findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(orgId, empId)) {
            if (lead.getTeam() != null && STATUS_ACTIVE.equalsIgnoreCase(lead.getTeam().getStatus())) {
                ids.add(lead.getTeam().getId());
            }
        }
        for (Team t : teamRepository.findByOrganizationIdWithDetails(orgId)) {
            if (STATUS_ACTIVE.equalsIgnoreCase(t.getStatus()) && isTeamLeader(ctx, t)) {
                ids.add(t.getId());
            }
        }
        return Collections.unmodifiableSet(ids);
    }

    @Transactional(readOnly = true)
    public boolean canViewProject(AccessContext ctx, Project project) {
        if (ctx == null || project == null || ctx.organization() == null || ctx.user() == null) {
            return false;
        }
        if (project.getOrganization() == null
                || !Objects.equals(project.getOrganization().getId(), ctx.organization().getId())) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        Optional<Boolean> explicitProjectOverride = evaluateUserOverride(
                orgId, userId, MODULE_PROJECTS, ACTION_VIEW, PermissionScopeType.PROJECT, project.getId());
        if (explicitProjectOverride.isPresent() && !explicitProjectOverride.get()) {
            return false;
        }
        if (!hasModulePermission(ctx, MODULE_PROJECTS, ACTION_VIEW, PermissionScopeType.PROJECT, project.getId())) {
            return false;
        }
        if (ctx.role() == MembershipRole.ADMIN) {
            return hasAdminOrgWideProjectReadAccess(ctx, project);
        }
        if ((project.getOwner() != null && Objects.equals(project.getOwner().getId(), userId))
                || (project.getTeamLead() != null && Objects.equals(project.getTeamLead().getId(), userId))
                || (project.getCreatedBy() != null && Objects.equals(project.getCreatedBy().getId(), userId))) {
            return true;
        }
        for (ProjectMember pm : projectMemberRepository.findByOrganizationIdAndProjectIdAndStatus(orgId, project.getId(), STATUS_ACTIVE)) {
            if (pm.getUser() != null && Objects.equals(pm.getUser().getId(), userId)) {
                String pr = pm.getRole() != null ? pm.getRole().toUpperCase(Locale.ROOT) : "";
                if (!pr.contains("TASK_ONLY") && !pr.contains("LIMITED")) {
                    return true;
                }
            }
        }
        if (hasEffectiveProjectGrant(ctx, project, true, null)) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER) {
            ManagerScopeSnapshot scope = loadManagerScope(ctx);
            if (scope.orgWide() || scope.projectIds().contains(project.getId())) {
                return true;
            }
            if (project.getDepartmentId() != null && scope.departmentIds().contains(project.getDepartmentId())) {
                return true;
            }
            if (project.getTeamId() != null && scope.teamIds().contains(project.getTeamId())) {
                return true;
            }
            for (ProjectTeamAssignment link : projectTeamAssignmentRepository.findByProjectIdWithTeam(project.getId())) {
                if (isTeamInManagerScope(ctx, link.getTeam())) {
                    return true;
                }
            }
            return false;
        }
        if (ctx.employee() == null) {
            return false;
        }
        if (project.getDepartmentId() != null) {
            boolean leadsProjectDept = departmentHeadAssignmentRepository.existsByDepartmentIdAndEmployeeIdAndActiveTrue(
                    project.getDepartmentId(), ctx.employee().getId())
                    || departmentRepository.findByIdAndOrganizationId(project.getDepartmentId(), orgId)
                            .map(d -> isDepartmentLeader(ctx, d))
                            .orElse(false);
            if (leadsProjectDept) {
                return true;
            }
        }
        List<ProjectTeamAssignment> teamLinks = projectTeamAssignmentRepository.findByProjectIdWithTeam(project.getId());
        for (ProjectTeamAssignment link : teamLinks) {
            Team t = link.getTeam();
            if (t == null || !STATUS_ACTIVE.equalsIgnoreCase(t.getStatus())) {
                continue;
            }
            if (isTeamMember(ctx, t) || isTeamLeader(ctx, t) || isDepartmentLeader(ctx, t.getDepartment())) {
                return true;
            }
        }
        if (project.getTeamId() != null) {
            Optional<Team> directTeam = teamRepository.findByIdAndOrganizationId(project.getTeamId(), orgId);
            if (directTeam.isPresent()) {
                Team t = directTeam.get();
                if (STATUS_ACTIVE.equalsIgnoreCase(t.getStatus())
                        && (isTeamMember(ctx, t) || isTeamLeader(ctx, t) || isDepartmentLeader(ctx, t.getDepartment()))) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean hasAdminOrgWideProjectReadAccess(AccessContext ctx, Project project) {
        List<UserRoleAssignment> assignments = userRoleAssignmentRepository
                .findActiveByOrganizationIdAndUserId(ctx.organization().getId(), ctx.user().getId());
        if (assignments.isEmpty()) {
            return true;
        }
        for (UserRoleAssignment ura : assignments) {
            OrgRole role = ura.getRole();
            if (role != null && STATUS_ACTIVE.equalsIgnoreCase(role.getStatus())) {
                String scope = role.getAccessScope() != null ? role.getAccessScope().toUpperCase(Locale.ROOT) : "PERSONAL";
                if ("ORGANIZATION".equals(scope)) {
                    return v38RoleScopeMatches(ctx, role, PermissionScopeType.PROJECT, project.getId());
                }
            }
        }
        return false;
    }

    @Transactional(readOnly = true)
    public boolean canAccessProjectContext(AccessContext ctx, Project project) {
        return canViewProject(ctx, project) || hasLimitedTaskAccessToProject(ctx, project);
    }

    @Transactional(readOnly = true)
    public boolean hasLimitedTaskAccessToProject(AccessContext ctx, Project project) {
        if (ctx == null || project == null || ctx.organization() == null || ctx.user() == null) {
            return false;
        }
        if (project.getOrganization() == null
                || !Objects.equals(project.getOrganization().getId(), ctx.organization().getId())) {
            return false;
        }
        if (hasEffectiveProjectGrant(ctx, project, false, null)) {
            return true;
        }
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        Set<UUID> myTeamIds = resolveActiveTeamIds(ctx);
        for (ProjectTaskAccess pta : projectTaskAccessRepository.findActiveByOrganizationIdAndProjectIdWithTask(orgId, project.getId())) {
            if (pta.getGrant() != null && !pta.getGrant().isCurrentlyEffective(Instant.now())) {
                continue;
            }
            if ("USER".equalsIgnoreCase(pta.getGranteeType()) && Objects.equals(pta.getGranteeId(), userId)) {
                return true;
            }
            if ("TEAM".equalsIgnoreCase(pta.getGranteeType()) && myTeamIds.contains(pta.getGranteeId())) {
                return true;
            }
        }
        return false;
    }

    @Transactional(readOnly = true)
    public boolean hasEffectiveProjectGrant(AccessContext ctx, Project project, boolean requireFullScope, String minPermissionLevel) {
        if (ctx == null || project == null || ctx.organization() == null || ctx.user() == null) {
            return false;
        }
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        Set<UUID> myTeamIds = resolveActiveTeamIds(ctx);
        Instant now = Instant.now();
        for (ProjectAccessGrant g : projectAccessGrantRepository.findByOrganizationIdAndProjectIdAndStatus(orgId, project.getId(), STATUS_ACTIVE)) {
            if (!g.isCurrentlyEffective(now)) {
                continue;
            }
            if (requireFullScope && !"FULL_COLLABORATION".equalsIgnoreCase(g.getAccessScope())) {
                continue;
            }
            boolean granteeMatches = ("USER".equalsIgnoreCase(g.getGranteeType()) && Objects.equals(g.getGranteeId(), userId))
                    || ("TEAM".equalsIgnoreCase(g.getGranteeType()) && myTeamIds.contains(g.getGranteeId()));
            if (!granteeMatches) {
                continue;
            }
            if (minPermissionLevel != null && !grantMeetsLevel(g.getPermissionLevel(), minPermissionLevel)) {
                continue;
            }
            return true;
        }
        return false;
    }

    private boolean grantMeetsLevel(String actualLevel, String minLevel) {
        int actualRank = permissionRank(actualLevel);
        int minRank = permissionRank(minLevel);
        return actualRank >= minRank;
    }

    private int permissionRank(String level) {
        if (level == null) {
            return 1;
        }
        return switch (level.trim().toUpperCase(Locale.ROOT)) {
            case "MANAGER", "ADMIN", "MANAGE" -> 3;
            case "CONTRIBUTOR", "EDIT" -> 2;
            default -> 1; // VIEWER
        };
    }

    @Transactional(readOnly = true)
    public boolean hasTaskAccessGrant(AccessContext ctx, Task task) {
        return findMatchingTaskAccessGrant(ctx, task).isPresent();
    }

    private Optional<ProjectTaskAccess> findMatchingTaskAccessGrant(AccessContext ctx, Task task) {
        if (ctx == null || task == null || ctx.organization() == null || ctx.user() == null) {
            return Optional.empty();
        }
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        Set<UUID> myTeamIds = resolveActiveTeamIds(ctx);
        Instant now = Instant.now();
        for (ProjectTaskAccess pta : projectTaskAccessRepository.findActiveByOrganizationIdAndTaskId(orgId, task.getId())) {
            if (pta.getGrant() != null && !pta.getGrant().isCurrentlyEffective(now)) {
                continue;
            }
            boolean matches = ("USER".equalsIgnoreCase(pta.getGranteeType()) && Objects.equals(pta.getGranteeId(), userId))
                    || ("TEAM".equalsIgnoreCase(pta.getGranteeType()) && myTeamIds.contains(pta.getGranteeId()));
            if (matches) {
                return Optional.of(pta);
            }
        }
        return Optional.empty();
    }

    @Transactional(readOnly = true)
    public boolean canViewProjectDocument(AccessContext ctx, ProjectDocument doc) {
        if (ctx == null || doc == null || ctx.organization() == null || ctx.user() == null) {
            return false;
        }
        if (doc.getOrganization() == null || !Objects.equals(doc.getOrganization().getId(), ctx.organization().getId())) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        if (!hasModulePermission(ctx, MODULE_DOCUMENTS, ACTION_VIEW,
                doc.getProject() != null ? PermissionScopeType.PROJECT : PermissionScopeType.BUSINESS_UNIT,
                doc.getProject() != null ? doc.getProject().getId() : null)) {
            return false;
        }
        UUID userId = ctx.user().getId();
        if (doc.getAuthor() != null && Objects.equals(doc.getAuthor().getId(), userId)) {
            return true;
        }
        for (ProjectDocumentCollaborator col : projectDocumentCollaboratorRepository.findByDocumentId(doc.getId())) {
            if (col.getUser() != null && Objects.equals(col.getUser().getId(), userId)) {
                return true;
            }
        }
        if (doc.getProject() == null) {
            return true;
        }
        if (canViewProject(ctx, doc.getProject())) {
            return true;
        }
        Set<UUID> myTeamIds = resolveActiveTeamIds(ctx);
        Instant now = Instant.now();
        for (ProjectDocumentAccess pda : projectDocumentAccessRepository.findActiveByOrganizationIdAndDocumentId(ctx.organization().getId(), doc.getId())) {
            if (pda.getGrant() != null && !pda.getGrant().isCurrentlyEffective(now)) {
                continue;
            }
            if (("USER".equalsIgnoreCase(pda.getGranteeType()) && Objects.equals(pda.getGranteeId(), userId))
                    || ("TEAM".equalsIgnoreCase(pda.getGranteeType()) && myTeamIds.contains(pda.getGranteeId()))) {
                return true;
            }
        }
        for (TaskLinkedDocument tld : taskLinkedDocumentRepository.findByDocumentIdWithTask(doc.getId())) {
            if (tld.getTask() != null && canViewTask(ctx, tld.getTask())) {
                return true;
            }
        }
        return false;
    }

    @Transactional(readOnly = true)
    public boolean canAssignProjectToScope(AccessContext ctx, Department department, Team team) {
        if (ctx == null || ctx.organization() == null || ctx.user() == null) {
            return false;
        }
        if (!hasModulePermission(ctx, MODULE_PROJECTS, ACTION_CREATE)) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN) {
            return true;
        }
        if (team != null) {
            if (ctx.role() == MembershipRole.MANAGER) {
                return isTeamInManagerScope(ctx, team);
            }
            if (isDepartmentLeader(ctx, team.getDepartment()) || isTeamLeader(ctx, team)) {
                return true;
            }
            // Delegated creator (e.g. via user permission override) within their own active team
            return isTeamMember(ctx, team);
        }
        if (department != null) {
            if (ctx.role() == MembershipRole.MANAGER) {
                return isDepartmentInManagerScope(ctx, department);
            }
            return isDepartmentLeader(ctx, department) || isDepartmentMember(ctx, department);
        }
        return hasModulePermission(ctx, MODULE_PROJECTS, ACTION_CREATE);
    }

    public void requireCanAssignProjectToScope(AccessContext ctx, Department department, Team team) {
        if (!canAssignProjectToScope(ctx, department, team)) {
            throw new ForbiddenException("You do not have permission to allocate a project to this department or team");
        }
    }

    @Transactional(readOnly = true)
    public boolean canManageProjectAccess(AccessContext ctx, Project project) {
        return canEditProject(ctx, project);
    }

    public void requireCanManageProjectAccess(AccessContext ctx, Project project) {
        if (!canManageProjectAccess(ctx, project)) {
            throw new ForbiddenException("You do not have permission to manage project team allocation or access grants");
        }
    }

    @Transactional(readOnly = true)
    public boolean canChangeProjectLead(AccessContext ctx, Project project) {
        if (!canEditProject(ctx, project)) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN) {
            return true;
        }
        if (project.getOwner() != null && Objects.equals(project.getOwner().getId(), ctx.user().getId())) {
            return true;
        }
        if (ctx.employee() == null) {
            return false;
        }
        UUID orgId = ctx.organization().getId();
        if (project.getDepartmentId() != null) {
            boolean leadsDept = departmentHeadAssignmentRepository.existsByDepartmentIdAndEmployeeIdAndActiveTrue(
                    project.getDepartmentId(), ctx.employee().getId())
                    || departmentRepository.findByIdAndOrganizationId(project.getDepartmentId(), orgId)
                            .map(d -> isDepartmentLeader(ctx, d))
                            .orElse(false);
            if (leadsDept) {
                return true;
            }
        }
        for (ProjectTeamAssignment link : projectTeamAssignmentRepository.findByProjectIdWithTeam(project.getId())) {
            Team linkTeam = link.getTeam();
            if (linkTeam != null && STATUS_ACTIVE.equalsIgnoreCase(linkTeam.getStatus())
                    && isDepartmentLeader(ctx, linkTeam.getDepartment())) {
                return true;
            }
        }
        return false;
    }

    public void requireCanChangeProjectLead(AccessContext ctx, Project project) {
        if (!canChangeProjectLead(ctx, project)) {
            throw new ForbiddenException("Only Department Heads, Organization Admins, or Owners can change the project Team Lead");
        }
    }

    @Transactional(readOnly = true)
    public boolean canViewTask(AccessContext ctx, Task task) {
        if (ctx == null || task == null || ctx.organization() == null || ctx.user() == null) {
            return false;
        }
        if (task.getOrganization() != null
                && !Objects.equals(task.getOrganization().getId(), ctx.organization().getId())) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        PermissionScopeType scopeType = task.getProject() != null ? PermissionScopeType.PROJECT : PermissionScopeType.BUSINESS_UNIT;
        UUID scopeId = task.getProject() != null ? task.getProject().getId() : null;
        if (!hasModulePermission(ctx, MODULE_TASKS, ACTION_VIEW, scopeType, scopeId)) {
            return false;
        }
        UUID userId = ctx.user().getId();
        boolean isAssignee = task.getAssignee() != null && Objects.equals(task.getAssignee().getId(), userId);
        boolean isCreator = task.getCreator() != null && Objects.equals(task.getCreator().getId(), userId);
        if (isAssignee || isCreator) {
            return true;
        }
        if (task.getProject() != null) {
            return canViewProject(ctx, task.getProject()) || hasTaskAccessGrant(ctx, task);
        }
        if (ctx.role() == MembershipRole.ADMIN) {
            return true;
        }
        if (task.getAssignee() != null) {
            Optional<Employee> assigneeEmp = employeeRepository.findByOrganizationIdAndUserId(
                    ctx.organization().getId(), task.getAssignee().getId());
            if (assigneeEmp.isPresent()) {
                if (ctx.role() == MembershipRole.MANAGER) {
                    return isEmployeeInManagerScope(ctx, assigneeEmp.get());
                }
                if (isEmployeeInLedDepartment(ctx, assigneeEmp.get())) {
                    return true;
                }
                // Team Lead sees team member tasks within their team
                return leadsEmployeeTeam(ctx, assigneeEmp.get());
            }
        }
        return false;
    }

    @Transactional(readOnly = true)
    public boolean canEditTask(AccessContext ctx, Task task) {
        if (ctx == null || task == null) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        if (!canViewTask(ctx, task)) {
            return false;
        }
        UUID userId = ctx.user().getId();
        PermissionScopeType scopeType = task.getProject() != null ? PermissionScopeType.PROJECT : PermissionScopeType.BUSINESS_UNIT;
        UUID scopeId = task.getProject() != null ? task.getProject().getId() : null;
        if (ctx.role() == MembershipRole.ADMIN && hasModulePermission(ctx, MODULE_TASKS, ACTION_EDIT, scopeType, scopeId)) {
            return true;
        }
        // Assignee can update their own task status / work if Tasks.edit enabled
        if (task.getAssignee() != null && Objects.equals(task.getAssignee().getId(), userId)
                && hasModulePermission(ctx, MODULE_TASKS, ACTION_EDIT, scopeType, scopeId)) {
            return true;
        }
        // Explicit task-level grant with canEdit=true
        Optional<ProjectTaskAccess> taskGrant = findMatchingTaskAccessGrant(ctx, task);
        if (taskGrant.isPresent() && taskGrant.get().isCanEdit()
                && hasModulePermission(ctx, MODULE_TASKS, ACTION_EDIT, scopeType, scopeId)) {
            return true;
        }
        // Creator of an unassigned personal task
        if (task.getAssignee() == null && task.getCreator() != null
                && Objects.equals(task.getCreator().getId(), userId)) {
            return true;
        }
        // Separate Project Roles (OWNER / MANAGER)
        Project p = task.getProject();
        if (p != null) {
            if ((p.getOwner() != null && Objects.equals(p.getOwner().getId(), userId))
                    || (p.getTeamLead() != null && Objects.equals(p.getTeamLead().getId(), userId))) {
                return true;
            }
            List<ProjectMember> members = projectMemberRepository.findByOrganizationIdAndProjectIdAndStatus(
                    ctx.organization().getId(), p.getId(), STATUS_ACTIVE);
            for (ProjectMember pm : members) {
                if (pm.getUser() != null && Objects.equals(pm.getUser().getId(), userId)) {
                    String pr = pm.getRole() != null ? pm.getRole().toUpperCase(Locale.ROOT) : "";
                    if (pr.contains("OWNER") || pr.contains("MANAGER")) {
                        return true;
                    }
                }
            }
            if (hasEffectiveProjectGrant(ctx, p, true, "MANAGER")) {
                return true;
            }
        }
        if (ctx.role() == MembershipRole.MANAGER) {
            ManagerScopeSnapshot scope = loadManagerScope(ctx);
            return scope.canManageWork() && hasModulePermission(ctx, MODULE_TASKS, ACTION_EDIT, scopeType, scopeId);
        }
        // Department Head / Team Lead within scoped hierarchy when policy permits
        if (task.getAssignee() != null) {
            Optional<Employee> assigneeEmp = employeeRepository.findByOrganizationIdAndUserId(
                    ctx.organization().getId(), task.getAssignee().getId());
            if (assigneeEmp.isPresent()) {
                if (isEmployeeInLedDepartment(ctx, assigneeEmp.get())
                        && hasRoleTemplatePermission(ctx.organization(), HierarchyRoleTemplateCatalog.ROLE_DEPT_HEAD, MODULE_TASKS, ACTION_EDIT)) {
                    return true;
                }
                if (leadsEmployeeTeam(ctx, assigneeEmp.get())
                        && hasRoleTemplatePermission(ctx.organization(), HierarchyRoleTemplateCatalog.ROLE_TEAM_LEAD, MODULE_TASKS, ACTION_EDIT)) {
                    return true;
                }
            }
        }
        return false;
    }

    public void requireCanEditTask(AccessContext ctx, Task task) {
        if (!canEditTask(ctx, task)) {
            throw new ForbiddenException("You do not have permission to modify this task");
        }
    }

    /**
     * Checks whether the caller may edit/manage a project's settings, specification, teams, or lifecycle status.
     */
    @Transactional(readOnly = true)
    public boolean canEditProject(AccessContext ctx, Project project) {
        if (ctx == null || project == null || ctx.organization() == null || ctx.user() == null) {
            return false;
        }
        if (project.getOrganization() == null
                || !Objects.equals(project.getOrganization().getId(), ctx.organization().getId())) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        Optional<Boolean> explicitEditOverride = evaluateUserOverride(
                orgId, userId, MODULE_PROJECTS, ACTION_EDIT, PermissionScopeType.PROJECT, project.getId());
        if (explicitEditOverride.isPresent() && !explicitEditOverride.get()) {
            return false;
        }
        if (!canViewProject(ctx, project)) {
            return false;
        }
        if (ctx.role() == MembershipRole.ADMIN && hasModulePermission(ctx, MODULE_PROJECTS, ACTION_EDIT, PermissionScopeType.PROJECT, project.getId())) {
            return true;
        }
        if ((project.getOwner() != null && Objects.equals(project.getOwner().getId(), userId))
                || (project.getTeamLead() != null && Objects.equals(project.getTeamLead().getId(), userId))
                || (project.getCreatedBy() != null && Objects.equals(project.getCreatedBy().getId(), userId))) {
            return true;
        }
        for (ProjectMember pm : projectMemberRepository.findByOrganizationIdAndProjectIdAndStatus(
                orgId, project.getId(), STATUS_ACTIVE)) {
            if (pm.getUser() != null && Objects.equals(pm.getUser().getId(), userId)) {
                String pr = pm.getRole() != null ? pm.getRole().toUpperCase(Locale.ROOT) : "";
                if (pr.contains("OWNER") || pr.contains("MANAGER")) {
                    return true;
                }
            }
        }
        if (hasEffectiveProjectGrant(ctx, project, true, "MANAGER")) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER) {
            ManagerScopeSnapshot scope = loadManagerScope(ctx);
            return scope.canManageWork() && hasModulePermission(ctx, MODULE_PROJECTS, ACTION_EDIT, PermissionScopeType.PROJECT, project.getId());
        }
        if (ctx.employee() != null) {
            if (project.getDepartmentId() != null) {
                boolean leadsDept = departmentHeadAssignmentRepository.existsByDepartmentIdAndEmployeeIdAndActiveTrue(
                        project.getDepartmentId(), ctx.employee().getId())
                        || departmentRepository.findByIdAndOrganizationId(project.getDepartmentId(), orgId)
                                .map(d -> isDepartmentLeader(ctx, d))
                                .orElse(false);
                if (leadsDept && hasRoleTemplatePermission(ctx.organization(),
                        HierarchyRoleTemplateCatalog.ROLE_DEPT_HEAD, MODULE_PROJECTS, ACTION_EDIT)) {
                    return true;
                }
            }
            for (ProjectTeamAssignment link : projectTeamAssignmentRepository.findByProjectIdWithTeam(project.getId())) {
                Team linkTeam = link.getTeam();
                if (linkTeam == null || !STATUS_ACTIVE.equalsIgnoreCase(linkTeam.getStatus())) {
                    continue;
                }
                if (isDepartmentLeader(ctx, linkTeam.getDepartment())
                        && hasRoleTemplatePermission(ctx.organization(),
                                HierarchyRoleTemplateCatalog.ROLE_DEPT_HEAD, MODULE_PROJECTS, ACTION_EDIT)) {
                    return true;
                }
                if (isTeamLeader(ctx, linkTeam)
                        && hasRoleTemplatePermission(ctx.organization(),
                                HierarchyRoleTemplateCatalog.ROLE_TEAM_LEAD, MODULE_PROJECTS, ACTION_EDIT)) {
                    return true;
                }
            }
            if (project.getTeamId() != null) {
                Optional<Team> directTeam = teamRepository.findByIdAndOrganizationId(project.getTeamId(), orgId);
                if (directTeam.isPresent() && STATUS_ACTIVE.equalsIgnoreCase(directTeam.get().getStatus())
                        && isTeamLeader(ctx, directTeam.get())
                        && hasRoleTemplatePermission(ctx.organization(),
                                HierarchyRoleTemplateCatalog.ROLE_TEAM_LEAD, MODULE_PROJECTS, ACTION_EDIT)) {
                    return true;
                }
            }
        }
        return false;
    }

    public void requireCanEditProject(AccessContext ctx, Project project) {
        if (!canEditProject(ctx, project)) {
            throw new ForbiddenException("You do not have permission to edit this project");
        }
    }

    /**
     * Checks whether the caller is authorized to change a project's lifecycle status
     * (Assigned Team Lead, Department Head of the project's department, authorized Org Admin, or Owner).
     * Ordinary employees and project members cannot change project status.
     */
    public boolean canChangeProjectStatus(AccessContext ctx, Project project) {
        if (ctx == null || project == null || ctx.organization() == null || ctx.user() == null) {
            return false;
        }
        if (project.getOrganization() == null
                || !Objects.equals(project.getOrganization().getId(), ctx.organization().getId())) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();
        Optional<Boolean> explicitEditOverride = evaluateUserOverride(
                orgId, userId, MODULE_PROJECTS, ACTION_EDIT, PermissionScopeType.PROJECT, project.getId());
        if (explicitEditOverride.isPresent() && !explicitEditOverride.get()) {
            return false;
        }
        if (!canViewProject(ctx, project)) {
            return false;
        }
        if (ctx.role() == MembershipRole.ADMIN
                && hasModulePermission(ctx, MODULE_PROJECTS, ACTION_EDIT, PermissionScopeType.PROJECT, project.getId())) {
            return true;
        }
        if (project.getTeamLead() != null && Objects.equals(project.getTeamLead().getId(), userId)) {
            return true;
        }
        if (hasEffectiveProjectGrant(ctx, project, true, "MANAGER")) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER) {
            ManagerScopeSnapshot scope = loadManagerScope(ctx);
            return scope.canManageWork()
                    && hasModulePermission(ctx, MODULE_PROJECTS, ACTION_EDIT, PermissionScopeType.PROJECT, project.getId());
        }
        if (ctx.employee() != null) {
            if (project.getDepartmentId() != null) {
                boolean leadsDept = departmentHeadAssignmentRepository.existsByDepartmentIdAndEmployeeIdAndActiveTrue(
                        project.getDepartmentId(), ctx.employee().getId())
                        || departmentRepository.findByIdAndOrganizationId(project.getDepartmentId(), orgId)
                                .map(d -> isDepartmentLeader(ctx, d))
                                .orElse(false);
                if (leadsDept && hasRoleTemplatePermission(ctx.organization(),
                        HierarchyRoleTemplateCatalog.ROLE_DEPT_HEAD, MODULE_PROJECTS, ACTION_EDIT)) {
                    return true;
                }
            }
            for (ProjectTeamAssignment link : projectTeamAssignmentRepository.findByProjectIdWithTeam(project.getId())) {
                Team linkTeam = link.getTeam();
                if (linkTeam == null || !STATUS_ACTIVE.equalsIgnoreCase(linkTeam.getStatus())) {
                    continue;
                }
                if (isDepartmentLeader(ctx, linkTeam.getDepartment())
                        && hasRoleTemplatePermission(ctx.organization(),
                                HierarchyRoleTemplateCatalog.ROLE_DEPT_HEAD, MODULE_PROJECTS, ACTION_EDIT)) {
                    return true;
                }
                if (isTeamLeader(ctx, linkTeam)
                        && hasRoleTemplatePermission(ctx.organization(),
                                HierarchyRoleTemplateCatalog.ROLE_TEAM_LEAD, MODULE_PROJECTS, ACTION_EDIT)) {
                    return true;
                }
            }
            if (project.getTeamId() != null) {
                Optional<Team> directTeam = teamRepository.findByIdAndOrganizationId(project.getTeamId(), orgId);
                if (directTeam.isPresent() && STATUS_ACTIVE.equalsIgnoreCase(directTeam.get().getStatus())
                        && isTeamLeader(ctx, directTeam.get())
                        && hasRoleTemplatePermission(ctx.organization(),
                                HierarchyRoleTemplateCatalog.ROLE_TEAM_LEAD, MODULE_PROJECTS, ACTION_EDIT)) {
                    return true;
                }
            }
        }
        return false;
    }

    public void requireCanChangeProjectStatus(AccessContext ctx, Project project) {
        if (!canChangeProjectStatus(ctx, project)) {
            throw new ForbiddenException("Only the assigned Team Lead, Department Head, or authorized Admin/Owner can change project status");
        }
    }

    /**
     * Checks whether the caller may see another user within organization hierarchy constraints.
     */
    @Transactional(readOnly = true)
    public boolean canViewUserInHierarchy(AccessContext ctx, User targetUser) {
        if (ctx == null || targetUser == null) {
            return false;
        }
        if (Objects.equals(ctx.user().getId(), targetUser.getId())
                || ctx.role() == MembershipRole.OWNER
                || (ctx.role() == MembershipRole.ADMIN && hasModulePermission(ctx, MODULE_EMPLOYEES, ACTION_VIEW))) {
            return true;
        }
        Optional<Employee> empOpt = employeeRepository.findByOrganizationIdAndUserId(
                ctx.organization().getId(), targetUser.getId());
        if (empOpt.isPresent()) {
            return canViewEmployee(ctx, empOpt.get());
        }
        return ctx.role() == MembershipRole.MANAGER && loadManagerScope(ctx).orgWide();
    }

    /**
     * Checks whether the caller can assign a task in the given project to targetAssignee.
     */
    @Transactional(readOnly = true)
    public boolean canAssignTask(AccessContext ctx, Project project, User targetAssignee) {
        if (ctx == null || targetAssignee == null) {
            return false;
        }
        if (Objects.equals(ctx.user().getId(), targetAssignee.getId())) {
            return hasModulePermission(ctx, MODULE_TASKS, ACTION_CREATE);
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        if (ctx.role() == MembershipRole.ADMIN && hasModulePermission(ctx, MODULE_TASKS, ACTION_EDIT)) {
            return true;
        }
        if (project != null && canEditProject(ctx, project)) {
            return true;
        }
        Optional<Employee> targetEmp = employeeRepository.findByOrganizationIdAndUserId(
                ctx.organization().getId(), targetAssignee.getId());
        if (ctx.role() == MembershipRole.MANAGER) {
            ManagerScopeSnapshot scope = loadManagerScope(ctx);
            return scope.canManageWork()
                    && hasModulePermission(ctx, MODULE_TASKS, ACTION_EDIT)
                    && (targetEmp.isEmpty() || isEmployeeInManagerScope(ctx, targetEmp.get()));
        }
        if (targetEmp.isPresent()) {
            if (isEmployeeInLedDepartment(ctx, targetEmp.get())
                    && hasRoleTemplatePermission(ctx.organization(),
                            HierarchyRoleTemplateCatalog.ROLE_DEPT_HEAD, MODULE_TASKS, ACTION_EDIT)) {
                return true;
            }
            if (leadsEmployeeTeam(ctx, targetEmp.get())
                    && hasRoleTemplatePermission(ctx.organization(),
                            HierarchyRoleTemplateCatalog.ROLE_TEAM_LEAD, MODULE_TASKS, ACTION_EDIT)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Enforces hierarchy and project-level visibility for workspace activity feed items.
     */
    @Transactional(readOnly = true)
    public boolean canViewActivityEvent(AccessContext ctx, ActivityEvent ev) {
        if (ctx == null || ev == null) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        if (ev.getProject() != null) {
            return canViewProject(ctx, ev.getProject());
        }
        if (ev.getActor() != null && Objects.equals(ev.getActor().getId(), ctx.user().getId())) {
            return true;
        }
        if (ctx.role() == MembershipRole.ADMIN && hasModulePermission(ctx, MODULE_PROJECTS, ACTION_VIEW)) {
            return true;
        }
        UUID orgId = ctx.organization().getId();
        String entityType = ev.getEntityType() != null ? ev.getEntityType().toUpperCase(Locale.ROOT) : "";
        if ("ORGANIZATION".equals(entityType) || "INVITATION".equals(entityType)
                || "ROLE".equals(entityType) || "PERMISSION".equals(entityType) || "SETTINGS".equals(entityType)) {
            return false;
        }
        if ("DEPARTMENT".equals(entityType) && ev.getEntityId() != null) {
            return departmentRepository.findByIdAndOrganizationId(ev.getEntityId(), orgId)
                    .map(d -> canViewDepartment(ctx, d))
                    .orElse(false);
        }
        if ("TEAM".equals(entityType) && ev.getEntityId() != null) {
            return teamRepository.findByIdAndOrganizationId(ev.getEntityId(), orgId)
                    .map(t -> canViewTeam(ctx, t))
                    .orElse(false);
        }
        if ("EMPLOYEE".equals(entityType) && ev.getEntityId() != null) {
            if (ctx.role() == MembershipRole.MEMBER && !isDepartmentHeadOrAssistant(ctx) && !isAnyTeamLead(ctx)) {
                return false;
            }
            return employeeRepository.findByIdAndOrganizationId(ev.getEntityId(), orgId)
                    .map(e -> canViewEmployee(ctx, e))
                    .orElse(false);
        }
        if (ev.getActor() != null) {
            Optional<Employee> actorEmp = employeeRepository.findByOrganizationIdAndUserId(orgId, ev.getActor().getId());
            if (actorEmp.isPresent()) {
                if (ctx.role() == MembershipRole.MANAGER) {
                    return isEmployeeInManagerScope(ctx, actorEmp.get());
                }
                if (isEmployeeInLedDepartment(ctx, actorEmp.get()) || leadsEmployeeTeam(ctx, actorEmp.get())) {
                    return true;
                }
                if (("DAILY_UPDATE".equals(entityType) || "CALENDAR_EVENT".equals(entityType))
                        && sharesActiveTeam(ctx, actorEmp.get())) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Checks whether the caller can view a calendar event based on hierarchy, team/project scope, or invitation.
     */
    @Transactional(readOnly = true)
    public boolean canViewCalendarEvent(AccessContext ctx, CalendarEvent ev) {
        if (ctx == null || ev == null) {
            return false;
        }
        UUID userId = ctx.user().getId();
        boolean isCreator = ev.getUser() != null && Objects.equals(ev.getUser().getId(), userId);
        if ("personal".equalsIgnoreCase(ev.getCategory()) && ev.getUser() != null) {
            return isCreator;
        }
        if (isCreator || ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        if (!hasModulePermission(ctx, MODULE_CALENDAR, ACTION_VIEW)) {
            return false;
        }
        if (ctx.role() == MembershipRole.ADMIN) {
            return true;
        }
        if (isUserInvitedOnCalendarEvent(ctx.user(), ev)) {
            return true;
        }
        String cat = ev.getCategory() != null ? ev.getCategory().toLowerCase(Locale.ROOT) : "";
        if (cat.contains("company") || cat.contains("holiday") || cat.contains("organization")) {
            return true;
        }
        UUID orgId = ctx.organization().getId();
        if (ev.getProject() != null && !ev.getProject().isBlank()) {
            String projName = ev.getProject().trim();
            Optional<Project> matching = projectRepository.findByOrganizationIdWithDetails(orgId).stream()
                    .filter(p -> p.getName() != null && p.getName().equalsIgnoreCase(projName))
                    .findFirst();
            if (matching.isPresent()) {
                return canViewProject(ctx, matching.get());
            }
        }
        if (ev.getUser() != null) {
            Optional<Employee> organizerEmp = employeeRepository.findByOrganizationIdAndUserId(orgId, ev.getUser().getId());
            if (organizerEmp.isPresent()) {
                if (ctx.role() == MembershipRole.MANAGER) {
                    return isEmployeeInManagerScope(ctx, organizerEmp.get());
                }
                if (isEmployeeInLedDepartment(ctx, organizerEmp.get()) || leadsEmployeeTeam(ctx, organizerEmp.get())) {
                    return true;
                }
                if (cat.contains("team") && sharesActiveTeam(ctx, organizerEmp.get())) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Checks whether the caller is allowed to modify or delete a calendar event.
     */
    @Transactional(readOnly = true)
    public void requireCanEditCalendarEvent(AccessContext ctx, CalendarEvent ev) {
        if (!canViewCalendarEvent(ctx, ev)) {
            throw new ForbiddenException("You do not have permission to access this calendar event");
        }
        if (ev.isExternalEvent()) {
            throw new BadRequestException("Imported external calendar events are read-only in BRICK");
        }
        UUID userId = ctx.user().getId();
        if ("personal".equalsIgnoreCase(ev.getCategory()) && ev.getUser() != null
                && !Objects.equals(ev.getUser().getId(), userId)) {
            throw new ForbiddenException("You do not have permission to modify another user's personal calendar event");
        }
        boolean isCreator = ev.getUser() != null && Objects.equals(ev.getUser().getId(), userId);
        if (isCreator || ctx.role() == MembershipRole.OWNER) {
            return;
        }
        if (ctx.role() == MembershipRole.ADMIN && hasModulePermission(ctx, MODULE_CALENDAR, ACTION_EDIT)) {
            return;
        }
        if (ctx.role() == MembershipRole.MANAGER && hasModulePermission(ctx, MODULE_CALENDAR, ACTION_EDIT)) {
            return;
        }
        throw new ForbiddenException("Only the event organizer or authorized calendar administrators can modify this event");
    }

    private boolean isUserInvitedOnCalendarEvent(User user, CalendarEvent ev) {
        if (user == null || ev == null) {
            return false;
        }
        String combined = ((ev.getAttendees() != null ? ev.getAttendees() : "") + " "
                + (ev.getAttendeesJson() != null ? ev.getAttendeesJson() : "")).toLowerCase(Locale.ROOT);
        if (combined.isBlank()) {
            return false;
        }
        if (user.getEmail() != null && !user.getEmail().isBlank()
                && combined.contains(user.getEmail().toLowerCase(Locale.ROOT))) {
            return true;
        }
        return user.getFullName() != null && !user.getFullName().isBlank()
                && combined.contains(user.getFullName().toLowerCase(Locale.ROOT));
    }

    public boolean leadsEmployeeTeam(AccessContext ctx, Employee target) {
        if (ctx == null || ctx.employee() == null || target == null) {
            return false;
        }
        UUID orgId = ctx.organization().getId();
        Set<UUID> myLedTeams = teamLeadAssignmentRepository.findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(orgId, ctx.employee().getId())
                .stream()
                .map(a -> a.getTeam().getId())
                .collect(java.util.stream.Collectors.toSet());
        if (myLedTeams.isEmpty()) {
            return false;
        }
        return teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(orgId, target.getId()).stream()
                .anyMatch(tm -> myLedTeams.contains(tm.getTeam().getId()));
    }

    public record OperationalRoleInfo(String code, String label) {}

    @Transactional(readOnly = true)
    public boolean isHrOrOperations(AccessContext ctx) {
        if (ctx == null || ctx.organization() == null || ctx.user() == null) {
            return false;
        }
        Optional<Boolean> empEditOverride = evaluateUserOverride(
                ctx.organization().getId(), ctx.user().getId(), MODULE_EMPLOYEES, ACTION_EDIT);
        if (Boolean.TRUE.equals(empEditOverride.orElse(false))) {
            return true;
        }
        if (ctx.role() == MembershipRole.ADMIN && hasModulePermission(ctx, MODULE_EMPLOYEES, ACTION_EDIT)) {
            return true;
        }
        Employee emp = ctx.employee();
        if (emp != null) {
            String role = emp.getRoleTitle() != null ? emp.getRoleTitle().toLowerCase(Locale.ROOT) : "";
            String title = emp.getJobTitle() != null ? emp.getJobTitle().toLowerCase(Locale.ROOT) : "";
            String dept = emp.getDepartment() != null && emp.getDepartment().getName() != null
                    ? emp.getDepartment().getName().toLowerCase(Locale.ROOT) : "";
            boolean hrIdentity = role.contains("hr") || role.contains("human resources")
                    || title.contains("human resources") || title.contains("hr ") || title.equals("hr")
                    || dept.contains("human resources");
            return hrIdentity && hasModulePermission(ctx, MODULE_EMPLOYEES, ACTION_VIEW);
        }
        return false;
    }

    @Transactional(readOnly = true)
    public OperationalRoleInfo resolveOperationalRole(AccessContext ctx) {
        if (ctx == null) {
            return new OperationalRoleInfo("EMPLOYEE", "Employee");
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return new OperationalRoleInfo("OWNER", "Business Unit Owner");
        }
        if (isDepartmentHeadOrAssistant(ctx)) {
            return new OperationalRoleInfo("DEPARTMENT_HEAD", "Department Head");
        }
        if (ctx.role() == MembershipRole.MANAGER) {
            return new OperationalRoleInfo("MANAGER", "Manager");
        }
        if (isAnyTeamLead(ctx)) {
            return new OperationalRoleInfo("TEAM_LEAD", "Team Lead");
        }
        if (isHrOrOperations(ctx)) {
            return new OperationalRoleInfo("HR", "HR / Operations");
        }
        if (ctx.role() == MembershipRole.ADMIN) {
            return new OperationalRoleInfo("ADMIN", "Organization Admin");
        }
        return new OperationalRoleInfo("EMPLOYEE", "Employee");
    }

    @Transactional(readOnly = true)
    public OperationalRoleInfo resolveOperationalRoleForEmployee(Organization org, Employee emp) {
        if (org == null || emp == null) {
            return new OperationalRoleInfo("EMPLOYEE", "Employee");
        }
        MembershipRole orgRole = MembershipRole.MEMBER;
        if (emp.getUser() != null) {
            orgRole = membershipRepository.findByOrganizationIdAndUserId(org.getId(), emp.getUser().getId())
                    .map(OrganizationMembership::getRole)
                    .orElse(MembershipRole.MEMBER);
        }
        if (orgRole == MembershipRole.OWNER) {
            return new OperationalRoleInfo("OWNER", "Business Unit Owner");
        }
        if (emp.getUser() != null) {
            List<UserRoleAssignment> activeAssignments = userRoleAssignmentRepository
                    .findActiveByOrganizationIdAndUserId(org.getId(), emp.getUser().getId());
            if (!activeAssignments.isEmpty() && activeAssignments.get(0).getRole() != null) {
                OrgRole assigned = activeAssignments.get(0).getRole();
                return new OperationalRoleInfo(assigned.getCode(), assigned.getName());
            }
        }
        if (orgRole == MembershipRole.ADMIN) {
            return new OperationalRoleInfo("ADMIN", "Organization Admin");
        }
        if (!departmentHeadAssignmentRepository.findActiveByOrganizationIdAndEmployeeId(org.getId(), emp.getId()).isEmpty()) {
            return new OperationalRoleInfo("DEPARTMENT_HEAD", "Department Head");
        }
        if (orgRole == MembershipRole.MANAGER) {
            return new OperationalRoleInfo("MANAGER", "Manager");
        }
        if (!teamLeadAssignmentRepository.findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(org.getId(), emp.getId()).isEmpty()) {
            return new OperationalRoleInfo("TEAM_LEAD", "Team Lead");
        }
        String role = emp.getRoleTitle() != null ? emp.getRoleTitle().toLowerCase(Locale.ROOT) : "";
        String title = emp.getJobTitle() != null ? emp.getJobTitle().toLowerCase(Locale.ROOT) : "";
        String dept = emp.getDepartment() != null && emp.getDepartment().getName() != null
                ? emp.getDepartment().getName().toLowerCase(Locale.ROOT) : "";
        if (role.contains("hr") || title.contains("human resources") || dept.contains("human resources")) {
            return new OperationalRoleInfo("HR", "HR / Operations");
        }
        return new OperationalRoleInfo("EMPLOYEE", "Employee");
    }

    public boolean isDepartmentHeadOrAssistant(AccessContext ctx) {
        return ctx != null && ctx.employee() != null
                && !departmentHeadAssignmentRepository.findActiveByOrganizationIdAndEmployeeId(
                        ctx.organization().getId(), ctx.employee().getId()).isEmpty();
    }

    public boolean isAnyTeamLead(AccessContext ctx) {
        return ctx != null && ctx.employee() != null
                && !teamLeadAssignmentRepository.findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(
                        ctx.organization().getId(), ctx.employee().getId()).isEmpty();
    }

    public boolean canManageOrganizationAdmin(AccessContext ctx) {
        if (ctx == null) {
            return false;
        }
        return ctx.role() == MembershipRole.OWNER
                || (ctx.role() == MembershipRole.ADMIN && hasModulePermission(ctx, MODULE_SETTINGS, ACTION_EDIT));
    }

    public boolean canManagePermissions(AccessContext ctx) {
        if (ctx == null) {
            return false;
        }
        return ctx.role() == MembershipRole.OWNER
                || (ctx.role() == MembershipRole.ADMIN && hasModulePermission(ctx, MODULE_PERMISSIONS, ACTION_EDIT));
    }

    public void requireCanManageOrganizationEmployees(AccessContext ctx) {
        boolean isPermittedManager = ctx.role() == MembershipRole.MANAGER
                && hasModulePermission(ctx, MODULE_EMPLOYEES, ACTION_EDIT)
                && loadManagerScope(ctx).orgWide();
        if (!canManageOrganizationAdmin(ctx)
                && !(ctx.role() == MembershipRole.ADMIN && hasModulePermission(ctx, MODULE_EMPLOYEES, ACTION_EDIT))
                && !isPermittedManager) {
            throw new ForbiddenException("Insufficient permissions to manage organization employees");
        }
    }

    public boolean canCreateOrganizationEmployee(AccessContext ctx) {
        if (ctx == null || ctx.organization() == null || ctx.user() == null) {
            return false;
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        if (ctx.role() == MembershipRole.ADMIN && (hasModulePermission(ctx, MODULE_EMPLOYEES, ACTION_CREATE)
                || hasModulePermission(ctx, MODULE_EMPLOYEES, ACTION_EDIT))) {
            return true;
        }
        if (ctx.role() == MembershipRole.MANAGER
                && hasModulePermission(ctx, MODULE_EMPLOYEES, ACTION_EDIT)
                && loadManagerScope(ctx).orgWide()) {
            return true;
        }
        return isDepartmentHeadOrAssistant(ctx);
    }

    public List<UUID> getLedDepartmentIds(AccessContext ctx) {
        if (ctx == null || ctx.organization() == null || ctx.employee() == null) {
            return List.of();
        }
        return departmentHeadAssignmentRepository.findActiveByOrganizationIdAndEmployeeId(
                        ctx.organization().getId(), ctx.employee().getId())
                .stream()
                .map(a -> a.getDepartment().getId())
                .distinct()
                .toList();
    }

    public void requireOrganizationAccountType(Organization org, String feature) {
        if (org != null && "PERSONAL".equalsIgnoreCase(org.getAccountType())) {
            throw new ForbiddenException(
                    feature + " is not available for personal workspaces. Create an organization workspace to use this feature.");
        }
    }

    public void requireCanCreateEmployee(AccessContext ctx, UUID departmentId) {
        if (!canCreateOrganizationEmployee(ctx)) {
            throw new ForbiddenException("Only organization owners, admins, or department heads can create employees");
        }
        if (ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN
                || (ctx.role() == MembershipRole.MANAGER && loadManagerScope(ctx).orgWide())) {
            return;
        }
        if (departmentId != null && !getLedDepartmentIds(ctx).contains(departmentId)) {
            throw new ForbiddenException("Department heads can only create employees in departments they lead");
        }
    }

    /**
     * Evaluates whether an actor can inspect another employee's security/login activity records.
     * Enforces org boundary, rejects Team Leads & Department Heads by default, and requires
     * OWNER role or explicit ADMIN Security/Permissions authorization.
     */
    @Transactional(readOnly = true)
    public boolean canViewEmployeeLoginActivity(AccessContext ctx, User targetUser) {
        if (ctx == null || ctx.organization() == null || ctx.user() == null || targetUser == null) {
            return false;
        }
        UUID orgId = ctx.organization().getId();
        boolean targetInOrg = membershipRepository
                .findByOrganizationIdAndUserId(orgId, targetUser.getId())
                .isPresent();
        if (!targetInOrg) {
            return false;
        }
        Optional<Boolean> explicitSecurityOverride = evaluateUserOverride(orgId, ctx.user().getId(), "Security", ACTION_VIEW);
        if (explicitSecurityOverride.isPresent()) {
            return explicitSecurityOverride.get();
        }
        if (ctx.role() == MembershipRole.OWNER) {
            return true;
        }
        return ctx.role() == MembershipRole.ADMIN
                && hasModulePermission(ctx, MODULE_PERMISSIONS, ACTION_VIEW);
    }

    public void requireCanViewEmployeeLoginActivity(AccessContext ctx, User targetUser) {
        if (!canViewEmployeeLoginActivity(ctx, targetUser)) {
            if (ctx != null && ctx.organization() != null && ctx.user() != null) {
                auditLogService.recordSecurityDenial(
                        ctx.organization(),
                        ctx.user(),
                        ctx.role(),
                        "LOGIN_ACTIVITY_ACCESS_DENIED",
                        "USER_SECURITY",
                        targetUser != null ? targetUser.getId() : null,
                        "Denied access to employee login activity");
            }
            throw new ForbiddenException("Access denied: insufficient security permissions to view employee login activity");
        }
    }

    public static String computeInitials(String name) {
        if (name == null || name.isBlank()) {
            return "BR";
        }
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase();
    }
}
