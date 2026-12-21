package com.brick.employee.service;

import com.brick.activity.repository.ActivityEventRepository;
import com.brick.activity.service.AuditLogService;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ConflictException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.common.validation.PasswordPolicyValidator;
import com.brick.department.entity.DepartmentMember;
import com.brick.department.repository.DepartmentMemberRepository;
import com.brick.department.repository.EmployeeTransferRepository;
import com.brick.employee.dto.*;
import com.brick.employee.dto.EmployeePlacementDto.OrganizationPlacementResponseDto;
import com.brick.employee.dto.EmployeeProfileResponseDto.*;
import com.brick.employee.service.EmployeePlacementService.OrgLookup;
import com.brick.meeting.dto.EmployeeMentionSearchDto;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.entity.EmployeeResponsibility;
import com.brick.employee.entity.WorkspaceRole;
import com.brick.employee.repository.*;
import com.brick.notification.service.NotificationService;
import com.brick.organization.entity.LegalAcceptance;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.LegalAcceptanceRepository;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.profile.repository.EmergencyContactRepository;
import com.brick.profile.repository.UserAddressRepository;
import com.brick.profile.service.ProfilePrivacyService;
import com.brick.profile.service.ProfilePrivacyService.ResolvedFieldVisibility;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectTeamAssignment;
import com.brick.project.repository.ProjectRepository;
import com.brick.project.repository.ProjectTeamAssignmentRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.security.OrganizationAccessService.OperationalRoleInfo;
import com.brick.security.entity.OrgRole;
import com.brick.security.repository.OrgRoleRepository;
import com.brick.security.service.PermissionCatalogRegistry;
import com.brick.security.service.RoleManagementService;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskPriority;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamMember;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserProfile;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserProfileRepository;
import com.brick.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

@Service
@Slf4j
@RequiredArgsConstructor
public class EmployeeService {

    private static final String THEME_PEACH = "peach";
    private static final String DEFAULT_DEPARTMENT_NAME = "Unassigned";
    private static final String ERR_EMPLOYEE_NOT_FOUND = "Employee not found with id: ";
    private static final List<String> CARD_THEMES = List.of(THEME_PEACH, "lavender", "blue", "green");
    private static final Set<String> ALLOWED_EMP_STATUSES = Set.of(
            "INVITED", "PENDING_VERIFICATION", "ACTIVE", "SUSPENDED", "DEACTIVATED");

    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final DepartmentMemberRepository departmentMemberRepository;
    private final EmployeeTransferRepository employeeTransferRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final ProjectRepository projectRepository;
    private final ProjectTeamAssignmentRepository projectTeamAssignmentRepository;
    private final ActivityEventRepository activityEventRepository;
    private final EmployeeResponsibilityRepository responsibilityRepository;
    private final WorkspaceRoleRepository roleRepository;
    private final EmployeeCollaborationRepository collaborationRepository;
    private final EmployeeSharedDocumentRepository sharedDocumentRepository;
    private final TaskRepository taskRepository;
    private final UserProfileRepository userProfileRepository;
    private final UserAddressRepository userAddressRepository;
    private final EmergencyContactRepository emergencyContactRepository;
    private final ProfilePrivacyService profilePrivacyService;
    private final OrganizationAccessService accessService;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;
    private final EmployeePlacementService employeePlacementService;
    private final com.brick.workspace.service.WorkspaceScopeService workspaceScopeService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final OrgRoleRepository orgRoleRepository;
    private final RoleManagementService roleManagementService;
    private final LegalAcceptanceRepository legalAcceptanceRepository;
    private final TeamRepository teamRepository;

    private record ResolvedDepartment(Department entity, String name) {}

    @Transactional(readOnly = true)
    public EmployeeDirectoryResponseDto getDirectory(String search, String departmentFilter, String roleFilter, UUID activeId) {
        return getDirectory(search, departmentFilter, roleFilter, null, null, null, null, activeId);
    }

    @Transactional(readOnly = true)
    public EmployeeDirectoryResponseDto getDirectory(
            String search,
            String departmentFilter,
            String roleFilter,
            Integer accessLevelFilter,
            UUID teamIdFilter,
            Boolean unassignedOnly,
            String statusFilter,
            UUID activeId) {
        return getDirectory(search, departmentFilter, roleFilter, accessLevelFilter,
                teamIdFilter, null, null, unassignedOnly, statusFilter, activeId);
    }

    @Transactional(readOnly = true)
    public EmployeeDirectoryResponseDto getDirectory(
            String search,
            String departmentFilter,
            String roleFilter,
            Integer accessLevelFilter,
            UUID teamIdFilter,
            UUID departmentIdFilter,
            String scopeType,
            Boolean unassignedOnly,
            String statusFilter,
            UUID activeId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        var scopeFilter = (scopeType != null || departmentIdFilter != null || teamIdFilter != null)
                ? workspaceScopeService.validateRequestedScope(ctx, scopeType, departmentIdFilter, teamIdFilter)
                : null;
        OrgLookup placementLookup = employeePlacementService.buildOrgLookup(org);

        List<Employee> orgAllEmployees = employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(org.getId());
        List<Employee> visibleOrgEmployees = orgAllEmployees.stream()
                .filter(e -> accessService.canViewEmployee(ctx, e))
                .toList();

        List<Employee> allEmployees = visibleOrgEmployees;

        // Filter by department if requested
        if (departmentFilter != null && !departmentFilter.isBlank() && !"all".equalsIgnoreCase(departmentFilter.trim())) {
            String targetDept = departmentFilter.trim();
            allEmployees = allEmployees.stream()
                    .filter(e -> targetDept.equalsIgnoreCase(e.getDepartmentName()) ||
                            (e.getDepartment() != null && targetDept.equalsIgnoreCase(e.getDepartment().getName())))
                    .toList();
        }

        // Map with placement metadata once
        List<EmployeeDto> employeeDtos = allEmployees.stream()
                .map(e -> mapToEmployeeDto(ctx, e, placementLookup))
                .toList();

        if (search != null && !search.isBlank()) {
            String needle = search.trim().toLowerCase(Locale.ROOT);
            employeeDtos = employeeDtos.stream()
                    .filter(d -> (d.getFullName() != null && d.getFullName().toLowerCase(Locale.ROOT).contains(needle))
                            || (d.getEmail() != null && d.getEmail().toLowerCase(Locale.ROOT).contains(needle))
                            || (d.getJobTitle() != null && d.getJobTitle().toLowerCase(Locale.ROOT).contains(needle))
                            || (d.getDepartmentName() != null && d.getDepartmentName().toLowerCase(Locale.ROOT).contains(needle))
                            || (d.getAccessRoleName() != null && d.getAccessRoleName().toLowerCase(Locale.ROOT).contains(needle))
                            || (d.getRoleTitle() != null && d.getRoleTitle().toLowerCase(Locale.ROOT).contains(needle))
                            || (d.getTeamNames() != null && d.getTeamNames().stream().anyMatch(t -> t != null && t.toLowerCase(Locale.ROOT).contains(needle))))
                    .toList();
        }

        if (roleFilter != null && !roleFilter.isBlank() && !"all".equalsIgnoreCase(roleFilter.trim())) {
            String targetRole = roleFilter.trim();
            employeeDtos = employeeDtos.stream()
                    .filter(d -> targetRole.equalsIgnoreCase(d.getRoleTitle())
                            || targetRole.equalsIgnoreCase(d.getAccessRoleName())
                            || targetRole.equalsIgnoreCase(d.getAccessRoleCode()))
                    .toList();
        }

        if (accessLevelFilter != null) {
            employeeDtos = employeeDtos.stream()
                    .filter(d -> Objects.equals(d.getAccessLevel(), accessLevelFilter))
                    .toList();
        }

        if (scopeFilter != null) {
            if (scopeFilter.isSelfOnly()) {
                UUID selfEmpId = ctx.employee() != null ? ctx.employee().getId() : null;
                employeeDtos = employeeDtos.stream()
                        .filter(d -> selfEmpId != null && Objects.equals(d.getId(), selfEmpId))
                        .toList();
            } else if (scopeFilter.selectedTeamId() != null) {
                UUID targetTeamId = scopeFilter.selectedTeamId();
                employeeDtos = employeeDtos.stream()
                        .filter(d -> d.getTeams() != null && d.getTeams().stream().anyMatch(t -> Objects.equals(t.getTeamId(), targetTeamId)))
                        .toList();
            } else if (scopeFilter.selectedDepartmentId() != null) {
                UUID targetDeptId = scopeFilter.selectedDepartmentId();
                employeeDtos = employeeDtos.stream()
                        .filter(d -> Objects.equals(d.getDepartmentId(), targetDeptId))
                        .toList();
            }
        }

        if (teamIdFilter != null) {
            employeeDtos = employeeDtos.stream()
                    .filter(d -> d.getTeams() != null && d.getTeams().stream().anyMatch(t -> Objects.equals(t.getTeamId(), teamIdFilter)))
                    .toList();
        }

        if (Boolean.TRUE.equals(unassignedOnly)) {
            employeeDtos = employeeDtos.stream()
                    .filter(EmployeeDto::isUnassigned)
                    .toList();
        }

        if (statusFilter != null && !statusFilter.isBlank() && !"ALL".equalsIgnoreCase(statusFilter.trim())) {
            String targetStatus = statusFilter.trim();
            employeeDtos = employeeDtos.stream()
                    .filter(d -> targetStatus.equalsIgnoreCase(d.getStatus()))
                    .toList();
        }

        Set<UUID> survivingIds = employeeDtos.stream().map(EmployeeDto::getId).collect(java.util.stream.Collectors.toSet());
        List<Employee> filteredEmployeeEntities = allEmployees.stream()
                .filter(e -> survivingIds.contains(e.getId()))
                .toList();

        // Resolve active employee detail
        Employee activeEmployee = null;
        if (activeId != null) {
            activeEmployee = filteredEmployeeEntities.stream()
                    .filter(e -> Objects.equals(e.getId(), activeId))
                    .findFirst()
                    .orElse(null);
        }
        if (activeEmployee == null) {
            activeEmployee = filteredEmployeeEntities.isEmpty() ? null : filteredEmployeeEntities.get(0);
        }

        EmployeeDetailDto detailDto = activeEmployee != null ? buildEmployeeDetail(ctx, activeEmployee) : null;

        List<DepartmentDto> departmentDtos = departmentRepository.findByOrganizationIdOrderBySortOrderAsc(org.getId())
                .stream()
                .filter(d -> accessService.canViewDepartment(ctx, d))
                .map(d -> DepartmentDto.builder()
                        .id(d.getId())
                        .name(d.getName())
                        .subtitle(d.getSubtitle())
                        .memberCount((int) visibleOrgEmployees.stream()
                                .filter(e -> (e.getDepartment() != null && Objects.equals(e.getDepartment().getId(), d.getId()))
                                        || (e.getDepartment() == null && d.getName().equalsIgnoreCase(e.getDepartmentName())))
                                .count())
                        .build())
                .toList();

        List<WorkspaceRoleDto> roleDtos = roleRepository.findByOrganizationIdOrderBySortOrderAsc(org.getId())
                .stream()
                .map(r -> mapToRoleDto(r, visibleOrgEmployees))
                .toList();

        TeamStructureNodeDto structureDto = buildTeamStructure(ctx, org, visibleOrgEmployees);

        int peopleCount = visibleOrgEmployees.size();
        int rolesCount = (int) roleRepository.countByOrganizationId(org.getId());

        String firstDeptName = departmentDtos.isEmpty() ? "" : departmentDtos.get(0).getName();
        String firstDeptSubtitle = departmentDtos.isEmpty() || departmentDtos.get(0).getSubtitle() == null
                ? "" : departmentDtos.get(0).getSubtitle();

        return EmployeeDirectoryResponseDto.builder()
                .employees(employeeDtos)
                .activeEmployee(detailDto)
                .departments(departmentDtos)
                .roles(roleDtos)
                .teamStructure(structureDto)
                .peopleCount(peopleCount)
                .rolesCount(rolesCount)
                .selectedDepartmentName(firstDeptName)
                .selectedDepartmentSubtitle(firstDeptSubtitle)
                .build();
    }

    @Transactional(readOnly = true)
    public EmployeeOnboardingDto getOnboardingEmployees(
            String statusFilter,
            String search,
            UUID departmentId,
            UUID teamId,
            int page,
            int size
    ) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        accessService.requireOrganizationAccountType(org, "Employee onboarding");
        List<Employee> allEmployees = employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(org.getId());
        String normalizedSearch = search != null ? search.trim().toLowerCase(Locale.ROOT) : "";
        String normalizedStatus = statusFilter != null ? statusFilter.trim().toUpperCase(Locale.ROOT) : "ALL";

        Set<UUID> teamMemberIds = null;
        if (teamId != null) {
            teamMemberIds = teamMemberRepository.findByTeamIdAndStatusWithEmployee(teamId, "ACTIVE").stream()
                    .map(tm -> tm.getEmployee().getId())
                    .collect(java.util.stream.Collectors.toSet());
        }

        OrgLookup placementLookup = employeePlacementService.buildOrgLookup(org);
        List<EmployeeOnboardingDto.Item> scopedItems = new ArrayList<>();
        long passwordPending = 0;
        long profilePending = 0;
        long completed = 0;

        for (Employee emp : allEmployees) {
            if (!accessService.canViewEmployee(ctx, emp)) {
                continue;
            }
            if (departmentId != null && (emp.getDepartment() == null || !departmentId.equals(emp.getDepartment().getId()))) {
                continue;
            }
            if (teamMemberIds != null && !teamMemberIds.contains(emp.getId())) {
                continue;
            }
            OrganizationPlacementResponseDto placement = employeePlacementService.toPlacementDto(ctx, emp, placementLookup);
            String deptName = placement.getDepartmentName() != null
                    ? placement.getDepartmentName()
                    : (emp.getDepartment() != null ? emp.getDepartment().getName() : "Unassigned");
            String teamName = placement.getTeams() != null && !placement.getTeams().isEmpty()
                    ? placement.getTeams().stream().map(EmployeePlacementDto.TeamPlacementItemDto::getTeamName).collect(java.util.stream.Collectors.joining(", "))
                    : null;
            String roleLabel = emp.getRoleTitle() != null && !emp.getRoleTitle().isBlank() ? emp.getRoleTitle() : "Employee";

            if (!normalizedSearch.isEmpty()) {
                boolean matches = (emp.getFullName() != null && emp.getFullName().toLowerCase(Locale.ROOT).contains(normalizedSearch))
                        || (emp.getEmail() != null && emp.getEmail().toLowerCase(Locale.ROOT).contains(normalizedSearch))
                        || deptName.toLowerCase(Locale.ROOT).contains(normalizedSearch)
                        || (teamName != null && teamName.toLowerCase(Locale.ROOT).contains(normalizedSearch))
                        || roleLabel.toLowerCase(Locale.ROOT).contains(normalizedSearch);
                if (!matches) {
                    continue;
                }
            }

            User linkedUser = emp.getUser();
            boolean mustChangePw = linkedUser != null && linkedUser.isMustChangePassword();
            boolean profileReq = linkedUser != null && linkedUser.isOnboardingProfileRequired();
            String onboardingStatus = mustChangePw
                    ? "PASSWORD_PENDING"
                    : (profileReq ? "PROFILE_PENDING" : "COMPLETED");

            switch (onboardingStatus) {
                case "PASSWORD_PENDING" -> passwordPending++;
                case "PROFILE_PENDING" -> profilePending++;
                default -> completed++;
            }

            if (!"ALL".equals(normalizedStatus) && !normalizedStatus.equals(onboardingStatus)) {
                continue;
            }

            scopedItems.add(EmployeeOnboardingDto.Item.builder()
                    .employeeId(emp.getId())
                    .userId(linkedUser != null ? linkedUser.getId() : null)
                    .fullName(emp.getFullName())
                    .email(emp.getEmail())
                    .jobTitle(emp.getJobTitle())
                    .departmentName(deptName)
                    .teamName(teamName)
                    .roleLabel(roleLabel)
                    .joiningDate(emp.getJoiningDate())
                    .accountStatus(emp.getStatus())
                    .mustChangePassword(mustChangePw)
                    .onboardingProfileRequired(profileReq)
                    .onboardingStatus(onboardingStatus)
                    .build());
        }

        long totalMatching = scopedItems.size();
        int safeSize = Math.max(1, Math.min(size, 100));
        int safePage = Math.max(0, page);
        int fromIdx = Math.min(safePage * safeSize, scopedItems.size());
        int toIdx = Math.min(fromIdx + safeSize, scopedItems.size());
        List<EmployeeOnboardingDto.Item> pagedItems = scopedItems.subList(fromIdx, toIdx);
        int totalPages = Math.max(1, (int) Math.ceil((double) totalMatching / safeSize));

        return EmployeeOnboardingDto.builder()
                .summary(EmployeeOnboardingDto.Summary.builder()
                        .totalEmployees(passwordPending + profilePending + completed)
                        .passwordPending(passwordPending)
                        .profilePending(profilePending)
                        .completed(completed)
                        .canCreate(accessService.canCreateOrganizationEmployee(ctx))
                        .build())
                .items(pagedItems)
                .page(safePage)
                .size(safeSize)
                .totalItems(totalMatching)
                .totalPages(totalPages)
                .build();
    }

    @Transactional(readOnly = true)
    public EmployeeDetailDto getEmployeeDetail(UUID employeeId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Employee emp = findEmployeeOrThrow(employeeId, org.getId());
        accessService.requireCanViewEmployee(ctx, emp);
        return buildEmployeeDetail(ctx, emp);
    }

    @Transactional(readOnly = true)
    public EmployeeProfileResponseDto getEmployeeProfile(UUID employeeId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Employee emp = findEmployeeOrThrow(employeeId, org.getId());
        accessService.requireCanViewEmployee(ctx, emp);
        ResolvedFieldVisibility vis = profilePrivacyService.resolveFieldVisibility(ctx, emp);
        boolean canViewPrivate = accessService.canViewPrivateEmployeeDetails(ctx, emp);
        boolean canViewScopedWork = vis.canViewWorkDetails();
        EmployeeDto profile = mapToEmployeeDto(ctx, emp);
        OperationalRoleInfo empOpRole = accessService.resolveOperationalRoleForEmployee(org, emp);

        String orgRole = profile.getOrganizationRole() != null ? profile.getOrganizationRole() : "MEMBER";
        String deptRole = emp.getDepartment() != null
                ? departmentMemberRepository.findByDepartmentIdAndEmployeeIdAndMembershipStatus(
                                emp.getDepartment().getId(), emp.getId(), "ACTIVE")
                        .map(DepartmentMember::getDepartmentRole)
                        .orElse("Member")
                : "Unassigned";

        OrganizationInfo orgInfo = OrganizationInfo.builder()
                .organizationId(org.getId())
                .organizationName(org.getName())
                .organizationRole(orgRole)
                .primaryDepartmentId(emp.getDepartment() != null ? emp.getDepartment().getId() : null)
                .primaryDepartmentName(emp.getDepartment() != null ? emp.getDepartment().getName() : "Unassigned")
                .departmentRole(deptRole)
                .reportingManagerName(canViewScopedWork ? emp.getReportingManagerName() : null)
                .build();

        List<TeamMember> allTeamRows = teamMemberRepository.findByOrganizationIdAndEmployeeId(org.getId(), emp.getId());
        List<EmployeeTeamMembershipDto> teams = allTeamRows.stream()
                .map(tm -> EmployeeTeamMembershipDto.builder()
                        .teamId(tm.getTeam().getId())
                        .teamCode(tm.getTeam().getCode())
                        .teamName(tm.getTeam().getName())
                        .departmentId(tm.getTeam().getDepartment() != null ? tm.getTeam().getDepartment().getId() : null)
                        .departmentName(tm.getTeam().getDepartment() != null ? tm.getTeam().getDepartment().getName() : "")
                        .memberRole(tm.getMemberRole())
                        .status(tm.getStatus())
                        .joinedDate(tm.getJoinedDate())
                        .leftAt(tm.getLeftAt())
                        .teamLead(tm.getTeam().getTeamLead() != null && Objects.equals(tm.getTeam().getTeamLead().getId(), emp.getId()))
                        .build())
                .toList();

        List<UUID> activeTeamIds = allTeamRows.stream()
                .filter(tm -> "ACTIVE".equalsIgnoreCase(tm.getStatus()))
                .map(tm -> tm.getTeam().getId())
                .toList();

        Map<UUID, EmployeeProjectSummaryDto> projectMap = new LinkedHashMap<>();
        if (!activeTeamIds.isEmpty()) {
            for (ProjectTeamAssignment pta : projectTeamAssignmentRepository
                    .findByOrganizationIdAndTeamIdInWithDetails(org.getId(), activeTeamIds)) {
                Project p = pta.getProject();
                if (accessService.canViewProject(ctx, p)) {
                    projectMap.putIfAbsent(p.getId(), EmployeeProjectSummaryDto.builder()
                            .projectId(p.getId())
                            .projectCode(p.getProjectCode())
                            .projectName(p.getName())
                            .teamName(pta.getTeam().getName())
                            .role(p.getOwner() != null && emp.getUser() != null && Objects.equals(p.getOwner().getId(), emp.getUser().getId())
                                    ? "Owner" : "Team Member")
                            .status(p.getStatus() != null ? p.getStatus().name() : "ACTIVE")
                            .priority(p.getPriority())
                            .dueDate(p.getDueDate())
                            .progress(p.getProgress() != null ? p.getProgress() : 0)
                            .build());
                }
            }
        }
        if (emp.getUser() != null) {
            for (Project p : projectRepository.findByOrganizationIdWithDetails(org.getId())) {
                if (p.getOwner() != null && Objects.equals(p.getOwner().getId(), emp.getUser().getId())
                        && accessService.canViewProject(ctx, p)) {
                    projectMap.putIfAbsent(p.getId(), EmployeeProjectSummaryDto.builder()
                            .projectId(p.getId())
                            .projectCode(p.getProjectCode())
                            .projectName(p.getName())
                            .teamName(p.getTeamName())
                            .role("Project Owner")
                            .status(p.getStatus() != null ? p.getStatus().name() : "ACTIVE")
                            .priority(p.getPriority())
                            .dueDate(p.getDueDate())
                            .progress(p.getProgress() != null ? p.getProgress() : 0)
                            .build());
                }
            }
        }

        List<EmployeeTaskItemDto> tasks = Collections.emptyList();
        if (emp.getUser() != null && canViewScopedWork) {
            tasks = taskRepository.findByOrganizationIdAndAssigneeId(org.getId(), emp.getUser().getId(), PageRequest.of(0, 30))
                    .stream()
                    .filter(t -> accessService.canViewTask(ctx, t))
                    .map(t -> EmployeeTaskItemDto.builder()
                            .taskId(t.getId())
                            .title(t.getTitle())
                            .projectName(t.getProject() != null ? t.getProject().getName() : "Workspace")
                            .priority(t.getPriority() != null ? t.getPriority().name() : "MEDIUM")
                            .status(t.getStatus() != null ? t.getStatus().name() : "TODO")
                            .dueDate(t.getDueDate())
                            .blocked(t.isBlocked())
                            .build())
                    .toList();
        }

        List<EmployeeActivityItemDto> activity = canViewScopedWork
                ? activityEventRepository
                        .findRecentByOrganizationId(org.getId(), PageRequest.of(0, 40))
                        .stream()
                        .filter(ev -> (emp.getUser() != null && ev.getActor() != null && Objects.equals(ev.getActor().getId(), emp.getUser().getId()))
                                || (ev.getEntityId() != null && Objects.equals(ev.getEntityId(), emp.getId())))
                        .limit(20)
                        .map(ev -> EmployeeActivityItemDto.builder()
                                .id(ev.getId())
                                .eventType(ev.getEventType() != null ? ev.getEventType().name() : "EVENT")
                                .title(ev.getTitle())
                                .summary(ev.getDescription())
                                .createdAt(ev.getEventTimestamp())
                                .build())
                        .toList()
                : Collections.emptyList();

        List<EmployeeTransferHistoryDto> transferHistory = canViewPrivate
                ? employeeTransferRepository
                        .findByEmployeeIdAndOrganizationIdWithDetails(emp.getId(), org.getId())
                        .stream()
                        .map(tr -> EmployeeTransferHistoryDto.builder()
                                .id(tr.getId())
                                .fromDepartmentName(tr.getFromDepartment() != null ? tr.getFromDepartment().getName() : "Unassigned")
                                .toDepartmentName(tr.getToDepartment() != null ? tr.getToDepartment().getName() : "--")
                                .effectiveDate(tr.getEffectiveDate())
                                .reason(tr.getReason())
                                .additionalNotes(tr.getAdditionalNotes())
                                .previousJobTitle(tr.getPreviousJobTitle())
                                .newJobTitle(tr.getNewJobTitle())
                                .departmentRole(tr.getDepartmentRole())
                                .teamAction(tr.getTeamAction())
                                .transferredByName(tr.getTransferredBy() != null ? tr.getTransferredBy().getFullName() : "Admin")
                                .createdAt(tr.getCreatedAt())
                                .build())
                        .toList()
                : Collections.emptyList();

        List<DepartmentMembershipHistoryDto> departmentHistory = departmentMemberRepository
                .findByOrganizationIdAndEmployeeIdOrderByJoinedAtDesc(org.getId(), emp.getId())
                .stream()
                .map(dm -> DepartmentMembershipHistoryDto.builder()
                        .id(dm.getId())
                        .departmentId(dm.getDepartment().getId())
                        .departmentName(dm.getDepartment().getName())
                        .departmentRole(dm.getDepartmentRole())
                        .membershipStatus(dm.getMembershipStatus())
                        .primary(dm.isPrimary())
                        .joinedAt(dm.getJoinedAt())
                        .leftAt(dm.getLeftAt())
                        .build())
                .toList();

        List<EmployeeResponsibilityDto> responsibilities = responsibilityRepository
                .findByEmployeeIdOrderBySortOrderAscCreatedAtAsc(emp.getId())
                .stream()
                .map(r -> EmployeeResponsibilityDto.builder()
                        .id(r.getId())
                        .title(r.getTitle())
                        .primary(r.isPrimary())
                        .sortOrder(r.getSortOrder())
                        .build())
                .toList();

        List<EmployeeSharedDocumentDto> docs = vis.canViewDocuments()
                ? sharedDocumentRepository.findByEmployeeIdOrderBySortOrderAsc(emp.getId()).stream()
                        .filter(d -> !d.isConfidential() || vis.self() || vis.canViewHrConfidential())
                        .map(d -> EmployeeSharedDocumentDto.builder()
                                .id(d.getId())
                                .documentTitle(d.getDocumentTitle())
                                .maintainedByLabel(d.getMaintainedByLabel())
                                .documentUrl(d.getDocumentUrl())
                                .cardTheme(d.getCardTheme())
                                .build())
                        .toList()
                : List.of();

        WorkSummary workSummary = null;
        if (vis.canViewPerformance()) {
            long activeProj = projectMap.values().stream()
                    .filter(p -> "ACTIVE".equalsIgnoreCase(p.getStatus()) || "ON_HOLD".equalsIgnoreCase(p.getStatus()))
                    .count();
            long doneProj = projectMap.values().stream()
                    .filter(p -> "COMPLETED".equalsIgnoreCase(p.getStatus()))
                    .count();
            List<Task> empAllTasks = emp.getUser() != null
                    ? taskRepository.findByOrganizationIdAndAssigneeId(org.getId(), emp.getUser().getId(), PageRequest.of(0, 200))
                            .stream().filter(t -> accessService.canViewTask(ctx, t)).toList()
                    : List.of();
            LocalDate today = LocalDate.now(ZoneId.of("UTC"));
            long doneTasks = empAllTasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
            long pendingTasks = empAllTasks.stream().filter(t -> t.getStatus() != null && t.getStatus().isOpen()).count();
            long overdueTasks = empAllTasks.stream().filter(t -> t.getStatus() != null && t.getStatus().isOpen()
                    && t.getDueDate() != null && t.getDueDate().isBefore(today)).count();
            long deadlineDone = empAllTasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED && t.getDueDate() != null).count();
            long onTimeDone = empAllTasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED && t.getDueDate() != null
                    && t.getCompletedAt() != null
                    && !LocalDate.ofInstant(t.getCompletedAt(), ZoneId.of("UTC")).isAfter(t.getDueDate())).count();
            Double onTimeRate = deadlineDone > 0 ? Math.round((onTimeDone * 1000.0) / deadlineDone) / 10.0 : null;
            workSummary = WorkSummary.builder()
                    .totalProjects(projectMap.size())
                    .completedProjects(doneProj)
                    .activeProjects(activeProj)
                    .totalTasks(empAllTasks.size())
                    .completedTasks(doneTasks)
                    .pendingTasks(pendingTasks)
                    .overdueTasks(overdueTasks)
                    .onTimeCompletionRate(onTimeRate)
                    .build();
        }

        boolean canManage = accessService.canManageOrganizationAdmin(ctx);
        boolean canManageTeams = canManage || accessService.isDepartmentHeadOrAssistant(ctx);
        return EmployeeProfileResponseDto.builder()
                .profile(profile)
                .viewerRelationship(vis.viewerRelationship())
                .operationalRole(empOpRole.code())
                .operationalRoleLabel(empOpRole.label())
                .accessLevel(profile.getAccessLevel())
                .accessLevelLabel(profile.getAccessLevelLabel())
                .accessRoleCode(profile.getAccessRoleCode())
                .accessRoleName(profile.getAccessRoleName())
                .organizationInfo(orgInfo)
                .teams(teams)
                .projects(new ArrayList<>(projectMap.values()))
                .tasks(tasks)
                .activity(activity)
                .transferHistory(transferHistory)
                .departmentHistory(departmentHistory)
                .responsibilities(responsibilities)
                .documents(docs)
                .workSummary(workSummary)
                .fieldVisibility(FieldVisibility.builder()
                        .self(vis.self())
                        .emailVisible(vis.canViewEmail())
                        .phoneVisible(vis.canViewPhone())
                        .bioVisible(vis.canViewBio())
                        .dateOfBirthVisible(vis.canViewDateOfBirth())
                        .addressVisible(vis.canViewAddress())
                        .emergencyContactVisible(vis.canViewEmergencyContact())
                        .performanceVisible(vis.canViewPerformance())
                        .documentsVisible(vis.canViewDocuments())
                        .workDetailsVisible(vis.canViewWorkDetails())
                        .build())
                .capabilities(Capabilities.builder()
                        .canManage(canManage)
                        .canTransfer(canManage)
                        .canChangeStatus(canManage)
                        .canManageTeams(canManageTeams)
                        .build())
                .build();
    }

    @Transactional
    public EmployeeDto createEmployee(CreateEmployeeRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        accessService.requireOrganizationAccountType(ctx.organization(), "Creating employees");
        accessService.requireCanCreateEmployee(ctx, req.getDepartmentId());
        Organization org = ctx.organization();

        // If a Department Head creates an employee without specifying departmentId, default to their led department
        if (req.getDepartmentId() == null && ctx.role() != MembershipRole.OWNER && ctx.role() != MembershipRole.ADMIN) {
            List<UUID> ledDeptIds = accessService.getLedDepartmentIds(ctx);
            if (!ledDeptIds.isEmpty()) {
                req.setDepartmentId(ledDeptIds.get(0));
            }
        }

        validateCreateRequest(req, org.getId());

        ResolvedCreatedRole resolvedRole = resolveCreatedEmployeeRole(req, ctx, org);
        Team targetTeam = null;
        if (req.getTeamId() != null) {
            targetTeam = teamRepository.findByIdAndOrganizationIdWithDetails(req.getTeamId(), org.getId())
                    .orElseThrow(() -> new BadRequestException("Selected team does not exist in this organization"));
            if (!"ACTIVE".equalsIgnoreCase(targetTeam.getStatus())) {
                throw new BadRequestException("Cannot add employee to an archived team");
            }
            if (req.getDepartmentId() == null && targetTeam.getDepartment() != null) {
                req.setDepartmentId(targetTeam.getDepartment().getId());
            }
        }

        ResolvedDepartment dept = resolveDepartment(org, req);
        String email = req.getEmail().trim().toLowerCase(Locale.ROOT);
        String fullName = req.getFullName().trim();
        String trimmedJobTitle = req.getJobTitle().trim();

        User savedUser = userRepository.save(User.builder()
                .id(UUID.randomUUID())
                .email(email)
                .fullName(fullName)
                .passwordHash(passwordEncoder.encode(req.getPassword()))
                .status(UserStatus.ACTIVE)
                .mustChangePassword(true)
                .onboardingProfileRequired(true)
                .build());

        UserProfile profile = UserProfile.builder()
                .user(savedUser)
                .jobTitle(trimmedJobTitle)
                .phoneNumber(cleanString(req.getPhone()))
                .build();
        userProfileRepository.save(profile);

        legalAcceptanceRepository.save(LegalAcceptance.builder()
                .user(savedUser)
                .organization(org)
                .termsAccepted(true)
                .privacyAccepted(true)
                .authorizedToRegister(false)
                .acceptedAt(Instant.now())
                .build());

        membershipRepository.save(OrganizationMembership.builder()
                .organization(org)
                .user(savedUser)
                .role(resolvedRole.membershipRole())
                .status(MembershipStatus.ACTIVE)
                .build());

        roleManagementService.assignSpecificRoleOnOnboarding(
                org, savedUser, resolvedRole.orgRole(), resolvedRole.membershipRole(), ctx.user());

        int currentCount = (int) employeeRepository.countByOrganizationId(org.getId());
        if (req.getRoleTitle() == null || req.getRoleTitle().isBlank()) {
            req.setRoleTitle(resolvedRole.displayName());
        }
        Employee employee = buildNewEmployee(org, req, dept, currentCount);
        employee.setUser(savedUser);
        Employee saved = employeeRepository.save(employee);

        if (dept.entity() != null) {
            departmentMemberRepository.save(DepartmentMember.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .department(dept.entity())
                    .employee(saved)
                    .departmentRole("Member")
                    .membershipStatus("ACTIVE")
                    .primary(true)
                    .joinedAt(Instant.now())
                    .addedBy(ctx.user())
                    .build());
        }

        if (targetTeam != null) {
            teamMemberRepository.save(TeamMember.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .team(targetTeam)
                    .employee(saved)
                    .memberRole("Member")
                    .status("ACTIVE")
                    .joinedDate(LocalDate.now())
                    .addedBy(ctx.user())
                    .build());
        }

        saveResponsibilities(org, saved, req.getResponsibilities());
        createStarterTask(org, savedUser);

        return mapToEmployeeDto(saved);
    }

    private record ResolvedCreatedRole(OrgRole orgRole, MembershipRole membershipRole, String displayName) {}

    private ResolvedCreatedRole resolveCreatedEmployeeRole(CreateEmployeeRequestDto req, AccessContext ctx, Organization org) {
        if (req.getOrgRoleId() != null) {
            OrgRole orgRole = orgRoleRepository.findByIdAndOrganizationId(req.getOrgRoleId(), org.getId())
                    .orElseThrow(() -> new BadRequestException("Selected role does not exist in this organization"));
            if (!"ACTIVE".equalsIgnoreCase(orgRole.getStatus())) {
                throw new BadRequestException("Selected role is archived and cannot be assigned");
            }
            MembershipRole mapped = switch (orgRole.getCode() != null ? orgRole.getCode().toUpperCase(Locale.ROOT) : "") {
                case PermissionCatalogRegistry.ROLE_CODE_OWNER -> MembershipRole.OWNER;
                case PermissionCatalogRegistry.ROLE_CODE_ADMIN -> MembershipRole.ADMIN;
                case PermissionCatalogRegistry.ROLE_CODE_DEPARTMENT_HEAD, PermissionCatalogRegistry.ROLE_CODE_TEAM_LEAD -> MembershipRole.MANAGER;
                default -> MembershipRole.MEMBER;
            };
            if (mapped == MembershipRole.OWNER && ctx.role() != MembershipRole.OWNER) {
                throw new ForbiddenException("Only organization Owners can create another Owner");
            }
            if ((mapped == MembershipRole.ADMIN || (orgRole.getAccessLevel() != null && orgRole.getAccessLevel() >= 4))
                    && ctx.role() != MembershipRole.OWNER && ctx.role() != MembershipRole.ADMIN) {
                throw new ForbiddenException("You do not have authority to assign an administrative role");
            }
            return new ResolvedCreatedRole(orgRole, mapped, orgRole.getName());
        }

        MembershipRole targetRole = MembershipRole.MEMBER;
        if (req.getOrgRole() != null && !req.getOrgRole().isBlank()) {
            try {
                targetRole = MembershipRole.valueOf(req.getOrgRole().trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw new BadRequestException("Invalid organization role: " + req.getOrgRole());
            }
        }
        if (targetRole == MembershipRole.OWNER && ctx.role() != MembershipRole.OWNER) {
            throw new ForbiddenException("Only organization Owners can create another Owner");
        }
        if (targetRole == MembershipRole.ADMIN && ctx.role() != MembershipRole.OWNER && ctx.role() != MembershipRole.ADMIN) {
            throw new ForbiddenException("You do not have authority to assign an Admin role");
        }
        String code = switch (targetRole) {
            case OWNER -> PermissionCatalogRegistry.ROLE_CODE_OWNER;
            case ADMIN -> PermissionCatalogRegistry.ROLE_CODE_ADMIN;
            case MANAGER -> PermissionCatalogRegistry.ROLE_CODE_TEAM_LEAD;
            case MEMBER -> PermissionCatalogRegistry.ROLE_CODE_EMPLOYEE;
        };
        OrgRole orgRole = orgRoleRepository.findByOrganizationIdAndCodeIgnoreCase(org.getId(), code).orElse(null);
        String label = orgRole != null ? orgRole.getName() : switch (targetRole) {
            case OWNER -> "Owner";
            case ADMIN -> "Organization Admin";
            case MANAGER -> "Manager";
            case MEMBER -> "Employee";
        };
        return new ResolvedCreatedRole(orgRole, targetRole, label);
    }

    private void validateCreateRequest(CreateEmployeeRequestDto req, UUID orgId) {
        if (req.getFullName() == null || req.getFullName().isBlank()) {
            throw new BadRequestException("Full name is required");
        }
        if (req.getEmail() == null || req.getEmail().isBlank()) {
            throw new BadRequestException("Email is required");
        }
        if (req.getJobTitle() == null || req.getJobTitle().isBlank()) {
            throw new BadRequestException("Job title is required");
        }
        if (req.getPassword() == null || req.getPassword().isBlank()) {
            throw new BadRequestException("Temporary password is required");
        }
        PasswordPolicyValidator.validate(req.getPassword());

        String email = req.getEmail().trim().toLowerCase(Locale.ROOT);
        if (employeeRepository.findByOrganizationIdAndEmailIgnoreCase(orgId, email).isPresent()) {
            throw new BadRequestException("An employee with this email already exists: " + email);
        }
        if (userRepository.findByEmailIgnoreCase(email).isPresent()) {
            throw new ConflictException("A user account with this email already exists: " + email);
        }
    }

    private ResolvedDepartment resolveDepartment(Organization org, CreateEmployeeRequestDto req) {
        String deptName = req.getDepartmentName() != null && !req.getDepartmentName().isBlank()
                ? req.getDepartmentName().trim()
                : DEFAULT_DEPARTMENT_NAME;

        if (req.getDepartmentId() != null) {
            Department dept = departmentRepository.findByIdAndOrganizationId(req.getDepartmentId(), org.getId())
                    .orElseThrow(() -> new BadRequestException("Selected department does not exist in this organization"));
            if (!"ACTIVE".equalsIgnoreCase(dept.getStatus())) {
                throw new BadRequestException("Cannot add employee to an archived department");
            }
            return new ResolvedDepartment(dept, dept.getName());
        }

        Department dept = departmentRepository.findByOrganizationIdAndNameIgnoreCase(org.getId(), deptName).orElse(null);
        if (dept != null && !"ACTIVE".equalsIgnoreCase(dept.getStatus())) {
            throw new BadRequestException("Cannot add employee to an archived department");
        }
        return new ResolvedDepartment(dept, dept != null ? dept.getName() : deptName);
    }

    private Employee buildNewEmployee(Organization org, CreateEmployeeRequestDto req, ResolvedDepartment dept, int currentCount) {
        String cardTheme = req.getCardTheme();
        if (cardTheme == null || cardTheme.isBlank()) {
            cardTheme = CARD_THEMES.get(currentCount % CARD_THEMES.size());
        }

        int nextSort = currentCount + 1;
        String empNum = req.getEmployeeIdNumber() != null && !req.getEmployeeIdNumber().isBlank()
                ? req.getEmployeeIdNumber().trim()
                : String.format("MEMBER %02d", nextSort);

        String trimmedJobTitle = req.getJobTitle().trim();
        String shortBio = req.getShortBio() != null && !req.getShortBio().isBlank()
                ? req.getShortBio().trim()
                : trimmedJobTitle + " contributing to " + dept.name() + ".";
        String detailedBio = req.getDetailedBio() != null && !req.getDetailedBio().isBlank()
                ? req.getDetailedBio().trim()
                : shortBio;

        return Employee.builder()
                .organization(org)
                .employeeIdNumber(empNum)
                .fullName(req.getFullName().trim())
                .initials(computeInitials(req.getFullName()))
                .email(req.getEmail().trim().toLowerCase(Locale.ROOT))
                .phone(cleanString(req.getPhone()))
                .jobTitle(trimmedJobTitle)
                .department(dept.entity())
                .departmentName(dept.name())
                .companyName(defaultIfBlank(req.getCompanyName(), org.getName()))
                .shortBio(shortBio)
                .detailedBio(detailedBio)
                .cardTheme(cardTheme)
                .roleTitle(defaultIfBlank(req.getRoleTitle(), "Employee"))
                .employmentType(defaultIfBlank(req.getEmploymentType(), "Full-time"))
                .workLocation(defaultIfBlank(req.getWorkLocation(), "Remote"))
                .joiningDate(req.getJoiningDate() != null ? req.getJoiningDate() : LocalDate.now(ZoneId.systemDefault()))
                .reportingManagerName(cleanString(req.getReportingManagerName()))
                .status("ACTIVE")
                .sortOrder(nextSort)
                .build();
    }

    private void saveResponsibilities(Organization org, Employee employee, List<String> responsibilities) {
        if (responsibilities != null && !responsibilities.isEmpty()) {
            int order = 1;
            for (String title : responsibilities) {
                if (title != null && !title.isBlank()) {
                    responsibilityRepository.save(EmployeeResponsibility.builder()
                            .organization(org)
                            .employee(employee)
                            .title(title.trim())
                            .primary(order == 1)
                            .sortOrder(order++)
                            .build());
                }
            }
        } else {
            // Add default responsibility based on job title
            responsibilityRepository.save(EmployeeResponsibility.builder()
                    .organization(org)
                    .employee(employee)
                    .title(employee.getJobTitle() + " deliverables")
                    .primary(true)
                    .sortOrder(1)
                    .build());
        }
    }

    private void createStarterTask(Organization org, User user) {
        taskRepository.save(Task.builder()
                .organization(org)
                .creator(user)
                .assignee(user)
                .title("Initial onboarding & setup")
                .description("Complete workspace orientation and account setup.")
                .status(TaskStatus.IN_PROGRESS)
                .priority(TaskPriority.MEDIUM)
                .build());
    }

    private static String cleanString(String val) {
        return val != null && !val.isBlank() ? val.trim() : null;
    }

    private static String defaultIfBlank(String val, String defaultValue) {
        return val != null && !val.isBlank() ? val.trim() : defaultValue;
    }

    @Transactional
    public EmployeeResponsibilityDto addResponsibility(UUID employeeId, AddResponsibilityRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        accessService.requireOrganizationAccountType(ctx.organization(), "Managing employee responsibilities");
        accessService.requireCanManageOrganizationEmployees(ctx);
        Organization org = ctx.organization();
        Employee emp = findEmployeeOrThrow(employeeId, org.getId());

        if (req.getTitle() == null || req.getTitle().isBlank()) {
            throw new BadRequestException("Responsibility title cannot be empty");
        }

        int count = (int) responsibilityRepository.countByEmployeeId(emp.getId());
        EmployeeResponsibility resp = EmployeeResponsibility.builder()
                .organization(org)
                .employee(emp)
                .title(req.getTitle().trim())
                .primary(req.isPrimary())
                .sortOrder(count + 1)
                .build();

        EmployeeResponsibility saved = responsibilityRepository.save(resp);
        return EmployeeResponsibilityDto.builder()
                .id(saved.getId())
                .title(saved.getTitle())
                .primary(saved.isPrimary())
                .sortOrder(saved.getSortOrder())
                .build();
    }

    @Transactional
    public void deleteResponsibility(UUID employeeId, UUID respId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        accessService.requireOrganizationAccountType(ctx.organization(), "Managing employee responsibilities");
        accessService.requireCanManageOrganizationEmployees(ctx);
        Organization org = ctx.organization();
        EmployeeResponsibility resp = responsibilityRepository.findByIdAndOrganizationId(respId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Responsibility not found with id: " + respId));
        if (resp.getEmployee() == null || !Objects.equals(resp.getEmployee().getId(), employeeId)) {
            throw new ResourceNotFoundException("Responsibility does not belong to employee: " + employeeId);
        }
        responsibilityRepository.delete(resp);
    }

    @Transactional
    public EmployeeDto updateEmployeeStatus(UUID employeeId, String newStatus) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        accessService.requireOrganizationAccountType(ctx.organization(), "Managing employees");
        accessService.requireCanManageOrganizationEmployees(ctx);
        Organization org = ctx.organization();
        Employee emp = findEmployeeOrThrow(employeeId, org.getId());

        if (newStatus == null || newStatus.isBlank()) {
            throw new BadRequestException("Status is required");
        }
        String normalized = newStatus.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_EMP_STATUSES.contains(normalized)) {
            throw new BadRequestException("Invalid employee status: " + newStatus);
        }

        if (("SUSPENDED".equals(normalized) || "DEACTIVATED".equals(normalized)) && emp.getUser() != null) {
            var mOpt = membershipRepository.findByOrganizationIdAndUserId(org.getId(), emp.getUser().getId());
            if (mOpt.isPresent() && mOpt.get().getRole() == MembershipRole.OWNER && mOpt.get().getStatus() == MembershipStatus.ACTIVE) {
                long owners = membershipRepository.findByOrganizationIdAndStatusWithUser(org.getId(), MembershipStatus.ACTIVE)
                        .stream().filter(m -> m.getRole() == MembershipRole.OWNER).count();
                if (owners <= 1) {
                    throw new ConflictException("Cannot suspend or deactivate the last active Owner");
                }
            }
            mOpt.ifPresent(m -> {
                m.setStatus(MembershipStatus.SUSPENDED);
                membershipRepository.save(m);
            });
        } else if ("ACTIVE".equals(normalized) && emp.getUser() != null) {
            membershipRepository.findByOrganizationIdAndUserId(org.getId(), emp.getUser().getId())
                    .ifPresent(m -> {
                        m.setStatus(MembershipStatus.ACTIVE);
                        membershipRepository.save(m);
                    });
        }

        String prevStatus = emp.getStatus();
        emp.setStatus(normalized);
        emp = employeeRepository.save(emp);
        auditLogService.record(org, ctx.user(), ctx.role(), "EMPLOYEE_STATUS_CHANGED", "EMPLOYEE", emp.getId(),
                Map.of("status", prevStatus), Map.of("status", normalized), null);
        if (emp.getUser() != null && "ACTIVE".equals(normalized)) {
            notificationService.recordUserNotifications(
                    org,
                    List.of(emp.getUser()),
                    ctx.user(),
                    "UPDATES",
                    "UPDATE",
                    "EMPLOYEES",
                    "Your account status updated to " + normalized,
                    "Employee Status Updated",
                    "Your workspace status changed from " + prevStatus + " to " + normalized + ".",
                    org.getName(),
                    "EMPLOYEE",
                    emp.getId(),
                    "/profile");
        }
        return mapToEmployeeDto(emp);
    }

    @Transactional(readOnly = true)
    public List<WorkspaceRoleDto> getRoles() {
        Organization org = resolveCurrentOrganization();
        List<Employee> orgEmps = employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(org.getId());
        return roleRepository.findByOrganizationIdOrderBySortOrderAsc(org.getId())
                .stream()
                .map(r -> mapToRoleDto(r, orgEmps))
                .toList();
    }

    @Transactional
    public WorkspaceRoleDto createRole(WorkspaceRoleDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        accessService.requireOrganizationAccountType(ctx.organization(), "Creating workspace roles");
        accessService.requireCanManageOrganizationEmployees(ctx);
        Organization org = ctx.organization();
        if (req.getName() == null || req.getName().isBlank()) {
            throw new BadRequestException("Role name is required");
        }
        String name = req.getName().trim();
        if (roleRepository.findByOrganizationIdAndNameIgnoreCase(org.getId(), name).isPresent()) {
            throw new BadRequestException("A role with this name already exists: " + name);
        }

        int count = (int) roleRepository.countByOrganizationId(org.getId());
        WorkspaceRole role = WorkspaceRole.builder()
                .organization(org)
                .name(name)
                .description(req.getDescription() != null && !req.getDescription().isBlank() ? req.getDescription().trim() : "Custom workspace role.")
                .permissionsSummary(req.getPermissionsSummary() != null && !req.getPermissionsSummary().isBlank() ? req.getPermissionsSummary().trim() : "Custom permissions")
                .employeeCount(0)
                .system(false)
                .sortOrder(count + 1)
                .build();

        return mapToRoleDto(roleRepository.save(role));
    }

    @Transactional(readOnly = true)
    public TeamStructureNodeDto getTeamStructure() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        accessService.requireOrganizationAccountType(org, "Team structure");
        List<Employee> visibleEmployees = employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(org.getId())
                .stream()
                .filter(e -> accessService.canViewEmployee(ctx, e))
                .toList();
        return buildTeamStructure(ctx, org, visibleEmployees);
    }

    private EmployeeDetailDto buildEmployeeDetail(AccessContext ctx, Employee emp) {
        EmployeeDto profile = mapToEmployeeDto(ctx, emp);

        List<EmployeeResponsibilityDto> resps = responsibilityRepository
                .findByEmployeeIdOrderBySortOrderAscCreatedAtAsc(emp.getId())
                .stream()
                .map(r -> EmployeeResponsibilityDto.builder()
                        .id(r.getId())
                        .title(r.getTitle())
                        .primary(r.isPrimary())
                        .sortOrder(r.getSortOrder())
                        .build())
                .toList();

        List<EmployeeCollaborationDto> collabs = collaborationRepository
                .findByEmployeeIdOrderBySortOrderAsc(emp.getId())
                .stream()
                .map(c -> EmployeeCollaborationDto.builder()
                        .id(c.getId())
                        .partnerName(c.getPartnerName())
                        .partnerInitials(c.getPartnerInitials())
                        .projectTitle(c.getProjectTitle())
                        .statusLabel(c.getStatusLabel())
                        .cardTheme(c.getCardTheme())
                        .build())
                .toList();

        ResolvedFieldVisibility vis = profilePrivacyService.resolveFieldVisibility(ctx, emp);
        boolean canViewSharedDocs = vis.canViewWorkDetails() || accessService.canViewPrivateEmployeeDetails(ctx, emp);
        List<EmployeeSharedDocumentDto> docs = canViewSharedDocs
                ? sharedDocumentRepository
                        .findByEmployeeIdOrderBySortOrderAsc(emp.getId())
                        .stream()
                        .map(d -> EmployeeSharedDocumentDto.builder()
                                .id(d.getId())
                                .documentTitle(d.getDocumentTitle())
                                .maintainedByLabel(d.getMaintainedByLabel())
                                .documentUrl(d.getDocumentUrl())
                                .cardTheme(d.getCardTheme())
                                .build())
                        .toList()
                : Collections.emptyList();

        List<EmployeeTaskSummaryDto> tasks = resolveEmployeeTasks(ctx, emp);
        OrganizationPlacementResponseDto placement = employeePlacementService.buildOrganizationPlacement(ctx, emp);
        EmployeePlacementDto.EmployeeReportingHierarchyDto hierarchy = employeePlacementService.buildReportingHierarchy(ctx, emp);

        return EmployeeDetailDto.builder()
                .profile(profile)
                .organizationPlacement(placement)
                .reportingHierarchy(hierarchy)
                .responsibilities(resps)
                .workInMotion(tasks)
                .workingTogether(collabs)
                .sharedKnowledge(docs)
                .build();
    }

    private List<EmployeeTaskSummaryDto> resolveEmployeeTasks(AccessContext ctx, Employee emp) {
        if (emp.getUser() == null) {
            return Collections.emptyList();
        }
        boolean isSelf = ctx.employee() != null && Objects.equals(ctx.employee().getId(), emp.getId());
        boolean isPrivilegedOrLeader = isSelf
                || accessService.canViewPrivateEmployeeDetails(ctx, emp)
                || (ctx.role() == MembershipRole.MANAGER && accessService.isEmployeeInManagerScope(ctx, emp))
                || (emp.getDepartment() != null && accessService.isDepartmentLeader(ctx, emp.getDepartment()))
                || accessService.isAnyTeamLead(ctx);
        if (!isPrivilegedOrLeader) {
            return Collections.emptyList();
        }
        List<Task> assignedTasks = taskRepository.findByOrganizationIdAndAssigneeId(
                emp.getOrganization().getId(), emp.getUser().getId(), PageRequest.of(0, 10));
        return assignedTasks.stream()
                .filter(t -> accessService.canViewTask(ctx, t))
                .map(this::mapToTaskSummaryDto)
                .toList();
    }

    private EmployeeTaskSummaryDto mapToTaskSummaryDto(Task t) {
        TaskStatus status = t.getStatus();
        String statusName = status != null ? status.name() : "IN_PROGRESS";
        String statusLabel = statusName.replace('_', ' ');
        String statusTheme = resolveTaskStatusTheme(status);
        String projectName = t.getProject() != null ? t.getProject().getName() : "General Workspace";

        return EmployeeTaskSummaryDto.builder()
                .id(t.getId())
                .title(t.getTitle())
                .projectName(projectName)
                .status(statusName)
                .statusLabel(statusLabel)
                .statusTheme(statusTheme)
                .completed(status == TaskStatus.COMPLETED)
                .build();
    }

    private String resolveTaskStatusTheme(TaskStatus status) {
        if (status == TaskStatus.COMPLETED) {
            return "green";
        }
        if (status == TaskStatus.IN_REVIEW) {
            return THEME_PEACH;
        }
        return "blue";
    }

    private EmployeeDto mapToEmployeeDto(Employee e) {
        return mapToEmployeeDto(null, e);
    }

    private EmployeeDto mapToEmployeeDto(AccessContext ctx, Employee e) {
        OrgLookup lookup = employeePlacementService.buildOrgLookup(e.getOrganization());
        return mapToEmployeeDto(ctx, e, lookup);
    }

    private EmployeeDto mapToEmployeeDto(AccessContext ctx, Employee e, OrgLookup placementLookup) {
        ResolvedFieldVisibility vis = ctx != null ? profilePrivacyService.resolveFieldVisibility(ctx, e) : null;
        boolean canViewPrivate = ctx == null || accessService.canViewPrivateEmployeeDetails(ctx, e);
        boolean canViewWorkContact = vis != null ? vis.canViewWorkDetails() : true;
        boolean canViewEmail = vis != null ? vis.canViewEmail() : true;
        boolean canViewPhone = vis != null ? vis.canViewPhone() : canViewPrivate;
        boolean canViewBio = vis != null ? vis.canViewBio() : true;
        boolean canViewDob = vis != null ? vis.canViewDateOfBirth() : true;
        boolean canViewAddress = vis != null ? vis.canViewAddress() : true;
        boolean canViewEmergency = vis != null ? vis.canViewEmergencyContact() : true;

        int rCount = (int) responsibilityRepository.countByEmployeeId(e.getId());
        OrganizationPlacementResponseDto placement = employeePlacementService.toPlacementDto(ctx, e, placementLookup);
        String orgRole = e.getUser() != null
                ? membershipRepository.findByOrganizationIdAndUserId(e.getOrganization().getId(), e.getUser().getId())
                        .map(m -> m.getRole().name())
                        .orElse(null)
                : null;
        OperationalRoleInfo opRole = accessService.resolveOperationalRoleForEmployee(e.getOrganization(), e);
        List<String> teamNames = placement.getTeams() != null
                ? placement.getTeams().stream().map(EmployeePlacementDto.TeamPlacementItemDto::getTeamName).toList()
                : Collections.emptyList();

        LocalDate dob = (canViewDob && e.getUser() != null)
                ? userProfileRepository.findByUserId(e.getUser().getId()).map(up -> up.getDateOfBirth()).orElse(null)
                : null;
        String addressSummary = (canViewAddress && e.getUser() != null)
                ? userAddressRepository.findByUserId(e.getUser().getId())
                        .map(a -> String.join(", ", Arrays.stream(new String[]{
                                a.getStreetAddress(), a.getCity(), a.getState(), a.getCountry()
                        }).filter(s -> s != null && !s.isBlank()).toList()))
                        .filter(s -> !s.isBlank())
                        .orElse(null)
                : null;
        String emergencySummary = (canViewEmergency && e.getUser() != null)
                ? emergencyContactRepository.findByUserId(e.getUser().getId())
                        .map(ec -> ec.getContactName()
                                + (ec.getRelationship() != null ? " (" + ec.getRelationship() + ")" : "")
                                + (ec.getPhoneNumber() != null ? " · " + ec.getPhoneNumber() : ""))
                        .orElse(null)
                : null;

        return EmployeeDto.builder()
                .id(e.getId())
                .userId(e.getUser() != null ? e.getUser().getId() : null)
                .employeeIdNumber(canViewPrivate ? e.getEmployeeIdNumber() : null)
                .fullName(e.getFullName())
                .firstName(e.getFirstName())
                .lastName(e.getLastName())
                .avatarUrl(e.getAvatarUrl())
                .initials(e.getInitials())
                .email(canViewEmail ? e.getEmail() : null)
                .phone(canViewPhone ? e.getPhone() : null)
                .jobTitle(e.getJobTitle())
                .departmentId(e.getDepartment() != null ? e.getDepartment().getId() : null)
                .departmentName(e.getDepartmentName())
                .organizationRole(canViewWorkContact ? orgRole : null)
                .operationalRole(opRole.code())
                .operationalRoleLabel(opRole.label())
                .accessLevel(placement.getAccessLevel())
                .accessLevelLabel(placement.getAccessLevelLabel())
                .accessRoleCode(placement.getAccessRoleCode())
                .accessRoleName(placement.getAccessRoleName())
                .roleType(placement.getRoleType())
                .primaryTeamId(placement.getPrimaryTeamId())
                .primaryTeamName(placement.getPrimaryTeamName())
                .teamNames(teamNames)
                .teams(placement.getTeams())
                .teamLeadEmployeeId(placement.getTeamLeadEmployeeId())
                .teamLeadName(placement.getTeamLeadName())
                .departmentHeadEmployeeId(placement.getDepartmentHeadEmployeeId())
                .departmentHeadName(placement.getDepartmentHeadName())
                .organizationOwnerEmployeeId(placement.getOrganizationOwnerEmployeeId())
                .organizationOwnerName(placement.getOrganizationOwnerName())
                .companyName(e.getCompanyName())
                .shortBio(canViewBio ? e.getShortBio() : null)
                .detailedBio(canViewBio ? e.getDetailedBio() : null)
                .cardTheme(e.getCardTheme())
                .roleTitle(e.getRoleTitle())
                .employmentType(canViewWorkContact ? e.getEmploymentType() : null)
                .workLocation(canViewWorkContact ? e.getWorkLocation() : null)
                .joiningDate(canViewPrivate ? e.getJoiningDate() : null)
                .dateOfBirth(dob)
                .addressSummary(addressSummary)
                .emergencyContactSummary(emergencySummary)
                .reportingManagerId(canViewWorkContact ? placement.getReportingManagerEmployeeId() : null)
                .reportingManagerName(canViewWorkContact ? placement.getReportingManagerName() : null)
                .reportingManagerRoleName(canViewWorkContact ? placement.getReportingManagerRoleName() : null)
                .unassigned(placement.isUnassigned())
                .status(e.getStatus())
                .responsibilitiesCount(rCount)
                .build();
    }

    private WorkspaceRoleDto mapToRoleDto(WorkspaceRole r) {
        return mapToRoleDto(r, Collections.emptyList());
    }

    private WorkspaceRoleDto mapToRoleDto(WorkspaceRole r, List<Employee> orgEmployees) {
        int dynamicCount = r.getEmployeeCount();
        if (orgEmployees != null && !orgEmployees.isEmpty() && r.getName() != null) {
            String roleNameLower = r.getName().trim().toLowerCase(Locale.ROOT);
            dynamicCount = (int) orgEmployees.stream()
                    .filter(e -> e.getRoleTitle() != null && e.getRoleTitle().trim().toLowerCase(Locale.ROOT).equals(roleNameLower))
                    .count();
        }
        return WorkspaceRoleDto.builder()
                .id(r.getId())
                .name(r.getName())
                .description(r.getDescription())
                .permissionsSummary(r.getPermissionsSummary())
                .employeeCount(dynamicCount)
                .system(r.isSystem())
                .sortOrder(r.getSortOrder())
                .build();
    }

    private TeamStructureNodeDto buildTeamStructure(AccessContext ctx, Organization org, List<Employee> allEmployees) {
        List<Department> departments = departmentRepository.findByOrganizationIdOrderBySortOrderAsc(org.getId())
                .stream()
                .filter(d -> accessService.canViewDepartment(ctx, d))
                .toList();

        List<TeamStructureNodeDto> deptNodes = new ArrayList<>();
        for (Department d : departments) {
            List<Employee> deptEmps = allEmployees.stream()
                    .filter(e -> (e.getDepartment() != null && Objects.equals(e.getDepartment().getId(), d.getId()))
                            || (e.getDepartment() == null && d.getName().equalsIgnoreCase(e.getDepartmentName())))
                    .toList();

            List<TeamStructureNodeDto> empNodes = deptEmps.stream()
                    .map(e -> TeamStructureNodeDto.builder()
                            .nodeType("EMPLOYEE")
                            .id(e.getId())
                            .name(e.getFullName())
                            .title(e.getJobTitle())
                            .initials(e.getInitials())
                            .theme(e.getCardTheme())
                            .count((int) responsibilityRepository.countByEmployeeId(e.getId()))
                            .children(Collections.emptyList())
                            .build())
                    .toList();

            deptNodes.add(TeamStructureNodeDto.builder()
                    .nodeType("DEPARTMENT")
                    .id(d.getId())
                    .name(d.getName())
                    .title(d.getSubtitle())
                    .theme(THEME_PEACH)
                    .count(deptEmps.size())
                    .children(empNodes)
                    .build());
        }

        return TeamStructureNodeDto.builder()
                .nodeType("COMPANY")
                .id(org.getId())
                .name(org.getName())
                .title("Executive Leadership")
                .theme("lavender")
                .count(allEmployees.size())
                .children(deptNodes)
                .build();
    }

    @Transactional(readOnly = true)
    public List<EmployeeMentionSearchDto> searchEmployeesForMention(String query) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);

        List<Employee> employees = needle.isBlank()
                ? employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(org.getId())
                : employeeRepository.searchEmployees(org.getId(), needle);

        Set<UUID> activeUserIds = new HashSet<>();
        membershipRepository.findByOrganizationIdAndStatusWithUser(org.getId(), MembershipStatus.ACTIVE)
                .forEach(m -> {
                    if (m.getUser() != null && m.getUser().getStatus() == com.brick.user.entity.UserStatus.ACTIVE) {
                        activeUserIds.add(m.getUser().getId());
                    }
                });

        List<EmployeeMentionSearchDto> results = new ArrayList<>();
        for (Employee emp : employees) {
            if (emp.getUser() == null || !activeUserIds.contains(emp.getUser().getId())) {
                continue;
            }
            if (!accessService.canViewEmployee(ctx, emp)) {
                continue;
            }
            String status = emp.getStatus() != null ? emp.getStatus().toUpperCase(Locale.ROOT) : "ACTIVE";
            if ("SUSPENDED".equals(status) || "DEACTIVATED".equals(status)) {
                continue;
            }
            results.add(EmployeeMentionSearchDto.builder()
                    .userId(emp.getUser().getId())
                    .employeeId(emp.getId())
                    .fullName(emp.getFullName())
                    .initials(emp.getInitials() != null ? emp.getInitials() : computeInitials(emp.getFullName()))
                    .avatarUrl(emp.getAvatarUrl())
                    .jobTitle(emp.getJobTitle())
                    .departmentName(emp.getDepartmentName())
                    .email(emp.getEmail())
                    .active(true)
                    .build());
            if (results.size() >= 25) {
                break;
            }
        }
        return results;
    }

    private String computeInitials(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "EM";
        }
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase(Locale.ROOT);
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase(Locale.ROOT);
    }

    private Employee findEmployeeOrThrow(UUID employeeId, UUID orgId) {
        return employeeRepository.findByIdAndOrganizationId(employeeId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException(ERR_EMPLOYEE_NOT_FOUND + employeeId));
    }

    private Organization resolveCurrentOrganization() {
        return accessService.requireAuthenticatedContext().organization();
    }
}
