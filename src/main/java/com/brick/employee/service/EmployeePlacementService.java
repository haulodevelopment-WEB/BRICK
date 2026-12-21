package com.brick.employee.service;

import com.brick.activity.entity.ActivityEventType;
import com.brick.activity.service.ActivityService;
import com.brick.activity.service.AuditLogService;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.department.dto.ChangeEmployeeDepartmentRequestDto;
import com.brick.department.dto.DepartmentTransferPreviewDto;
import com.brick.department.entity.DepartmentHeadAssignment;
import com.brick.department.repository.DepartmentHeadAssignmentRepository;
import com.brick.department.service.DepartmentService;
import com.brick.employee.dto.EmployeePlacementDto.*;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.entity.ReportingRelationship;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.employee.repository.ReportingRelationshipRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.security.OrganizationAccessService.OperationalRoleInfo;
import com.brick.security.dto.RoleManagementDto.AssignUserRoleRequestDto;
import com.brick.security.dto.RoleManagementDto.EffectivePermissionsDto;
import com.brick.security.entity.OrgRole;
import com.brick.security.entity.UserRoleAssignment;
import com.brick.security.repository.UserRoleAssignmentRepository;
import com.brick.security.service.RoleManagementService;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamLeadAssignment;
import com.brick.team.entity.TeamMember;
import com.brick.team.repository.TeamLeadAssignmentRepository;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class EmployeePlacementService {

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_ENDED = "ENDED";

    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final DepartmentHeadAssignmentRepository departmentHeadAssignmentRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final TeamLeadAssignmentRepository teamLeadAssignmentRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final UserRoleAssignmentRepository userRoleAssignmentRepository;
    private final ReportingRelationshipRepository reportingRelationshipRepository;

    private final OrganizationAccessService accessService;
    private final RoleManagementService roleManagementService;
    private final DepartmentService departmentService;
    private final AuditLogService auditLogService;
    private final ActivityService activityService;

    public record ResolvedRoleMeta(
            int accessLevel,
            String accessLevelLabel,
            String roleCode,
            String roleName,
            String roleType
    ) {}

    public record OrgLookup(
            Organization organization,
            List<Employee> allOrgEmployees,
            Map<UUID, Employee> empById,
            Map<UUID, Employee> empByUserId,
            Map<UUID, MembershipRole> memberRoles,
            Map<UUID, UserRoleAssignment> activeRoleAssignments,
            Map<UUID, List<TeamMember>> teamMembersByEmpId,
            Map<UUID, Employee> activeReportingMgrByEmpUserId,
            Employee ownerEmp,
            ResolvedRoleMeta ownerMeta,
            String ownerFallbackName
    ) {}

    @Transactional(readOnly = true)
    public OrgLookup buildOrgLookup(Organization org) {
        UUID orgId = org.getId();
        List<Employee> allOrgEmployees = employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(orgId);
        Map<UUID, Employee> empById = allOrgEmployees.stream()
                .collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<UUID, Employee> empByUserId = allOrgEmployees.stream()
                .filter(e -> e.getUser() != null)
                .collect(Collectors.toMap(e -> e.getUser().getId(), e -> e, (a, b) -> a));
        Map<UUID, MembershipRole> memberRoles = membershipRepository
                .findByOrganizationIdAndStatusWithUser(orgId, MembershipStatus.ACTIVE)
                .stream()
                .collect(Collectors.toMap(m -> m.getUser().getId(), OrganizationMembership::getRole, (a, b) -> a));
        Map<UUID, UserRoleAssignment> activeRoleAssignments = userRoleAssignmentRepository
                .findByOrganizationIdAndStatus(orgId, STATUS_ACTIVE)
                .stream()
                .collect(Collectors.toMap(a -> a.getUser().getId(), a -> a, (a, b) -> a));

        Map<UUID, List<TeamMember>> teamMembersByEmpId = new HashMap<>();
        for (TeamMember tm : teamMemberRepository.findAllActiveByOrganizationId(orgId)) {
            if (tm.getEmployee() != null) {
                teamMembersByEmpId.computeIfAbsent(tm.getEmployee().getId(), k -> new ArrayList<>()).add(tm);
            }
        }

        Map<UUID, Employee> activeReportingMgrByEmpUserId = new HashMap<>();
        for (ReportingRelationship rr : reportingRelationshipRepository.findAllActiveByOrganizationId(orgId)) {
            if (rr.getEmployeeUser() != null && rr.getManagerUser() != null) {
                Employee mgrEmp = empByUserId.get(rr.getManagerUser().getId());
                if (mgrEmp != null) {
                    activeReportingMgrByEmpUserId.putIfAbsent(rr.getEmployeeUser().getId(), mgrEmp);
                }
            }
        }

        Employee ownerEmp = findOrganizationOwnerEmployee(orgId, allOrgEmployees, memberRoles, empByUserId);
        ResolvedRoleMeta ownerMeta = ownerEmp != null
                ? resolveMetaForEmp(org, ownerEmp, memberRoles, activeRoleAssignments)
                : new ResolvedRoleMeta(5, "LEVEL 05", "ORG_OWNER", "Organization Owner", "SYSTEM");
        String ownerFallback = resolveOwnerFallbackName(orgId);

        return new OrgLookup(
                org,
                allOrgEmployees,
                empById,
                empByUserId,
                memberRoles,
                activeRoleAssignments,
                teamMembersByEmpId,
                activeReportingMgrByEmpUserId,
                ownerEmp,
                ownerMeta,
                ownerFallback
        );
    }

    public ResolvedRoleMeta resolveSynchronizedRoleMeta(
            Organization org,
            Employee emp,
            MembershipRole membershipRole,
            UserRoleAssignment activeAssignment,
            OperationalRoleInfo opRole) {
        if (activeAssignment != null && activeAssignment.getRole() != null) {
            OrgRole r = activeAssignment.getRole();
            int lvl = r.getAccessLevel() != null ? r.getAccessLevel() : fallbackLevelForCode(r.getCode(), membershipRole, opRole);
            return new ResolvedRoleMeta(lvl, formatLevelLabel(lvl), r.getCode(), r.getName(), r.getRoleType());
        }
        String opCode = opRole != null ? opRole.code() : "EMPLOYEE";
        if (membershipRole == MembershipRole.OWNER || "OWNER".equalsIgnoreCase(opCode)) {
            return new ResolvedRoleMeta(5, "LEVEL 05", "ORG_OWNER", "Organization Owner", "SYSTEM");
        }
        if (membershipRole == MembershipRole.ADMIN || "ADMIN".equalsIgnoreCase(opCode)) {
            return new ResolvedRoleMeta(4, "LEVEL 04", "ORG_ADMIN", "Organization Admin", "SYSTEM");
        }
        if ("DEPARTMENT_HEAD".equalsIgnoreCase(opCode)) {
            return new ResolvedRoleMeta(3, "LEVEL 03", "DEPARTMENT_HEAD", "Department Head", "SYSTEM");
        }
        if ("TEAM_LEAD".equalsIgnoreCase(opCode) || membershipRole == MembershipRole.MANAGER || "MANAGER".equalsIgnoreCase(opCode)) {
            return new ResolvedRoleMeta(2, "LEVEL 02", "TEAM_LEAD", "Team Lead", "SYSTEM");
        }
        return new ResolvedRoleMeta(1, "LEVEL 01", "EMPLOYEE", "Employee", "SYSTEM");
    }

    @Transactional(readOnly = true)
    public OrganizationPlacementResponseDto buildOrganizationPlacement(AccessContext ctx, Employee emp) {
        Organization org = ctx != null ? ctx.organization() : emp.getOrganization();
        return toPlacementDto(ctx, emp, buildOrgLookup(org));
    }

    public OrganizationPlacementResponseDto toPlacementDto(AccessContext ctx, Employee emp, OrgLookup lookup) {
        Organization org = lookup.organization();
        ResolvedRoleMeta empMeta = resolveMetaForEmp(org, emp, lookup.memberRoles(), lookup.activeRoleAssignments());

        Department dept = emp.getDepartment();
        Employee deptHeadEmp = resolveDepartmentHead(dept, lookup.empById(), lookup.empByUserId());
        ResolvedRoleMeta deptHeadMeta = deptHeadEmp != null
                ? resolveMetaForEmp(org, deptHeadEmp, lookup.memberRoles(), lookup.activeRoleAssignments())
                : null;

        List<TeamMember> memberships = lookup.teamMembersByEmpId().getOrDefault(emp.getId(), Collections.emptyList());
        List<TeamPlacementItemDto> teamItems = new ArrayList<>();
        for (TeamMember tm : memberships) {
            Team team = tm.getTeam();
            if (team == null || !"ACTIVE".equalsIgnoreCase(team.getStatus())) {
                continue;
            }
            Employee leadEmp = resolveTeamLead(team, lookup.empById());
            ResolvedRoleMeta leadMeta = leadEmp != null
                    ? resolveMetaForEmp(org, leadEmp, lookup.memberRoles(), lookup.activeRoleAssignments())
                    : null;
            teamItems.add(TeamPlacementItemDto.builder()
                    .teamId(team.getId())
                    .teamName(team.getName())
                    .memberRole(tm.getMemberRole())
                    .teamLead(leadEmp != null && Objects.equals(leadEmp.getId(), emp.getId()))
                    .teamLeadEmployeeId(leadEmp != null ? leadEmp.getId() : null)
                    .teamLeadUserId(leadEmp != null && leadEmp.getUser() != null ? leadEmp.getUser().getId() : null)
                    .teamLeadName(leadEmp != null ? leadEmp.getFullName() : null)
                    .teamLeadJobTitle(leadEmp != null ? leadEmp.getJobTitle() : null)
                    .teamLeadLevel(leadMeta != null ? leadMeta.accessLevel() : null)
                    .build());
        }

        TeamPlacementItemDto primaryTeam = teamItems.isEmpty() ? null : teamItems.get(0);
        Employee reportingMgrEmp = emp.getReportingManager();
        if (reportingMgrEmp == null && emp.getUser() != null) {
            reportingMgrEmp = lookup.activeReportingMgrByEmpUserId().get(emp.getUser().getId());
        }
        ResolvedRoleMeta mgrMeta = reportingMgrEmp != null
                ? resolveMetaForEmp(org, reportingMgrEmp, lookup.memberRoles(), lookup.activeRoleAssignments())
                : null;

        boolean canViewWork = ctx == null
                || accessService.canViewPrivateEmployeeDetails(ctx, emp)
                || Objects.equals(ctx.user().getId(), emp.getUser() != null ? emp.getUser().getId() : null)
                || accessService.canViewEmployee(ctx, emp);

        boolean canManage = ctx != null && canActorManagePlacement(ctx, emp);
        boolean isOwnerAccount = empMeta.accessLevel() == 5;
        boolean unassigned = !isOwnerAccount && dept == null && teamItems.isEmpty();

        return OrganizationPlacementResponseDto.builder()
                .employeeId(emp.getId())
                .userId(emp.getUser() != null ? emp.getUser().getId() : null)
                .employeeIdNumber(emp.getEmployeeIdNumber())
                .fullName(emp.getFullName())
                .initials(emp.getInitials())
                .email(canViewWork ? emp.getEmail() : null)
                .jobTitle(emp.getJobTitle())
                .status(emp.getStatus())
                .accessLevel(empMeta.accessLevel())
                .accessLevelLabel(empMeta.accessLevelLabel())
                .accessRoleCode(empMeta.roleCode())
                .accessRoleName(empMeta.roleName())
                .roleType(empMeta.roleType())
                .roleTitle(emp.getRoleTitle())
                .departmentId(dept != null ? dept.getId() : null)
                .departmentName(dept != null ? dept.getName() : "Unassigned")
                .departmentHeadEmployeeId(deptHeadEmp != null ? deptHeadEmp.getId() : null)
                .departmentHeadName(deptHeadEmp != null ? deptHeadEmp.getFullName() : null)
                .departmentHeadJobTitle(deptHeadEmp != null ? deptHeadEmp.getJobTitle() : null)
                .departmentHeadLevel(deptHeadMeta != null ? deptHeadMeta.accessLevel() : null)
                .teams(teamItems)
                .primaryTeamId(primaryTeam != null ? primaryTeam.getTeamId() : null)
                .primaryTeamName(primaryTeam != null ? primaryTeam.getTeamName() : "Unassigned")
                .teamLeadEmployeeId(primaryTeam != null ? primaryTeam.getTeamLeadEmployeeId() : null)
                .teamLeadName(primaryTeam != null ? primaryTeam.getTeamLeadName() : null)
                .teamLeadJobTitle(primaryTeam != null ? primaryTeam.getTeamLeadJobTitle() : null)
                .teamLeadLevel(primaryTeam != null ? primaryTeam.getTeamLeadLevel() : null)
                .organizationOwnerEmployeeId(lookup.ownerEmp() != null ? lookup.ownerEmp().getId() : null)
                .organizationOwnerName(lookup.ownerEmp() != null ? lookup.ownerEmp().getFullName() : lookup.ownerFallbackName())
                .organizationOwnerJobTitle(lookup.ownerEmp() != null ? lookup.ownerEmp().getJobTitle() : "Organization Owner")
                .organizationOwnerLevel(lookup.ownerMeta().accessLevel())
                .reportingManagerEmployeeId(reportingMgrEmp != null ? reportingMgrEmp.getId() : null)
                .reportingManagerUserId(reportingMgrEmp != null && reportingMgrEmp.getUser() != null ? reportingMgrEmp.getUser().getId() : null)
                .reportingManagerName(reportingMgrEmp != null ? reportingMgrEmp.getFullName() : emp.getReportingManagerName())
                .reportingManagerJobTitle(reportingMgrEmp != null ? reportingMgrEmp.getJobTitle() : null)
                .reportingManagerRoleName(mgrMeta != null ? mgrMeta.roleName() : null)
                .reportingManagerLevel(mgrMeta != null ? mgrMeta.accessLevel() : null)
                .unassigned(unassigned)
                .canChangeRole(ctx != null && canActorManageRoles(ctx))
                .canChangeDepartment(canManage)
                .canChangeReportingManager(canManage)
                .build();
    }

    @Transactional(readOnly = true)
    public OrganizationPlacementResponseDto getOrganizationPlacement(UUID employeeId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Employee emp = findEmployeeOrThrow(employeeId, ctx.organization().getId());
        accessService.requireCanViewEmployee(ctx, emp);
        return buildOrganizationPlacement(ctx, emp);
    }

    @Transactional(readOnly = true)
    public EmployeeReportingHierarchyDto getReportingHierarchy(UUID employeeId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        accessService.requireOrganizationAccountType(org, "Organization hierarchy");
        Employee emp = findEmployeeOrThrow(employeeId, org.getId());
        accessService.requireCanViewEmployee(ctx, emp);
        return buildReportingHierarchy(ctx, emp);
    }

    @Transactional(readOnly = true)
    public EmployeeReportingHierarchyDto buildReportingHierarchy(AccessContext ctx, Employee emp) {
        Organization org = ctx.organization();
        UUID orgId = org.getId();

        List<Employee> allOrgEmployees = employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(orgId);
        Map<UUID, Employee> empById = allOrgEmployees.stream()
                .collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<UUID, Employee> empByUserId = allOrgEmployees.stream()
                .filter(e -> e.getUser() != null)
                .collect(Collectors.toMap(e -> e.getUser().getId(), e -> e, (a, b) -> a));
        Map<UUID, MembershipRole> memberRoles = membershipRepository
                .findByOrganizationIdAndStatusWithUser(orgId, MembershipStatus.ACTIVE)
                .stream()
                .collect(Collectors.toMap(m -> m.getUser().getId(), OrganizationMembership::getRole, (a, b) -> a));
        Map<UUID, UserRoleAssignment> activeRoleAssignments = userRoleAssignmentRepository
                .findByOrganizationIdAndStatus(orgId, STATUS_ACTIVE)
                .stream()
                .collect(Collectors.toMap(a -> a.getUser().getId(), a -> a, (a, b) -> a));

        // Build clean deduplicated top-down hierarchy chain: Owner -> Dept Head -> Team Lead -> Direct Reporting Manager -> Selected Employee
        Map<UUID, HierarchyChainNodeDto> orderedNodes = new LinkedHashMap<>();

        Employee ownerEmp = findOrganizationOwnerEmployee(orgId, allOrgEmployees, memberRoles, empByUserId);
        if (ownerEmp != null) {
            appendChainNode(orderedNodes, org, ownerEmp, "Organization Owner", memberRoles, activeRoleAssignments);
        }

        Employee deptHeadEmp = resolveDepartmentHead(emp.getDepartment(), empById, empByUserId);
        if (deptHeadEmp != null) {
            appendChainNode(orderedNodes, org, deptHeadEmp, "Department Head", memberRoles, activeRoleAssignments);
        }

        List<TeamMember> memberships = teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(orgId, emp.getId());
        if (!memberships.isEmpty()) {
            Team firstTeam = memberships.get(0).getTeam();
            Employee leadEmp = resolveTeamLead(firstTeam, empById);
            if (leadEmp != null) {
                appendChainNode(orderedNodes, org, leadEmp, "Team Lead", memberRoles, activeRoleAssignments);
            }
        }

        Employee directMgr = resolveReportingManagerEmployee(orgId, emp, empByUserId);
        if (directMgr != null) {
            appendChainNode(orderedNodes, org, directMgr, "Reporting Manager", memberRoles, activeRoleAssignments);
        }

        appendChainNode(orderedNodes, org, emp, "Employee", memberRoles, activeRoleAssignments);

        // Direct reports
        List<HierarchyChainNodeDto> directReports = new ArrayList<>();
        for (Employee candidate : allOrgEmployees) {
            if (Objects.equals(candidate.getId(), emp.getId())) continue;
            Employee candidateMgr = resolveReportingManagerEmployee(orgId, candidate, empByUserId);
            if (candidateMgr != null && Objects.equals(candidateMgr.getId(), emp.getId()) && accessService.canViewEmployee(ctx, candidate)) {
                ResolvedRoleMeta m = resolveMetaForEmp(org, candidate, memberRoles, activeRoleAssignments);
                directReports.add(HierarchyChainNodeDto.builder()
                        .employeeId(candidate.getId())
                        .userId(candidate.getUser() != null ? candidate.getUser().getId() : null)
                        .fullName(candidate.getFullName())
                        .initials(candidate.getInitials())
                        .jobTitle(candidate.getJobTitle())
                        .accessLevel(m.accessLevel())
                        .accessLevelLabel(m.accessLevelLabel())
                        .accessRoleName(m.roleName())
                        .relationLabel("Direct Report")
                        .build());
            }
        }

        List<ReportingHistoryItemDto> history = emp.getUser() == null
                ? Collections.emptyList()
                : reportingRelationshipRepository
                        .findHistoryByOrganizationIdAndEmployeeUserId(orgId, emp.getUser().getId())
                        .stream()
                        .map(r -> ReportingHistoryItemDto.builder()
                                .id(r.getId())
                                .managerName(r.getManagerUser().getFullName())
                                .relationshipType(r.getRelationshipType())
                                .status(r.getStatus())
                                .effectiveFrom(r.getEffectiveFrom())
                                .effectiveUntil(r.getEffectiveUntil())
                                .createdByName(r.getCreatedBy() != null ? r.getCreatedBy().getFullName() : "BRICK System")
                                .build())
                        .toList();

        return EmployeeReportingHierarchyDto.builder()
                .employeeId(emp.getId())
                .employeeName(emp.getFullName())
                .chain(new ArrayList<>(orderedNodes.values()))
                .directReports(directReports)
                .history(history)
                .build();
    }

    @Transactional
    public EffectivePermissionsDto changeEmployeeRole(UUID employeeId, ChangeEmployeeRoleRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Employee emp = findEmployeeOrThrow(employeeId, ctx.organization().getId());
        if (emp.getUser() == null) {
            throw new BadRequestException("Cannot assign an access role before this employee has an active user account.");
        }
        if (req == null || req.getRoleId() == null) {
            throw new BadRequestException("roleId is required.");
        }

        AssignUserRoleRequestDto assignReq = new AssignUserRoleRequestDto();
        assignReq.setRoleId(req.getRoleId());
        assignReq.setReason(req.getReason());
        EffectivePermissionsDto result = roleManagementService.assignUserRole(emp.getUser().getId(), assignReq);

        emp.setRoleTitle(result.getRoleName());
        employeeRepository.save(emp);
        return result;
    }

    @Transactional
    public DepartmentTransferPreviewDto changeEmployeeDepartment(UUID employeeId, ChangePrimaryDepartmentRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        accessService.requireOrganizationAccountType(ctx.organization(), "Changing employee department");
        Employee emp = findEmployeeOrThrow(employeeId, ctx.organization().getId());
        ChangeEmployeeDepartmentRequestDto transferReq = new ChangeEmployeeDepartmentRequestDto();
        transferReq.setTargetDepartmentId(req != null ? req.getDepartmentId() : null);
        transferReq.setTeamAction(req != null && req.getTeamAction() != null ? req.getTeamAction() : "KEEP_CROSS_DEPT");
        transferReq.setReason(req != null && req.getReason() != null && !req.getReason().isBlank()
                ? req.getReason()
                : "Updated primary department placement");
        return departmentService.executeEmployeeDepartmentTransfer(emp.getId(), transferReq);
    }

    @Transactional
    public OrganizationPlacementResponseDto updateReportingManager(UUID employeeId, ChangeReportingManagerRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        accessService.requireOrganizationAccountType(org, "Organization hierarchy");
        accessService.requireOrganizationAccountType(org, "Updating reporting manager");
        Employee emp = findEmployeeOrThrow(employeeId, org.getId());

        if (!canActorManagePlacement(ctx, emp)) {
            auditLogService.recordSecurityDenial(org, ctx.user(), ctx.role(),
                    "REPORTING_MANAGER_UPDATE_DENIED", "EMPLOYEE", emp.getId(),
                    "User attempted to modify reporting manager without required authority");
            throw new ForbiddenException("You do not have permission to change this employee's reporting manager.");
        }

        UUID managerId = req != null ? req.getReportingManagerId() : null;
        Employee newManager = null;
        if (managerId != null) {
            if (Objects.equals(managerId, emp.getId())) {
                throw new BadRequestException("An employee cannot report to themselves.");
            }
            newManager = findEmployeeOrThrow(managerId, org.getId());
        }

        Employee previousMgr = emp.getReportingManager();
        String previousMgrName = emp.getReportingManagerName();
        emp.setReportingManager(newManager);
        emp.setReportingManagerName(newManager != null ? newManager.getFullName() : null);
        employeeRepository.save(emp);

        if (emp.getUser() != null) {
            List<ReportingRelationship> active = reportingRelationshipRepository
                    .findByOrganizationIdAndEmployeeUserIdAndStatus(org.getId(), emp.getUser().getId(), STATUS_ACTIVE);
            Instant now = Instant.now();
            if (active.isEmpty() && previousMgr != null && previousMgr.getUser() != null
                    && (newManager == null || !Objects.equals(previousMgr.getId(), newManager.getId()))) {
                reportingRelationshipRepository.save(ReportingRelationship.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .employeeUser(emp.getUser())
                        .managerUser(previousMgr.getUser())
                        .relationshipType("DIRECT_MANAGER")
                        .effectiveFrom(emp.getCreatedAt() != null ? emp.getCreatedAt() : now.minusSeconds(1))
                        .effectiveUntil(now)
                        .status(STATUS_ENDED)
                        .createdBy(ctx.user())
                        .build());
            } else {
                for (ReportingRelationship r : active) {
                    r.setStatus(STATUS_ENDED);
                    r.setEffectiveUntil(now);
                }
                if (!active.isEmpty()) {
                    reportingRelationshipRepository.saveAll(active);
                }
            }
            if (newManager != null && newManager.getUser() != null) {
                reportingRelationshipRepository.save(ReportingRelationship.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .employeeUser(emp.getUser())
                        .managerUser(newManager.getUser())
                        .relationshipType(req != null && req.getRelationshipType() != null && !req.getRelationshipType().isBlank()
                                ? req.getRelationshipType().trim().toUpperCase(Locale.ROOT)
                                : "DIRECT_MANAGER")
                        .effectiveFrom(now.plusMillis(1))
                        .status(STATUS_ACTIVE)
                        .createdBy(ctx.user())
                        .build());
            }
        }

        String nextMgrName = newManager != null ? newManager.getFullName() : "None";
        String reason = req != null && req.getReason() != null && !req.getReason().isBlank()
                ? req.getReason().trim()
                : "Updated reporting manager placement";
        auditLogService.record(org, ctx.user(), ctx.role(),
                "REPORTING_MANAGER_CHANGED", "EMPLOYEE", emp.getId(),
                Map.of("reportingManagerName", previousMgrName != null ? previousMgrName : "None"),
                Map.of("reportingManagerName", nextMgrName),
                reason);

        activityService.recordEvent(org, ctx.user(), ActivityEventType.EMPLOYEE_REPORTING_MANAGER_CHANGED,
                "EMPLOYEE", emp.getId(), "Reporting Manager Updated",
                emp.getFullName() + " now reports to " + nextMgrName);

        return buildOrganizationPlacement(ctx, emp);
    }

    @Transactional(readOnly = true)
    public OrganizationHierarchyResponseDto getAuthorizedOrganizationHierarchy() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        accessService.requireOrganizationAccountType(org, "Organization hierarchy");
        UUID orgId = org.getId();

        List<Employee> allOrgEmployees = employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(orgId);
        List<Employee> visibleEmployees = allOrgEmployees.stream()
                .filter(e -> accessService.canViewEmployee(ctx, e))
                .toList();

        Map<UUID, Employee> empById = allOrgEmployees.stream()
                .collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<UUID, MembershipRole> memberRoles = membershipRepository
                .findByOrganizationIdAndStatusWithUser(orgId, MembershipStatus.ACTIVE)
                .stream()
                .collect(Collectors.toMap(m -> m.getUser().getId(), OrganizationMembership::getRole, (a, b) -> a));
        Map<UUID, UserRoleAssignment> activeRoleAssignments = userRoleAssignmentRepository
                .findByOrganizationIdAndStatus(orgId, STATUS_ACTIVE)
                .stream()
                .collect(Collectors.toMap(a -> a.getUser().getId(), a -> a, (a, b) -> a));

        List<TeamMember> allActiveTeamMembers = teamMemberRepository.findAllActiveByOrganizationId(orgId);
        Map<UUID, List<TeamMember>> membersByTeamId = new HashMap<>();
        Set<UUID> empIdsInAnyTeam = new HashSet<>();
        for (TeamMember tm : allActiveTeamMembers) {
            if (tm.getTeam() != null && tm.getEmployee() != null) {
                membersByTeamId.computeIfAbsent(tm.getTeam().getId(), k -> new ArrayList<>()).add(tm);
                empIdsInAnyTeam.add(tm.getEmployee().getId());
            }
        }

        List<HierarchyEmployeeLeafDto> owners = new ArrayList<>();
        List<HierarchyEmployeeLeafDto> orgAdmins = new ArrayList<>();
        for (Employee e : visibleEmployees) {
            ResolvedRoleMeta meta = resolveMetaForEmp(org, e, memberRoles, activeRoleAssignments);
            if (meta.accessLevel() == 5) {
                owners.add(toLeafDto(org, e, "Owner", memberRoles, activeRoleAssignments));
            } else if (meta.accessLevel() == 4 && e.getDepartment() == null && !empIdsInAnyTeam.contains(e.getId())) {
                orgAdmins.add(toLeafDto(org, e, "Admin", memberRoles, activeRoleAssignments));
            }
        }
        HierarchyEmployeeLeafDto primaryOwner = owners.isEmpty() ? null : owners.get(0);

        List<Department> visibleDepartments = departmentRepository.findByOrganizationIdOrderBySortOrderAsc(orgId)
                .stream()
                .filter(d -> accessService.canViewDepartment(ctx, d))
                .toList();

        List<Team> visibleTeams = teamRepository.findByOrganizationIdWithDetails(orgId)
                .stream()
                .filter(t -> !"ARCHIVED".equalsIgnoreCase(t.getStatus()))
                .filter(t -> accessService.canViewTeam(ctx, t))
                .toList();

        Map<UUID, List<Team>> teamsByDeptId = visibleTeams.stream()
                .filter(t -> t.getDepartment() != null)
                .collect(Collectors.groupingBy(t -> t.getDepartment().getId(), LinkedHashMap::new, Collectors.toList()));

        List<HierarchyDepartmentNodeDto> deptNodes = new ArrayList<>();
        int totalVisibleTeams = 0;

        for (Department dept : visibleDepartments) {
            Employee deptHead = dept.getHeadEmployee();
            if (deptHead == null) {
                deptHead = departmentHeadAssignmentRepository
                        .findByDepartmentIdAndRoleTypeAndActiveTrue(dept.getId(), "DEPARTMENT_HEAD")
                        .map(DepartmentHeadAssignment::getEmployee)
                        .orElse(null);
            }
            HierarchyEmployeeLeafDto deptHeadLeaf = (deptHead != null && accessService.canViewEmployee(ctx, deptHead))
                    ? toLeafDto(org, deptHead, "Department Head", memberRoles, activeRoleAssignments)
                    : null;

            List<Team> deptTeams = teamsByDeptId.getOrDefault(dept.getId(), List.of());
            totalVisibleTeams += deptTeams.size();

            List<HierarchyTeamNodeDto> teamNodes = new ArrayList<>();
            Set<UUID> empIdsCoveredInDeptTeams = new HashSet<>();

            for (Team team : deptTeams) {
                Employee lead = resolveTeamLead(team, empById);
                HierarchyEmployeeLeafDto leadLeaf = (lead != null && accessService.canViewEmployee(ctx, lead))
                        ? toLeafDto(org, lead, "Team Lead", memberRoles, activeRoleAssignments)
                        : null;

                List<HierarchyEmployeeLeafDto> teamLeaves = new ArrayList<>();
                Set<UUID> seenInThisTeam = new HashSet<>();
                if (leadLeaf != null) {
                    teamLeaves.add(leadLeaf);
                    seenInThisTeam.add(lead.getId());
                    empIdsCoveredInDeptTeams.add(lead.getId());
                }

                for (TeamMember tm : membersByTeamId.getOrDefault(team.getId(), List.of())) {
                    Employee memberEmp = tm.getEmployee();
                    if (memberEmp == null || !accessService.canViewEmployee(ctx, memberEmp)
                            || seenInThisTeam.contains(memberEmp.getId())) {
                        continue;
                    }
                    seenInThisTeam.add(memberEmp.getId());
                    empIdsCoveredInDeptTeams.add(memberEmp.getId());
                    teamLeaves.add(toLeafDto(org, memberEmp, tm.getMemberRole(), memberRoles, activeRoleAssignments));
                }

                teamNodes.add(HierarchyTeamNodeDto.builder()
                        .teamId(team.getId())
                        .teamName(team.getName())
                        .teamCode(team.getCode())
                        .teamLead(leadLeaf)
                        .memberCount(teamLeaves.size())
                        .members(teamLeaves)
                        .build());
            }

            List<HierarchyEmployeeLeafDto> directDeptMembers = new ArrayList<>();
            Set<UUID> distinctDeptEmpIds = new HashSet<>(empIdsCoveredInDeptTeams);
            if (deptHead != null) {
                distinctDeptEmpIds.add(deptHead.getId());
            }
            for (Employee e : visibleEmployees) {
                if (e.getDepartment() != null && Objects.equals(e.getDepartment().getId(), dept.getId())) {
                    distinctDeptEmpIds.add(e.getId());
                    if (!empIdsCoveredInDeptTeams.contains(e.getId())
                            && (deptHead == null || !Objects.equals(deptHead.getId(), e.getId()))) {
                        directDeptMembers.add(toLeafDto(org, e, "Department Member", memberRoles, activeRoleAssignments));
                    }
                }
            }

            deptNodes.add(HierarchyDepartmentNodeDto.builder()
                    .departmentId(dept.getId())
                    .departmentName(dept.getName())
                    .subtitle(dept.getSubtitle())
                    .departmentHead(deptHeadLeaf)
                    .teamCount(teamNodes.size())
                    .memberCount(distinctDeptEmpIds.size())
                    .teams(teamNodes)
                    .directMembers(directDeptMembers)
                    .build());
        }

        List<HierarchyEmployeeLeafDto> unassigned = new ArrayList<>();
        for (Employee e : visibleEmployees) {
            ResolvedRoleMeta meta = resolveMetaForEmp(org, e, memberRoles, activeRoleAssignments);
            if (meta.accessLevel() == 5 || meta.accessLevel() == 4) {
                continue;
            }
            if (e.getDepartment() == null && !empIdsInAnyTeam.contains(e.getId())) {
                unassigned.add(toLeafDto(org, e, "Unassigned", memberRoles, activeRoleAssignments));
            }
        }

        return OrganizationHierarchyResponseDto.builder()
                .organizationId(org.getId())
                .organizationName(org.getName())
                .owner(primaryOwner)
                .owners(owners)
                .orgAdmins(orgAdmins)
                .departments(deptNodes)
                .unassignedEmployees(unassigned)
                .visibleEmployeeCount(visibleEmployees.size())
                .visibleDepartmentCount(deptNodes.size())
                .visibleTeamCount(totalVisibleTeams)
                .build();
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private void appendChainNode(
            Map<UUID, HierarchyChainNodeDto> ordered,
            Organization org,
            Employee emp,
            String relationLabel,
            Map<UUID, MembershipRole> memberRoles,
            Map<UUID, UserRoleAssignment> activeRoleAssignments) {
        if (emp == null) return;
        ResolvedRoleMeta meta = resolveMetaForEmp(org, emp, memberRoles, activeRoleAssignments);
        HierarchyChainNodeDto existing = ordered.get(emp.getId());
        if (existing != null) {
            if (!existing.getRelationLabel().contains(relationLabel)) {
                existing.setRelationLabel(existing.getRelationLabel() + " · " + relationLabel);
            }
            return;
        }
        ordered.put(emp.getId(), HierarchyChainNodeDto.builder()
                .employeeId(emp.getId())
                .userId(emp.getUser() != null ? emp.getUser().getId() : null)
                .fullName(emp.getFullName())
                .initials(emp.getInitials())
                .jobTitle(emp.getJobTitle())
                .accessLevel(meta.accessLevel())
                .accessLevelLabel(meta.accessLevelLabel())
                .accessRoleName(meta.roleName())
                .relationLabel(relationLabel)
                .build());
    }

    private HierarchyEmployeeLeafDto toLeafDto(
            Organization org,
            Employee e,
            String placementLabel,
            Map<UUID, MembershipRole> memberRoles,
            Map<UUID, UserRoleAssignment> activeRoleAssignments) {
        ResolvedRoleMeta meta = resolveMetaForEmp(org, e, memberRoles, activeRoleAssignments);
        return HierarchyEmployeeLeafDto.builder()
                .employeeId(e.getId())
                .userId(e.getUser() != null ? e.getUser().getId() : null)
                .employeeIdNumber(e.getEmployeeIdNumber())
                .fullName(e.getFullName())
                .initials(e.getInitials())
                .jobTitle(e.getJobTitle())
                .accessLevel(meta.accessLevel())
                .accessLevelLabel(meta.accessLevelLabel())
                .accessRoleName(meta.roleName())
                .placementRoleLabel(placementLabel)
                .status(e.getStatus())
                .cardTheme(e.getCardTheme())
                .avatarUrl(e.getAvatarUrl())
                .build();
    }

    private ResolvedRoleMeta resolveMetaForEmp(
            Organization org,
            Employee e,
            Map<UUID, MembershipRole> memberRoles,
            Map<UUID, UserRoleAssignment> activeRoleAssignments) {
        MembershipRole mr = e.getUser() != null ? memberRoles.getOrDefault(e.getUser().getId(), MembershipRole.MEMBER) : MembershipRole.MEMBER;
        UserRoleAssignment assign = e.getUser() != null ? activeRoleAssignments.get(e.getUser().getId()) : null;
        OperationalRoleInfo opRole = accessService.resolveOperationalRoleForEmployee(org, e);
        return resolveSynchronizedRoleMeta(org, e, mr, assign, opRole);
    }

    public Employee findOrganizationOwnerEmployee(
            UUID orgId,
            List<Employee> allOrgEmployees,
            Map<UUID, MembershipRole> memberRoles,
            Map<UUID, Employee> empByUserId) {
        for (Map.Entry<UUID, MembershipRole> entry : memberRoles.entrySet()) {
            if (entry.getValue() == MembershipRole.OWNER && empByUserId.containsKey(entry.getKey())) {
                return empByUserId.get(entry.getKey());
            }
        }
        return allOrgEmployees.stream()
                .filter(e -> "Owner".equalsIgnoreCase(e.getRoleTitle()))
                .findFirst()
                .orElse(null);
    }

    private String resolveOwnerFallbackName(UUID orgId) {
        for (OrganizationMembership m : membershipRepository.findByOrganizationIdAndStatusWithUser(orgId, MembershipStatus.ACTIVE)) {
            if (m.getRole() == MembershipRole.OWNER && m.getUser() != null) {
                return m.getUser().getFullName();
            }
        }
        return "Organization Owner";
    }

    private Employee resolveDepartmentHead(Department dept, Map<UUID, Employee> empById, Map<UUID, Employee> empByUserId) {
        if (dept == null) return null;
        if (dept.getHeadEmployee() != null) return dept.getHeadEmployee();
        if (dept.getDepartmentHead() != null && empByUserId.containsKey(dept.getDepartmentHead().getId())) {
            return empByUserId.get(dept.getDepartmentHead().getId());
        }
        return departmentHeadAssignmentRepository
                .findByDepartmentIdAndRoleTypeAndActiveTrue(dept.getId(), "DEPARTMENT_HEAD")
                .map(DepartmentHeadAssignment::getEmployee)
                .map(e -> empById.getOrDefault(e.getId(), e))
                .orElse(null);
    }

    private Employee resolveTeamLead(Team team, Map<UUID, Employee> empById) {
        if (team == null) return null;
        if (team.getTeamLead() != null) return team.getTeamLead();
        return teamLeadAssignmentRepository
                .findByTeamIdAndRoleTypeAndActiveTrue(team.getId(), "TEAM_LEAD")
                .map(TeamLeadAssignment::getLeadEmployee)
                .map(e -> empById.getOrDefault(e.getId(), e))
                .orElse(null);
    }

    private Employee resolveReportingManagerEmployee(UUID orgId, Employee emp, Map<UUID, Employee> empByUserId) {
        if (emp == null) return null;
        if (emp.getReportingManager() != null) {
            return emp.getReportingManager();
        }
        if (emp.getUser() != null) {
            List<ReportingRelationship> rels = reportingRelationshipRepository
                    .findByOrganizationIdAndEmployeeUserIdAndStatus(orgId, emp.getUser().getId(), STATUS_ACTIVE);
            if (!rels.isEmpty() && rels.get(0).getManagerUser() != null) {
                return empByUserId.get(rels.get(0).getManagerUser().getId());
            }
        }
        return null;
    }

    private boolean canActorManagePlacement(AccessContext ctx, Employee target) {
        if (ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN) {
            return true;
        }
        if (ctx.employee() != null && target.getDepartment() != null) {
            List<DepartmentHeadAssignment> heads = departmentHeadAssignmentRepository
                    .findActiveByOrganizationIdAndEmployeeId(ctx.organization().getId(), ctx.employee().getId());
            for (DepartmentHeadAssignment h : heads) {
                if (Objects.equals(h.getDepartment().getId(), target.getDepartment().getId())) {
                    return true;
                }
            }
        }
        if (ctx.role() == MembershipRole.MANAGER) {
            return accessService.isEmployeeInManagerScope(ctx, target);
        }
        return accessService.hasModulePermission(ctx, OrganizationAccessService.MODULE_EMPLOYEES, OrganizationAccessService.ACTION_EDIT)
                && accessService.canViewEmployee(ctx, target);
    }

    private boolean canActorManageRoles(AccessContext ctx) {
        if (ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN) {
            return true;
        }
        return userRoleAssignmentRepository
                .findFirstByOrganizationIdAndUserIdAndStatusOrderByAssignedAtDesc(
                        ctx.organization().getId(), ctx.user().getId(), STATUS_ACTIVE)
                .isPresent()
                && accessService.hasModulePermission(ctx, OrganizationAccessService.MODULE_PERMISSIONS, OrganizationAccessService.ACTION_EDIT);
    }

    private Employee findEmployeeOrThrow(UUID employeeId, UUID orgId) {
        return employeeRepository.findByIdAndOrganizationId(employeeId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found in this organization: " + employeeId));
    }

    private int fallbackLevelForCode(String code, MembershipRole membershipRole, OperationalRoleInfo opRole) {
        if (code != null) {
            String c = code.toUpperCase(Locale.ROOT);
            if ("ORG_OWNER".equals(c)) return 5;
            if ("ORG_ADMIN".equals(c)) return 4;
            if ("DEPARTMENT_HEAD".equals(c)) return 3;
            if ("TEAM_LEAD".equals(c)) return 2;
        }
        if (membershipRole == MembershipRole.OWNER) return 5;
        if (membershipRole == MembershipRole.ADMIN) return 4;
        if (opRole != null && "DEPARTMENT_HEAD".equalsIgnoreCase(opRole.code())) return 3;
        if (opRole != null && ("TEAM_LEAD".equalsIgnoreCase(opRole.code()) || "MANAGER".equalsIgnoreCase(opRole.code()))) return 2;
        return 1;
    }

    public static String formatLevelLabel(int level) {
        return "LEVEL 0" + Math.max(1, Math.min(5, level));
    }
}
