package com.brick.security;

import com.brick.activity.service.AuditLogService;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ConflictException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.department.entity.DepartmentHeadAssignment;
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
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.security.OrganizationAccessService.OperationalRoleInfo;
import com.brick.security.dto.AccessLevelDto;
import com.brick.security.dto.UpdateUserAccessRequestDto;
import com.brick.security.dto.UserAccessSummaryDto;
import com.brick.security.dto.UserAccessSummaryDto.ScopeRefDto;
import com.brick.security.entity.AccessLevel;
import com.brick.security.repository.AccessLevelRepository;
import com.brick.settings.dto.ManagerScopeDto;
import com.brick.settings.dto.UserPermissionOverrideDto;
import com.brick.settings.entity.ManagerScopeAssignment;
import com.brick.settings.entity.ManagerScopeType;
import com.brick.settings.entity.UserPermissionOverride;
import com.brick.settings.repository.ManagerScopeAssignmentRepository;
import com.brick.settings.repository.UserPermissionOverrideRepository;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamLeadAssignment;
import com.brick.team.entity.TeamMember;
import com.brick.team.repository.TeamLeadAssignmentRepository;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import com.brick.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/**
 * Resolves and manages L1-L5 Access Levels and organizational scopes for users.
 */
@Service
@RequiredArgsConstructor
public class AccessScopeService {

    private static final String STATUS_ACTIVE = "ACTIVE";

    private final AccessLevelRepository accessLevelRepository;
    private final OrganizationAccessService accessService;
    private final OrganizationMembershipRepository membershipRepository;
    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final DepartmentMemberRepository departmentMemberRepository;
    private final DepartmentHeadAssignmentRepository departmentHeadAssignmentRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final TeamLeadAssignmentRepository teamLeadAssignmentRepository;
    private final ManagerScopeAssignmentRepository managerScopeAssignmentRepository;
    private final UserPermissionOverrideRepository userPermissionOverrideRepository;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;

    @Transactional
    public List<AccessLevelDto> listAccessLevels() {
        accessService.requireAuthenticatedContext();
        ensureAccessLevelsSeeded();
        return accessLevelRepository.findAllByOrderByHierarchyOrderAsc().stream()
                .map(al -> AccessLevelDto.builder()
                        .id(al.getId())
                        .code(al.getCode())
                        .name(al.getName())
                        .description(al.getDescription())
                        .hierarchyOrder(al.getHierarchyOrder())
                        .defaultMembershipRole(al.getDefaultMembershipRole())
                        .scopeType(al.getScopeType())
                        .build())
                .toList();
    }

    private void ensureAccessLevelsSeeded() {
        if (accessLevelRepository.count() >= 5) {
            return;
        }
        Instant now = Instant.now();
        List<AccessLevel> defaults = List.of(
                AccessLevel.builder()
                        .id(UUID.fromString("11111111-1111-1111-1111-111111111101"))
                        .code("L1").name("BRICK Member")
                        .description("Individual contributor access across own profile, assigned tasks, invited meetings, and active team memberships.")
                        .hierarchyOrder(1).defaultMembershipRole("MEMBER").scopeType("PERSONAL").createdAt(now).build(),
                AccessLevel.builder()
                        .id(UUID.fromString("11111111-1111-1111-1111-111111111102"))
                        .code("L2").name("BRICK Team Lead")
                        .description("Operational management of specifically assigned teams, team tasks, workloads, and delivery execution.")
                        .hierarchyOrder(2).defaultMembershipRole("MEMBER").scopeType("TEAM").createdAt(now).build(),
                AccessLevel.builder()
                        .id(UUID.fromString("11111111-1111-1111-1111-111111111103"))
                        .code("L3").name("BRICK Department Head")
                        .description("Department-wide oversight across assigned department teams, Team Leads, members, and reports.")
                        .hierarchyOrder(3).defaultMembershipRole("MEMBER").scopeType("DEPARTMENT").createdAt(now).build(),
                AccessLevel.builder()
                        .id(UUID.fromString("11111111-1111-1111-1111-111111111104"))
                        .code("L4").name("BRICK Business Admin")
                        .description("Delegated business-unit administration within permissions and organizational scopes granted by the Owner.")
                        .hierarchyOrder(4).defaultMembershipRole("ADMIN").scopeType("BUSINESS_UNIT").createdAt(now).build(),
                AccessLevel.builder()
                        .id(UUID.fromString("11111111-1111-1111-1111-111111111105"))
                        .code("L5").name("BRICK Business Owner")
                        .description("Highest business-unit authority controlling departments, teams, members, delegated admins, and policies.")
                        .hierarchyOrder(5).defaultMembershipRole("OWNER").scopeType("BUSINESS_UNIT").createdAt(now).build()
        );
        for (AccessLevel def : defaults) {
            if (accessLevelRepository.findByCodeIgnoreCase(def.getCode()).isEmpty()) {
                accessLevelRepository.save(def);
            }
        }
    }

    @Transactional(readOnly = true)
    public ResolvedAccessLevel resolveAccessLevel(Organization org, User user) {
        if (org == null || user == null) {
            return new ResolvedAccessLevel("L1", "BRICK Member", 1);
        }
        Optional<OrganizationMembership> mOpt = membershipRepository.findByOrganizationIdAndUserId(org.getId(), user.getId());
        MembershipRole role = mOpt.map(OrganizationMembership::getRole).orElse(MembershipRole.MEMBER);
        if (role == MembershipRole.OWNER) {
            return new ResolvedAccessLevel("L5", "BRICK Business Owner", 5);
        }
        if (role == MembershipRole.ADMIN) {
            return new ResolvedAccessLevel("L4", "BRICK Business Admin", 4);
        }
        Employee emp = employeeRepository.findByOrganizationIdAndUserId(org.getId(), user.getId()).orElse(null);
        if (emp != null && !departmentHeadAssignmentRepository.findActiveByOrganizationIdAndEmployeeId(org.getId(), emp.getId()).isEmpty()) {
            return new ResolvedAccessLevel("L3", "BRICK Department Head", 3);
        }
        if (role == MembershipRole.MANAGER) {
            List<ManagerScopeAssignment> scopes = managerScopeAssignmentRepository
                    .findActiveByOrganizationIdAndUserIdWithDetails(org.getId(), user.getId());
            boolean deptOrOrg = scopes.stream().anyMatch(s ->
                    s.getScopeType() == ManagerScopeType.ORGANIZATION || s.getScopeType() == ManagerScopeType.DEPARTMENT);
            if (deptOrOrg) {
                return new ResolvedAccessLevel("L3", "BRICK Department Head", 3);
            }
            return new ResolvedAccessLevel("L2", "BRICK Team Lead", 2);
        }
        if (emp != null && !teamLeadAssignmentRepository.findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(org.getId(), emp.getId()).isEmpty()) {
            return new ResolvedAccessLevel("L2", "BRICK Team Lead", 2);
        }
        return new ResolvedAccessLevel("L1", "BRICK Member", 1);
    }

    @Transactional(readOnly = true)
    public UserAccessSummaryDto getUserAccessSummary(UUID targetUserOrEmployeeId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        TargetUserContext target = resolveTarget(org, targetUserOrEmployeeId);

        boolean self = Objects.equals(ctx.user().getId(), target.user().getId());
        if (!self && !accessService.canManagePermissions(ctx)) {
            if (target.employee() == null || !accessService.canViewEmployee(ctx, target.employee())) {
                throw new ForbiddenException("You do not have permission to view this user's access details");
            }
        }

        ResolvedAccessLevel level = resolveAccessLevel(org, target.user());
        OperationalRoleInfo opRole = target.employee() != null
                ? accessService.resolveOperationalRoleForEmployee(org, target.employee())
                : new OperationalRoleInfo(target.membership().getRole().name(), target.membership().getRole().name());

        List<ScopeRefDto> departments = new ArrayList<>();
        List<ScopeRefDto> teams = new ArrayList<>();
        List<ScopeRefDto> leadTeams = new ArrayList<>();
        List<ScopeRefDto> headedDepts = new ArrayList<>();

        if (target.employee() != null) {
            UUID empId = target.employee().getId();
            departmentMemberRepository.findByOrganizationIdAndEmployeeIdOrderByJoinedAtDesc(org.getId(), empId).stream()
                    .filter(dm -> STATUS_ACTIVE.equalsIgnoreCase(dm.getMembershipStatus()))
                    .forEach(dm -> departments.add(ScopeRefDto.builder()
                            .id(dm.getDepartment().getId())
                            .name(dm.getDepartment().getName())
                            .role(dm.getDepartmentRole())
                            .build()));
            teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(org.getId(), empId).forEach(tm ->
                    teams.add(ScopeRefDto.builder()
                            .id(tm.getTeam().getId())
                            .name(tm.getTeam().getName())
                            .role(tm.getMemberRole())
                            .build()));
            teamLeadAssignmentRepository.findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(org.getId(), empId).forEach(tla ->
                    leadTeams.add(ScopeRefDto.builder()
                            .id(tla.getTeam().getId())
                            .name(tla.getTeam().getName())
                            .role(tla.getRoleType())
                            .build()));
            departmentHeadAssignmentRepository.findActiveByOrganizationIdAndEmployeeId(org.getId(), empId).forEach(dha ->
                    headedDepts.add(ScopeRefDto.builder()
                            .id(dha.getDepartment().getId())
                            .name(dha.getDepartment().getName())
                            .role(dha.getRoleType())
                            .build()));
        }

        List<ManagerScopeDto> managerScopes = managerScopeAssignmentRepository
                .findActiveByOrganizationIdAndUserIdWithDetails(org.getId(), target.user().getId())
                .stream()
                .map(ms -> {
                    UUID tid = null;
                    String tname = org.getName();
                    if (ms.getScopeType() == ManagerScopeType.DEPARTMENT && ms.getDepartment() != null) {
                        tid = ms.getDepartment().getId();
                        tname = ms.getDepartment().getName();
                    } else if (ms.getScopeType() == ManagerScopeType.TEAM && ms.getTeam() != null) {
                        tid = ms.getTeam().getId();
                        tname = ms.getTeam().getName();
                    } else if (ms.getScopeType() == ManagerScopeType.PROJECT && ms.getProject() != null) {
                        tid = ms.getProject().getId();
                        tname = ms.getProject().getName();
                    }
                    return ManagerScopeDto.builder()
                            .id(ms.getId())
                            .userId(target.user().getId())
                            .employeeId(target.employee() != null ? target.employee().getId() : null)
                            .managerName(target.user().getFullName())
                            .managerEmail(target.user().getEmail())
                            .scopeType(ms.getScopeType().name())
                            .targetId(tid)
                            .targetName(tname)
                            .canManageWork(ms.isCanManageWork())
                            .canApproveRequests(ms.isCanApproveRequests())
                            .canViewAttendance(ms.isCanViewAttendance())
                            .createdAt(ms.getCreatedAt())
                            .build();
                })
                .toList();

        Instant now = Instant.now();
        List<UserPermissionOverrideDto> overrides = userPermissionOverrideRepository
                .findByOrganizationIdAndUserIdAndActiveTrue(org.getId(), target.user().getId())
                .stream()
                .filter(ov -> ov.getExpiresAt() == null || !ov.getExpiresAt().isBefore(now))
                .map(ov -> UserPermissionOverrideDto.builder()
                        .id(ov.getId())
                        .userId(target.user().getId())
                        .employeeId(target.employee() != null ? target.employee().getId() : null)
                        .userName(target.user().getFullName())
                        .userEmail(target.user().getEmail())
                        .moduleName(ov.getModuleName())
                        .actionName(resolveOverrideAction(ov))
                        .effect(ov.getEffect().name())
                        .scopeType(ov.getScopeType())
                        .scopeId(ov.getScopeId())
                        .scopeTargetName(resolveScopeTargetName(org, ov.getScopeType(), ov.getScopeId()))
                        .reason(ov.getReason())
                        .grantedByName(ov.getGrantedBy() != null ? ov.getGrantedBy().getFullName() : "System")
                        .expiresAt(ov.getExpiresAt())
                        .createdAt(ov.getCreatedAt())
                        .build())
                .toList();

        Map<String, Map<String, Boolean>> effectiveMatrix = new LinkedHashMap<>();
        AccessContext targetCtx = new AccessContext(
                org, target.user(), target.membership(), target.membership().getRole(), target.employee());
        for (String mod : HierarchyRoleTemplateCatalog.ALL_MODULES) {
            Map<String, Boolean> flags = new LinkedHashMap<>();
            flags.put("view", accessService.hasModulePermission(targetCtx, mod, OrganizationAccessService.ACTION_VIEW));
            flags.put("create", accessService.hasModulePermission(targetCtx, mod, OrganizationAccessService.ACTION_CREATE));
            flags.put("edit", accessService.hasModulePermission(targetCtx, mod, OrganizationAccessService.ACTION_EDIT));
            flags.put("delete", accessService.hasModulePermission(targetCtx, mod, OrganizationAccessService.ACTION_DELETE));
            effectiveMatrix.put(mod, flags);
        }

        return UserAccessSummaryDto.builder()
                .userId(target.user().getId())
                .employeeId(target.employee() != null ? target.employee().getId() : null)
                .fullName(target.employee() != null ? target.employee().getFullName() : target.user().getFullName())
                .email(target.user().getEmail())
                .jobTitle(target.employee() != null ? target.employee().getJobTitle() : level.name())
                .accountStatus(target.user().getStatus().name())
                .organizationId(org.getId())
                .organizationName(org.getName())
                .membershipRole(target.membership().getRole().name())
                .accessLevelCode(level.code())
                .accessLevelName(level.name())
                .accessHierarchyOrder(level.order())
                .operationalRoleCode(opRole.code())
                .operationalRoleLabel(opRole.label())
                .platformAdmin(target.user().isPlatformAdmin())
                .departments(departments)
                .teams(teams)
                .leadTeams(leadTeams)
                .headedDepartments(headedDepts)
                .managerScopes(managerScopes)
                .overrides(overrides)
                .effectiveModulePermissions(effectiveMatrix)
                .build();
    }

    @Transactional
    public UserAccessSummaryDto updateUserAccess(UUID targetUserOrEmployeeId, UpdateUserAccessRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        accessService.requireOrganizationAccountType(ctx.organization(), "Updating user access");
        if (!accessService.canManagePermissions(ctx)) {
            throw new ForbiddenException("You do not have permission to assign user access levels");
        }
        if (req == null || ((req.getAccessLevelCode() == null || req.getAccessLevelCode().isBlank())
                && (req.getMembershipRole() == null || req.getMembershipRole().isBlank()))) {
            throw new BadRequestException("accessLevelCode or membershipRole is required");
        }

        Organization org = ctx.organization();
        TargetUserContext target = resolveTarget(org, targetUserOrEmployeeId);
        ResolvedAccessLevel beforeLevel = resolveAccessLevel(org, target.user());
        MembershipRole beforeRole = target.membership().getRole();

        ensureAccessLevelsSeeded();
        String normalizedCode = normalizeAccessLevelCode(req.getAccessLevelCode(), req.getMembershipRole());
        AccessLevel targetLevelDef = accessLevelRepository.findByCodeIgnoreCase(normalizedCode)
                .orElseThrow(() -> new BadRequestException("Unknown access level: " + normalizedCode));

        // Security checks: prevent self-promotion and privilege escalation
        boolean self = Objects.equals(ctx.user().getId(), target.user().getId());
        if (self && targetLevelDef.getHierarchyOrder() > beforeLevel.order()) {
            throw new ForbiddenException("Users cannot promote their own access level");
        }
        if (self && ctx.role() != MembershipRole.OWNER) {
            throw new ForbiddenException("Only the Organization Owner can update their own access profile");
        }
        if (beforeRole == MembershipRole.OWNER && ctx.role() != MembershipRole.OWNER) {
            throw new ForbiddenException("Organization Admins cannot modify an Organization Owner's access");
        }
        if ("L5".equals(normalizedCode)) {
            if (ctx.role() != MembershipRole.OWNER) {
                throw new ForbiddenException("Only an Organization Owner can assign L5 Owner access");
            }
        }
        if ("L4".equals(normalizedCode) && ctx.role() != MembershipRole.OWNER) {
            throw new ForbiddenException("Only the Organization Owner can promote or assign L4 Business Admin");
        }

        Employee targetEmp = target.employee();
        MembershipRole desiredRole = parseMembershipRole(req.getMembershipRole(), targetLevelDef.getDefaultMembershipRole());
        if (beforeRole == MembershipRole.OWNER && desiredRole != MembershipRole.OWNER) {
            long activeOwners = membershipRepository.findByOrganizationIdAndStatusWithUser(org.getId(), MembershipStatus.ACTIVE)
                    .stream().filter(m -> m.getRole() == MembershipRole.OWNER).count();
            if (activeOwners <= 1) {
                throw new ConflictException("Cannot downgrade the last active Organization Owner");
            }
        }

        if ("L2".equals(normalizedCode)) {
            applyTeamLeadAssignment(ctx, org, targetEmp, req.getTeamId(), req.getReason());
        } else if ("L3".equals(normalizedCode)) {
            applyDepartmentHeadAssignment(ctx, org, targetEmp, req.getDepartmentId(), req.getReason());
        } else if ("L1".equals(normalizedCode) && targetEmp != null) {
            ensureNotSoleTeamLead(org, targetEmp);
            departmentHeadAssignmentRepository.findActiveByOrganizationIdAndEmployeeId(org.getId(), targetEmp.getId())
                    .forEach(dha -> {
                        dha.setActive(false);
                        dha.setEndedAt(Instant.now());
                        dha.setChangeReason(req.getReason() != null ? req.getReason() : "Access updated to L1 Member");
                        departmentHeadAssignmentRepository.save(dha);
                    });
        }

        target.membership().setRole(desiredRole);
        membershipRepository.save(target.membership());

        if (targetEmp != null) {
            targetEmp.setRoleTitle(targetLevelDef.getName());
            employeeRepository.save(targetEmp);
        }

        auditLogService.record(
                org,
                ctx.user(),
                ctx.role(),
                "USER_ACCESS_UPDATED",
                "USER_ACCESS",
                target.user().getId(),
                Map.of("accessLevel", beforeLevel.code(), "membershipRole", beforeRole.name(), "email", target.user().getEmail()),
                Map.of("accessLevel", normalizedCode, "membershipRole", desiredRole.name(), "email", target.user().getEmail()),
                req.getReason() != null && !req.getReason().isBlank() ? req.getReason().trim() : "Updated via access control API"
        );

        return getUserAccessSummary(target.user().getId());
    }

    private void applyTeamLeadAssignment(
            AccessContext ctx, Organization org, Employee targetEmp, UUID teamId, String reason) {
        if (targetEmp == null) {
            throw new BadRequestException("Target user must have an active employee profile to become L2 Team Lead");
        }
        if (teamId == null) {
            if (!teamLeadAssignmentRepository.findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(org.getId(), targetEmp.getId()).isEmpty()) {
                return;
            }
            throw new BadRequestException("L2 Team Lead requires an assigned teamId");
        }
        Team team = teamRepository.findByIdAndOrganizationIdWithDetails(teamId, org.getId())
                .orElseThrow(() -> new BadRequestException("Team not found in this organization"));
        if (!STATUS_ACTIVE.equalsIgnoreCase(team.getStatus())) {
            throw new BadRequestException("Archived teams cannot be assigned a Team Lead");
        }

        // Section 7 rule: Team Lead must be an active member of the team they lead
        boolean alreadyMember = teamMemberRepository
                .findByTeamIdAndEmployeeIdAndStatus(team.getId(), targetEmp.getId(), STATUS_ACTIVE)
                .isPresent();
        if (!alreadyMember) {
            teamMemberRepository.save(TeamMember.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .team(team)
                    .employee(targetEmp)
                    .memberRole("TEAM_LEAD")
                    .status(STATUS_ACTIVE)
                    .joinedDate(java.time.LocalDate.now())
                    .addedBy(ctx.user())
                    .build());
        } else {
            teamMemberRepository.findByTeamIdAndEmployeeIdAndStatus(team.getId(), targetEmp.getId(), STATUS_ACTIVE)
                    .ifPresent(tm -> {
                        tm.setMemberRole("TEAM_LEAD");
                        teamMemberRepository.save(tm);
                    });
        }

        teamLeadAssignmentRepository.findByTeamIdAndRoleTypeAndActiveTrue(team.getId(), "TEAM_LEAD")
                .ifPresent(prev -> {
                    if (!Objects.equals(prev.getLeadEmployee().getId(), targetEmp.getId())) {
                        prev.setActive(false);
                        prev.setEndedAt(Instant.now());
                        prev.setChangeReason(reason != null ? reason : "Reassigned via access level update");
                        teamLeadAssignmentRepository.save(prev);
                        teamMemberRepository.findByTeamIdAndEmployeeIdAndStatus(team.getId(), prev.getLeadEmployee().getId(), STATUS_ACTIVE)
                                .ifPresent(tm -> {
                                    tm.setMemberRole("MEMBER");
                                    teamMemberRepository.save(tm);
                                });
                    }
                });

        if (!teamLeadAssignmentRepository.existsByTeamIdAndLeadEmployeeIdAndActiveTrue(team.getId(), targetEmp.getId())) {
            teamLeadAssignmentRepository.save(TeamLeadAssignment.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .team(team)
                    .leadEmployee(targetEmp)
                    .roleType("TEAM_LEAD")
                    .active(true)
                    .assignedAt(Instant.now())
                    .assignedBy(ctx.user())
                    .changeReason(reason != null ? reason : "Assigned L2 Team Lead")
                    .build());
        }
        team.setTeamLead(targetEmp);
        teamRepository.save(team);
    }

    private void applyDepartmentHeadAssignment(
            AccessContext ctx, Organization org, Employee targetEmp, UUID departmentId, String reason) {
        if (targetEmp == null) {
            throw new BadRequestException("Target user must have an active employee profile to become L3 Department Head");
        }
        if (departmentId == null) {
            if (!departmentHeadAssignmentRepository.findActiveByOrganizationIdAndEmployeeId(org.getId(), targetEmp.getId()).isEmpty()) {
                return;
            }
            throw new BadRequestException("L3 Department Head requires an assigned departmentId");
        }
        Department dept = departmentRepository.findByIdAndOrganizationId(departmentId, org.getId())
                .orElseThrow(() -> new BadRequestException("Department not found in this organization"));
        if (!STATUS_ACTIVE.equalsIgnoreCase(dept.getStatus())) {
            throw new BadRequestException("Archived departments cannot be assigned a Department Head");
        }

        departmentHeadAssignmentRepository.findByDepartmentIdAndRoleTypeAndActiveTrue(dept.getId(), "HEAD")
                .ifPresent(prev -> {
                    if (!Objects.equals(prev.getEmployee().getId(), targetEmp.getId())) {
                        prev.setActive(false);
                        prev.setEndedAt(Instant.now());
                        prev.setChangeReason(reason != null ? reason : "Reassigned via access level update");
                        departmentHeadAssignmentRepository.save(prev);
                    }
                });

        if (!departmentHeadAssignmentRepository.existsByDepartmentIdAndEmployeeIdAndActiveTrue(dept.getId(), targetEmp.getId())) {
            departmentHeadAssignmentRepository.save(DepartmentHeadAssignment.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .department(dept)
                    .employee(targetEmp)
                    .roleType("HEAD")
                    .active(true)
                    .assignedAt(Instant.now())
                    .assignedBy(ctx.user())
                    .changeReason(reason != null ? reason : "Assigned L3 Department Head")
                    .build());
        }
        dept.setDepartmentHead(targetEmp.getUser());
        departmentRepository.save(dept);
    }

    private void ensureNotSoleTeamLead(Organization org, Employee targetEmp) {
        List<TeamLeadAssignment> activeLeads = teamLeadAssignmentRepository
                .findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(org.getId(), targetEmp.getId());
        for (TeamLeadAssignment tla : activeLeads) {
            if ("TEAM_LEAD".equalsIgnoreCase(tla.getRoleType())
                    && tla.getTeam() != null
                    && tla.getTeam().getTeamLead() != null
                    && Objects.equals(tla.getTeam().getTeamLead().getId(), targetEmp.getId())) {
                throw new ConflictException("Reassign the Team Lead for '" + tla.getTeam().getName()
                        + "' before removing L2 Team Lead status");
            }
            tla.setActive(false);
            tla.setEndedAt(Instant.now());
            tla.setChangeReason("Downgraded to L1 Member");
            teamLeadAssignmentRepository.save(tla);
        }
    }

    private TargetUserContext resolveTarget(Organization org, UUID userOrEmpId) {
        if (userOrEmpId == null) {
            throw new BadRequestException("Target userId is required");
        }
        User user = userRepository.findById(userOrEmpId).orElse(null);
        Employee emp = null;
        if (user == null) {
            emp = employeeRepository.findByIdAndOrganizationId(userOrEmpId, org.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userOrEmpId));
            user = emp.getUser();
            if (user == null) {
                throw new BadRequestException("Target employee has not completed account activation yet");
            }
        } else {
            emp = employeeRepository.findByOrganizationIdAndUserId(org.getId(), user.getId()).orElse(null);
        }
        OrganizationMembership membership = membershipRepository.findByOrganizationIdAndUserId(org.getId(), user.getId())
                .filter(m -> m.getStatus() == MembershipStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("User does not belong to this organization"));
        return new TargetUserContext(user, membership, emp);
    }

    private static String normalizeAccessLevelCode(String rawCode, String rawRole) {
        if (rawCode != null && !rawCode.isBlank()) {
            String upper = rawCode.trim().toUpperCase(Locale.ROOT);
            return switch (upper) {
                case "L1", "MEMBER" -> "L1";
                case "L2", "TEAM_LEAD" -> "L2";
                case "L3", "DEPARTMENT_HEAD", "MANAGER" -> "L3";
                case "L4", "ADMIN" -> "L4";
                case "L5", "OWNER" -> "L5";
                default -> throw new BadRequestException("Unsupported access level code: " + rawCode);
            };
        }
        String r = rawRole.trim().toUpperCase(Locale.ROOT);
        return switch (r) {
            case "OWNER" -> "L5";
            case "ADMIN" -> "L4";
            case "MANAGER" -> "L3";
            default -> "L1";
        };
    }

    private static MembershipRole parseMembershipRole(String rawRole, String fallbackRole) {
        String source = (rawRole != null && !rawRole.isBlank()) ? rawRole : fallbackRole;
        try {
            return MembershipRole.valueOf(source.trim().toUpperCase(Locale.ROOT));
        } catch (Exception ex) {
            throw new BadRequestException("Invalid membership role: " + source);
        }
    }

    private static String resolveOverrideAction(UserPermissionOverride ov) {
        if (ov.getActionCode() != null && !ov.getActionCode().isBlank()) {
            return ov.getActionCode().trim().toUpperCase(Locale.ROOT);
        }
        List<String> actions = new ArrayList<>();
        if (ov.getCanView() != null) actions.add("VIEW");
        if (ov.getCanCreate() != null) actions.add("CREATE");
        if (ov.getCanEdit() != null) actions.add("EDIT");
        if (ov.getCanDelete() != null) actions.add("DELETE");
        return actions.isEmpty() ? "ALL" : String.join(", ", actions);
    }

    private String resolveScopeTargetName(Organization org, String scopeType, UUID scopeId) {
        if (scopeId == null || scopeType == null || "BUSINESS_UNIT".equalsIgnoreCase(scopeType)) {
            return org.getName();
        }
        if ("DEPARTMENT".equalsIgnoreCase(scopeType)) {
            return departmentRepository.findByIdAndOrganizationId(scopeId, org.getId())
                    .map(Department::getName).orElse("Department");
        }
        if ("TEAM".equalsIgnoreCase(scopeType)) {
            return teamRepository.findByIdAndOrganizationIdWithDetails(scopeId, org.getId())
                    .map(Team::getName).orElse("Team");
        }
        if ("PERSONAL".equalsIgnoreCase(scopeType)) {
            return "Personal";
        }
        return scopeType;
    }

    public record ResolvedAccessLevel(String code, String name, int order) {}

    private record TargetUserContext(User user, OrganizationMembership membership, Employee employee) {}
}
