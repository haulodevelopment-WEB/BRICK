package com.brick.settings.service;

import com.brick.activity.entity.AuditLog;
import com.brick.activity.repository.AuditLogRepository;
import com.brick.activity.service.AuditLogService;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ConflictException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.department.entity.DepartmentMember;
import com.brick.department.repository.DepartmentHeadAssignmentRepository;
import com.brick.department.repository.DepartmentMemberRepository;
import com.brick.department.repository.EmployeeTransferRepository;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectMember;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectMemberRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.HierarchyRoleTemplateCatalog;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.security.entity.OrgRole;
import com.brick.security.entity.OrgRolePermission;
import com.brick.security.repository.OrgRolePermissionRepository;
import com.brick.security.repository.OrgRoleRepository;
import com.brick.security.service.RoleManagementService;
import com.brick.settings.dto.*;
import com.brick.settings.entity.*;
import com.brick.settings.repository.*;
import com.brick.team.entity.Team;
import com.brick.team.repository.TeamLeadAssignmentRepository;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;

import java.time.Instant;
import com.brick.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SettingsService {

    private final WorkspaceSettingRepository settingRepository;
    private final WorkspaceIntegrationRepository integrationRepository;
    private final WorkspaceSecurityPolicyRepository securityPolicyRepository;
    private final WorkspaceRolePermissionRepository rolePermissionRepository;
    private final RolePermissionRepository hierarchyRolePermissionRepository;
    private final ManagerScopeAssignmentRepository managerScopeAssignmentRepository;
    private final UserPermissionOverrideRepository userPermissionOverrideRepository;
    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final DepartmentMemberRepository departmentMemberRepository;
    private final DepartmentHeadAssignmentRepository departmentHeadAssignmentRepository;
    private final EmployeeTransferRepository employeeTransferRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final TeamLeadAssignmentRepository teamLeadAssignmentRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final OrganizationMembershipRepository organizationMembershipRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final AuditLogRepository auditLogRepository;
    private final AuditLogService auditLogService;
    private final PasswordEncoder passwordEncoder;
    private final OrganizationAccessService accessService;
    private final RoleManagementService roleManagementService;
    private final OrgRoleRepository orgRoleRepository;
    private final OrgRolePermissionRepository orgRolePermissionRepository;

    @Transactional
    public SettingsPageDataDto getSettingsData() {
        AccessContext ctx = requireAdminContext();
        Organization org = ctx.organization();
        ensureSeedSettings(org);

        WorkspaceSetting setting = settingRepository.findByOrganizationId(org.getId())
                .orElseGet(() -> WorkspaceSetting.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .workspaceName(org.getName() != null && !org.getName().isBlank() ? org.getName() : "Workspace")
                        .workspaceType("Organisation workspace")
                        .workspaceUrl(buildWorkspaceUrl(org.getName()))
                        .logoInitials(buildLogoInitials(org.getName()))
                        .timezone("Asia/Kolkata (GMT+5:30)")
                        .language("English")
                        .weekStartsOn("Monday")
                        .build());

        WorkspaceSettingDto orgDto = WorkspaceSettingDto.builder()
                .id(setting.getId().toString())
                .name(setting.getWorkspaceName())
                .type(setting.getWorkspaceType())
                .url(setting.getWorkspaceUrl())
                .logoInitials(setting.getLogoInitials())
                .timezone(setting.getTimezone())
                .language(setting.getLanguage())
                .weekStartsOn(setting.getWeekStartsOn())
                .build();

        // 1. Members List
        List<Employee> employees = employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(org.getId());
        List<MemberSettingDto> memberDtos = employees.stream().map(e -> {
            String roleName = "Member";
            String r = e.getRoleTitle();
            if (r != null) {
                if ("Owner".equalsIgnoreCase(r) || "Administrator".equalsIgnoreCase(r) || "Admin".equalsIgnoreCase(r) || "Organisation Admin".equalsIgnoreCase(r)) {
                    roleName = "Organisation Admin";
                } else if ("Team Lead".equalsIgnoreCase(r) || "Manager".equalsIgnoreCase(r) || "Team Admin".equalsIgnoreCase(r)) {
                    roleName = "Team Admin";
                } else if ("Guest".equalsIgnoreCase(r)) {
                    roleName = "Guest";
                }
            }

            return MemberSettingDto.builder()
                    .id(e.getId().toString())
                    .fullName(e.getFullName())
                    .email(e.getEmail())
                    .jobTitle(e.getJobTitle() != null ? e.getJobTitle() : "Product Designer")
                    .role(roleName)
                    .initials(e.getInitials() != null ? e.getInitials() : "AC")
                    .theme(e.getCardTheme() != null ? e.getCardTheme() : "pk")
                    .isOwner(roleName.contains("Admin"))
                    .build();
        }).collect(Collectors.toList());

        // 2. Roles List (Admin, Team Admin, Member, Guest)
        List<RolePermissionDto> roleDtos = buildRolePermissions(org);

        // 3. Integrations List (Google Calendar, Microsoft 365, Figma)
        List<WorkspaceIntegration> integrations = new ArrayList<>(integrationRepository.findByOrganizationIdOrderByCodeAsc(org.getId()));
        List<String> displayOrder = List.of("google", "microsoft", "figma");
        integrations.sort(Comparator.comparingInt(i -> {
            int idx = displayOrder.indexOf(i.getCode().toLowerCase());
            return idx >= 0 ? idx : 99;
        }));
        List<IntegrationSettingDto> integrationDtos = integrations.stream().map(i -> IntegrationSettingDto.builder()
                .id(i.getId().toString())
                .code(i.getCode())
                .name(i.getName())
                .description(i.getDescription())
                .iconLetter(i.getIconLetter())
                .connected(i.isConnected())
                .statusText(i.isConnected() ? "Connected" : "Available")
                .build()).collect(Collectors.toList());

        // 4. Security Policies
        List<WorkspaceSecurityPolicy> policies = securityPolicyRepository.findByOrganizationId(org.getId());
        List<SecurityPolicyDto> policyDtos = policies.stream().map(p -> SecurityPolicyDto.builder()
                .id(p.getId().toString())
                .policyKey(p.getPolicyKey())
                .title(p.getTitle())
                .description(p.getDescription())
                .enabled(p.isEnabled())
                .configJson(p.getConfigJson())
                .build()).collect(Collectors.toList());

        return SettingsPageDataDto.builder()
                .organization(orgDto)
                .members(memberDtos)
                .roles(roleDtos)
                .integrations(integrationDtos)
                .securityPolicies(policyDtos)
                .build();
    }

    @Transactional
    public WorkspaceSettingDto updateOrganization(UpdateOrganizationRequestDto request) {
        AccessContext ctx = requireAdminContext();
        Organization org = ctx.organization();
        ensureSeedSettings(org);

        WorkspaceSetting setting = settingRepository.findByOrganizationId(org.getId())
                .orElseThrow(() -> new BadRequestException("Workspace settings not found"));

        if (request.getName() != null && !request.getName().isBlank()) {
            setting.setWorkspaceName(request.getName().trim());
            org.setName(request.getName().trim());
            organizationRepository.save(org);
        }
        if (request.getType() != null && !request.getType().isBlank()) {
            setting.setWorkspaceType(request.getType().trim());
        }
        if (request.getUrl() != null && !request.getUrl().isBlank()) {
            setting.setWorkspaceUrl(request.getUrl().trim());
        }
        if (request.getLogoInitials() != null && !request.getLogoInitials().isBlank()) {
            setting.setLogoInitials(request.getLogoInitials().trim());
        }
        if (request.getTimezone() != null && !request.getTimezone().isBlank()) {
            setting.setTimezone(request.getTimezone().trim());
        }
        if (request.getLanguage() != null && !request.getLanguage().isBlank()) {
            setting.setLanguage(request.getLanguage().trim());
        }
        if (request.getWeekStartsOn() != null && !request.getWeekStartsOn().isBlank()) {
            setting.setWeekStartsOn(request.getWeekStartsOn().trim());
        }

        WorkspaceSetting saved = settingRepository.save(setting);
        return WorkspaceSettingDto.builder()
                .id(saved.getId().toString())
                .name(saved.getWorkspaceName())
                .type(saved.getWorkspaceType())
                .url(saved.getWorkspaceUrl())
                .logoInitials(saved.getLogoInitials())
                .timezone(saved.getTimezone())
                .language(saved.getLanguage())
                .weekStartsOn(saved.getWeekStartsOn())
                .build();
    }

    @Transactional
    public MemberSettingDto inviteMember(InviteMemberRequestDto request) {
        AccessContext ctx = requireAdminContext();
        if (request.getFullName() == null || request.getFullName().isBlank()) {
            throw new BadRequestException("Full name is required");
        }
        if (request.getEmail() == null || request.getEmail().isBlank()) {
            throw new BadRequestException("Email is required");
        }

        Organization org = ctx.organization();
        String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
        if (employeeRepository.findByOrganizationIdAndEmailIgnoreCase(org.getId(), normalizedEmail).isPresent()) {
            throw new ConflictException("An employee with email '" + normalizedEmail + "' already exists in this organization");
        }

        String initials = Arrays.stream(request.getFullName().trim().split("\\s+"))
                .map(n -> !n.isEmpty() ? n.substring(0, 1) : "")
                .collect(Collectors.joining())
                .toUpperCase(Locale.ROOT);
        if (initials.length() > 2) initials = initials.substring(0, 2);

        String deptName = request.getDepartment() != null && !request.getDepartment().isBlank()
                ? request.getDepartment().trim() : "General";
        Department dept = departmentRepository.findByOrganizationIdAndNameIgnoreCase(org.getId(), deptName)
                .orElseGet(() -> departmentRepository.save(Department.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .name(deptName)
                        .subtitle("")
                        .sortOrder(1)
                        .build()));
        if (!"ACTIVE".equalsIgnoreCase(dept.getStatus())) {
            throw new BadRequestException("Cannot invite member into an archived department");
        }

        String requestedRole = request.getRole() != null ? request.getRole().trim() : "Member";

        Employee emp = Employee.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .department(dept)
                .departmentName(dept.getName())
                .companyName(org.getName())
                .fullName(request.getFullName().trim())
                .initials(initials)
                .email(normalizedEmail)
                .jobTitle("Product Contributor")
                .cardTheme("peach")
                .roleTitle(requestedRole)
                .shortBio("New team member in " + dept.getName())
                .detailedBio("Contributing to " + dept.getName() + " workflows and product execution.")
                .employmentType("Full-time")
                .workLocation("Remote")
                .joiningDate(LocalDate.now())
                .status("ACTIVE")
                .sortOrder(10)
                .build();

        Employee saved = employeeRepository.save(emp);
        departmentMemberRepository.save(DepartmentMember.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .department(dept)
                .employee(saved)
                .departmentRole("Member")
                .membershipStatus("ACTIVE")
                .primary(true)
                .build());

        return MemberSettingDto.builder()
                .id(saved.getId().toString())
                .fullName(saved.getFullName())
                .email(saved.getEmail())
                .jobTitle(saved.getJobTitle())
                .role(saved.getRoleTitle())
                .initials(saved.getInitials())
                .theme(saved.getCardTheme())
                .isOwner(false)
                .build();
    }

    @Transactional
    public MemberSettingDto updateMemberRole(String memberIdStr, UpdateMemberRoleRequestDto request) {
        AccessContext ctx = requirePermissionsEditContext();
        UUID memberId;
        try { memberId = UUID.fromString(memberIdStr); } catch (Exception e) {
            throw new BadRequestException("Invalid member UUID: " + memberIdStr);
        }
        Organization org = ctx.organization();
        Employee emp = employeeRepository.findByIdAndOrganizationId(memberId, org.getId())
                .orElseThrow(() -> new BadRequestException("Member not found: " + memberId));

        boolean isOwner = false;
        if (request.getRole() != null && !request.getRole().isBlank()) {
            String trimmedRole = request.getRole().trim();
            MembershipRole mappedMembershipRole = mapLabelToMembershipRole(trimmedRole);
            if (mappedMembershipRole == MembershipRole.OWNER && ctx.role() != MembershipRole.OWNER) {
                throw new ForbiddenException("Only organization Owners can assign Owner role");
            }
            if (mappedMembershipRole == MembershipRole.ADMIN && ctx.role() == MembershipRole.ADMIN
                    && !accessService.canManagePermissions(ctx)) {
                throw new ForbiddenException("Insufficient authority to assign Administrator role");
            }
            String previousRoleLabel = emp.getRoleTitle();
            if (emp.getUser() != null) {
                OrganizationMembership membership = organizationMembershipRepository
                        .findByOrganizationIdAndUserId(org.getId(), emp.getUser().getId())
                        .orElse(null);
                if (membership != null) {
                    if (membership.getRole() == MembershipRole.OWNER && ctx.role() != MembershipRole.OWNER) {
                        throw new ForbiddenException("Admins cannot modify or demote an Organization Owner");
                    }
                    if (membership.getRole() == MembershipRole.OWNER
                            && mappedMembershipRole != MembershipRole.OWNER
                            && membership.getStatus() == MembershipStatus.ACTIVE) {
                        long activeOwners = organizationMembershipRepository
                                .findByOrganizationIdAndStatusWithUser(org.getId(), MembershipStatus.ACTIVE).stream()
                                .filter(m -> m.getRole() == MembershipRole.OWNER)
                                .count();
                        if (activeOwners <= 1) {
                            throw new ConflictException("Cannot demote the last active Owner of the organization");
                        }
                    }
                    previousRoleLabel = membership.getRole().name();
                    membership.setRole(mappedMembershipRole);
                    organizationMembershipRepository.save(membership);
                    isOwner = mappedMembershipRole == MembershipRole.OWNER || mappedMembershipRole == MembershipRole.ADMIN;
                }
            } else {
                isOwner = mappedMembershipRole == MembershipRole.OWNER || mappedMembershipRole == MembershipRole.ADMIN;
            }
            emp.setRoleTitle(trimmedRole);
            employeeRepository.save(emp);
            auditLogService.record(org, ctx.user(), ctx.role(), "MEMBER_ROLE_CHANGED", "EMPLOYEE", emp.getId(),
                    Map.of("role", previousRoleLabel != null ? previousRoleLabel : "MEMBER"),
                    Map.of("role", mappedMembershipRole.name(), "roleTitle", trimmedRole, "employeeName", emp.getFullName()),
                    "Updated via organization roles management");
        }

        return MemberSettingDto.builder()
                .id(emp.getId().toString())
                .fullName(emp.getFullName())
                .email(emp.getEmail())
                .jobTitle(emp.getJobTitle())
                .role(emp.getRoleTitle() != null ? emp.getRoleTitle() : "Member")
                .initials(emp.getInitials())
                .theme(emp.getCardTheme())
                .isOwner(isOwner)
                .build();
    }

    @Transactional
    public void removeMember(String memberIdStr) {
        AccessContext ctx = requireAdminContext();
        UUID memberId;
        try { memberId = UUID.fromString(memberIdStr); } catch (Exception e) {
            throw new BadRequestException("Invalid member UUID: " + memberIdStr);
        }
        Organization org = ctx.organization();
        Employee emp = employeeRepository.findByIdAndOrganizationId(memberId, org.getId())
                .orElseThrow(() -> new BadRequestException("Member not found: " + memberId));

        OrganizationMembership linkedMembership = null;
        if (emp.getUser() != null) {
            var membershipOpt = organizationMembershipRepository.findByOrganizationIdAndUserId(org.getId(), emp.getUser().getId());
            if (membershipOpt.isPresent()) {
                linkedMembership = membershipOpt.get();
                if (linkedMembership.getRole() == MembershipRole.OWNER && ctx.role() != MembershipRole.OWNER) {
                    throw new ForbiddenException("Admins cannot remove an Organization Owner");
                }
                if (linkedMembership.getRole() == MembershipRole.OWNER
                        && linkedMembership.getStatus() == MembershipStatus.ACTIVE) {
                    long activeOwners = organizationMembershipRepository.findByOrganizationIdAndStatusWithUser(
                                    org.getId(), MembershipStatus.ACTIVE).stream()
                            .filter(m -> m.getRole() == MembershipRole.OWNER)
                            .count();
                    if (activeOwners <= 1) {
                        throw new ConflictException("Cannot remove the last active Owner of the organization");
                    }
                }
            }
        }

        boolean isActiveTeamLead = !teamLeadAssignmentRepository
                .findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(org.getId(), emp.getId()).isEmpty()
                || teamRepository.existsByOrganizationIdAndTeamLeadId(org.getId(), emp.getId());
        if (isActiveTeamLead) {
            throw new ConflictException("Reassign active Team Lead roles before removing this member");
        }

        boolean isActiveDeptHead = !departmentHeadAssignmentRepository
                .findActiveByOrganizationIdAndEmployeeId(org.getId(), emp.getId()).isEmpty()
                || departmentRepository.existsByOrganizationIdAndHeadEmployeeId(org.getId(), emp.getId());
        if (isActiveDeptHead) {
            throw new ConflictException("Reassign active Department Head roles before removing this member");
        }

        departmentRepository.clearAssistantHeadByEmployeeId(org.getId(), emp.getId());
        departmentRepository.clearReportingManagerByEmployeeId(org.getId(), emp.getId());
        teamRepository.clearAssistantLeadByEmployeeId(org.getId(), emp.getId());
        teamRepository.clearReportingManagerByEmployeeId(org.getId(), emp.getId());
        departmentHeadAssignmentRepository.deleteByOrganizationIdAndEmployeeId(org.getId(), emp.getId());
        departmentMemberRepository.deleteByOrganizationIdAndEmployeeId(org.getId(), emp.getId());
        employeeTransferRepository.deleteByOrganizationIdAndEmployeeId(org.getId(), emp.getId());
        teamLeadAssignmentRepository.deleteByOrganizationIdAndLeadEmployeeId(org.getId(), emp.getId());
        teamMemberRepository.deleteByOrganizationIdAndEmployeeId(org.getId(), emp.getId());

        employeeRepository.delete(emp);
        if (linkedMembership != null) {
            linkedMembership.setStatus(MembershipStatus.SUSPENDED);
            organizationMembershipRepository.save(linkedMembership);
        }
    }

    @Transactional
    public IntegrationSettingDto toggleIntegration(String code) {
        AccessContext ctx = requireAdminContext();
        Organization org = ctx.organization();
        ensureSeedSettings(org);

        WorkspaceIntegration integration = integrationRepository.findByOrganizationIdAndCode(org.getId(), code.toLowerCase())
                .orElseThrow(() -> new BadRequestException("Integration not found: " + code));

        integration.setConnected(!integration.isConnected());
        WorkspaceIntegration saved = integrationRepository.save(integration);

        return IntegrationSettingDto.builder()
                .id(saved.getId().toString())
                .code(saved.getCode())
                .name(saved.getName())
                .description(saved.getDescription())
                .iconLetter(saved.getIconLetter())
                .connected(saved.isConnected())
                .statusText(saved.isConnected() ? "Connected" : "Available")
                .build();
    }

    @Transactional
    public SecurityPolicyDto toggleSecurityPolicy(String policyKey) {
        AccessContext ctx = requireAdminContext();
        Organization org = ctx.organization();
        ensureSeedSettings(org);

        WorkspaceSecurityPolicy policy = securityPolicyRepository.findByOrganizationIdAndPolicyKey(org.getId(), policyKey.toLowerCase())
                .orElseThrow(() -> new BadRequestException("Security policy not found: " + policyKey));

        policy.setEnabled(!policy.isEnabled());
        WorkspaceSecurityPolicy saved = securityPolicyRepository.save(policy);

        return SecurityPolicyDto.builder()
                .id(saved.getId().toString())
                .policyKey(saved.getPolicyKey())
                .title(saved.getTitle())
                .description(saved.getDescription())
                .enabled(saved.isEnabled())
                .configJson(saved.getConfigJson())
                .build();
    }

    // ── Helper: Query 4 Roles with detailed module permissions from DB ──
    private List<RolePermissionDto> buildRolePermissions(Organization org) {
        List<WorkspaceRolePermission> perms = rolePermissionRepository
                .findByOrganizationIdOrderBySortOrderAscRoleCodeAscModuleNameAsc(org.getId());

        // Group by roleCode preserving insertion/sort order
        Map<String, List<WorkspaceRolePermission>> grouped = new LinkedHashMap<>();
        for (WorkspaceRolePermission p : perms) {
            grouped.computeIfAbsent(p.getRoleCode(), k -> new ArrayList<>()).add(p);
        }

        List<OrganizationMembership> activeMemberships = organizationMembershipRepository
                .findByOrganizationIdAndStatusWithUser(org.getId(), MembershipStatus.ACTIVE);

        List<RolePermissionDto> roleDtos = new ArrayList<>();
        for (Map.Entry<String, List<WorkspaceRolePermission>> entry : grouped.entrySet()) {
            String roleCode = entry.getKey();
            List<WorkspaceRolePermission> rolePerms = entry.getValue();
            if (rolePerms.isEmpty()) continue;

            WorkspaceRolePermission first = rolePerms.get(0);

            int count = (int) activeMemberships.stream().filter(m -> switch (roleCode) {
                case "role-admin" -> m.getRole() == MembershipRole.OWNER || m.getRole() == MembershipRole.ADMIN;
                case "role-team-admin" -> m.getRole() == MembershipRole.MANAGER;
                case "role-guest" -> false;
                default -> m.getRole() == MembershipRole.MEMBER;
            }).count();

            Map<String, Map<String, Boolean>> moduleMap = new LinkedHashMap<>();
            for (WorkspaceRolePermission p : rolePerms) {
                moduleMap.put(p.getModuleName(), Map.of(
                        "view", p.isCanView(),
                        "create", p.isCanCreate(),
                        "edit", p.isCanEdit(),
                        "delete", p.isCanDelete()
                ));
            }

            roleDtos.add(RolePermissionDto.builder()
                    .id(roleCode)
                    .name(first.getRoleName())
                    .description(first.getRoleDescription())
                    .icon(first.getRoleIcon())
                    .memberCount(count)
                    .modulePermissions(moduleMap)
                    .build());
        }

        return roleDtos;
    }

    @Transactional
    public RolePermissionDto updateRolePermissions(String roleCode, UpdateRolePermissionsRequestDto request) {
        AccessContext ctx = requirePermissionsEditContext();
        Organization org = ctx.organization();
        ensureSeedSettings(org);
        if (ctx.role() == MembershipRole.ADMIN && "role-admin".equalsIgnoreCase(roleCode)) {
            throw new ForbiddenException("Organization Admins cannot modify Admin-tier or higher permissions");
        }

        List<WorkspaceRolePermission> perms = rolePermissionRepository.findByOrganizationIdAndRoleCode(org.getId(), roleCode);
        if (perms.isEmpty()) {
            throw new BadRequestException("Role not found: " + roleCode);
        }

        if (request.getDescription() != null && !request.getDescription().isBlank()) {
            for (WorkspaceRolePermission p : perms) {
                p.setRoleDescription(request.getDescription().trim());
            }
        }

        if (request.getModulePermissions() != null) {
            for (WorkspaceRolePermission p : perms) {
                Map<String, Boolean> actions = request.getModulePermissions().get(p.getModuleName());
                if (actions != null) {
                    if (actions.containsKey("view")) p.setCanView(Boolean.TRUE.equals(actions.get("view")));
                    if (actions.containsKey("create")) p.setCanCreate(Boolean.TRUE.equals(actions.get("create")));
                    if (actions.containsKey("edit")) p.setCanEdit(Boolean.TRUE.equals(actions.get("edit")));
                    if (actions.containsKey("delete")) p.setCanDelete(Boolean.TRUE.equals(actions.get("delete")));
                }
            }
        }

        rolePermissionRepository.saveAll(perms);

        String mirrorHierarchyCode = switch (roleCode.toLowerCase(Locale.ROOT)) {
            case "role-admin" -> HierarchyRoleTemplateCatalog.ROLE_ADMIN;
            case "role-team-admin" -> HierarchyRoleTemplateCatalog.ROLE_MANAGER;
            case "role-member" -> HierarchyRoleTemplateCatalog.ROLE_MEMBER;
            default -> null;
        };
        if (mirrorHierarchyCode != null && request.getModulePermissions() != null) {
            syncLegacyIntoHierarchyMatrix(org, mirrorHierarchyCode, request.getModulePermissions());
            syncModulePermissionsToV38(org, mirrorHierarchyCode, request.getModulePermissions());
        }
        auditLogService.record(org, ctx.user(), ctx.role(), "ROLE_PERMISSIONS_UPDATED", "ROLE", null,
                null, Map.of("roleCode", roleCode, "modules", request.getModulePermissions() != null ? request.getModulePermissions().keySet() : List.of()),
                "Legacy role matrix updated");

        List<RolePermissionDto> allRoles = buildRolePermissions(org);
        return allRoles.stream()
                .filter(r -> r.getId().equalsIgnoreCase(roleCode))
                .findFirst()
                .orElseThrow(() -> new BadRequestException("Updated role not found: " + roleCode));
    }

    // =========================================================================
    // Hierarchy RBAC Workbench: 4 Role Categories, Manager Scopes, Overrides & Ownership
    // =========================================================================

    @Transactional
    public HierarchyRolesPageDto getHierarchyRolesData() {
        AccessContext ctx = requirePermissionsViewContext();
        Organization org = ctx.organization();
        ensureSeedSettings(org);

        List<RolePermission> allPerms = hierarchyRolePermissionRepository
                .findByOrganizationIdOrderBySortOrderAscRoleCodeAscModuleNameAsc(org.getId());
        Map<String, List<RolePermission>> grouped = new LinkedHashMap<>();
        for (RolePermission row : allPerms) {
            grouped.computeIfAbsent(row.getRoleCode(), k -> new ArrayList<>()).add(row);
        }

        List<OrganizationMembership> memberships = organizationMembershipRepository
                .findByOrganizationIdAndStatusWithUser(org.getId(), MembershipStatus.ACTIVE);
        List<Employee> employees = employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(org.getId());
        List<Department> activeDepts = departmentRepository.findByOrganizationIdOrderBySortOrderAsc(org.getId()).stream()
                .filter(d -> "ACTIVE".equalsIgnoreCase(d.getStatus()))
                .toList();
        List<Team> activeTeams = teamRepository.findByOrganizationIdWithDetails(org.getId()).stream()
                .filter(t -> "ACTIVE".equalsIgnoreCase(t.getStatus()))
                .toList();
        List<Project> activeProjects = projectRepository.findByOrganizationIdWithDetails(org.getId()).stream()
                .filter(p -> p.getStatus() != ProjectStatus.CANCELLED)
                .toList();

        Map<String, Integer> roleCounts = computeHierarchyRoleCounts(
                org.getId(), memberships, activeDepts, activeTeams, activeProjects);

        boolean canManagePerms = accessService.canManagePermissions(ctx);
        List<HierarchyRoleTemplateDto> roleTemplates = new ArrayList<>();
        for (HierarchyRoleTemplateCatalog.RoleTemplateSpec spec : HierarchyRoleTemplateCatalog.allSpecs()) {
            List<RolePermission> rows = grouped.getOrDefault(spec.roleCode(), List.of());
            Map<String, RolePermission> byModule = new HashMap<>();
            for (RolePermission rp : rows) {
                byModule.put(HierarchyRoleTemplateCatalog.normalizeModuleName(rp.getModuleName()), rp);
            }
            Map<String, Map<String, Boolean>> matrix = new LinkedHashMap<>();
            for (String mod : HierarchyRoleTemplateCatalog.ALL_MODULES) {
                RolePermission rp = byModule.get(mod);
                Map<String, Boolean> flags = new LinkedHashMap<>();
                flags.put("view", rp != null ? rp.isCanView() : HierarchyRoleTemplateCatalog.defaultActionAllowed(spec.roleCode(), mod, "VIEW"));
                flags.put("create", rp != null ? rp.isCanCreate() : HierarchyRoleTemplateCatalog.defaultActionAllowed(spec.roleCode(), mod, "CREATE"));
                flags.put("edit", rp != null ? rp.isCanEdit() : HierarchyRoleTemplateCatalog.defaultActionAllowed(spec.roleCode(), mod, "EDIT"));
                flags.put("delete", rp != null ? rp.isCanDelete() : HierarchyRoleTemplateCatalog.defaultActionAllowed(spec.roleCode(), mod, "DELETE"));
                matrix.put(mod, flags);
            }
            String desc = rows.isEmpty() ? spec.description() : rows.get(0).getRoleDescription();
            boolean isEditable = !HierarchyRoleTemplateCatalog.ROLE_OWNER.equals(spec.roleCode())
                    && canManagePerms
                    && !(ctx.role() == MembershipRole.ADMIN && HierarchyRoleTemplateCatalog.ROLE_ADMIN.equals(spec.roleCode()));
            roleTemplates.add(HierarchyRoleTemplateDto.builder()
                    .roleCode(spec.roleCode())
                    .roleName(spec.roleName())
                    .roleCategory(spec.category().name())
                    .description(desc)
                    .memberCount(roleCounts.getOrDefault(spec.roleCode(), 0))
                    .editable(isEditable)
                    .modulePermissions(matrix)
                    .build());
        }

        List<ManagerScopeDto> managerScopes = managerScopeAssignmentRepository
                .findActiveByOrganizationIdWithDetails(org.getId())
                .stream()
                .map(this::toManagerScopeDto)
                .toList();

        Instant now = Instant.now();
        List<UserPermissionOverrideDto> overrides = userPermissionOverrideRepository
                .findActiveByOrganizationIdWithUsers(org.getId())
                .stream()
                .filter(o -> o.getExpiresAt() == null || !o.getExpiresAt().isBefore(now))
                .map(o -> toOverrideDto(org.getId(), o))
                .toList();

        Map<UUID, Employee> empByUserId = new HashMap<>();
        for (Employee e : employees) {
            if (e.getUser() != null) {
                empByUserId.put(e.getUser().getId(), e);
            }
        }
        List<HierarchyRolesPageDto.MemberOptionDto> memberOptions = memberships.stream()
                .filter(m -> m.getUser() != null && m.getUser().getStatus() == UserStatus.ACTIVE)
                .map(m -> {
                    User u = m.getUser();
                    Employee e = empByUserId.get(u.getId());
                    return HierarchyRolesPageDto.MemberOptionDto.builder()
                            .userId(u.getId())
                            .employeeId(e != null ? e.getId() : null)
                            .fullName(e != null ? e.getFullName() : u.getFullName())
                            .email(u.getEmail())
                            .initials(e != null && e.getInitials() != null ? e.getInitials() : OrganizationAccessService.computeInitials(u.getFullName()))
                            .orgRole(m.getRole().name())
                            .departmentName(e != null ? e.getDepartmentName() : "Unassigned")
                            .jobTitle(e != null ? e.getJobTitle() : formatMembershipRole(m.getRole()))
                            .build();
                })
                .toList();

        List<RoleAuditLogDto> auditLogs = auditLogRepository
                .findRecentWithActor(org.getId(), PageRequest.of(0, 40))
                .stream()
                .filter(a -> isRoleOrPermissionAuditAction(a.getAction()))
                .map(this::toRoleAuditLogDto)
                .toList();

        return HierarchyRolesPageDto.builder()
                .currentUserRole(ctx.role().name())
                .owner(ctx.role() == MembershipRole.OWNER)
                .canManagePermissions(canManagePerms)
                .canTransferOwnership(ctx.role() == MembershipRole.OWNER)
                .modules(HierarchyRoleTemplateCatalog.ALL_MODULES)
                .roles(roleTemplates)
                .managerScopes(managerScopes)
                .overrides(overrides)
                .members(memberOptions)
                .departments(activeDepts.stream()
                        .map(d -> HierarchyRolesPageDto.TargetOptionDto.builder()
                                .id(d.getId()).name(d.getName()).subtitle(d.getDepartmentCode()).build())
                        .toList())
                .teams(activeTeams.stream()
                        .map(t -> HierarchyRolesPageDto.TargetOptionDto.builder()
                                .id(t.getId()).name(t.getName())
                                .subtitle(t.getDepartment() != null ? t.getDepartment().getName() : "")
                                .build())
                        .toList())
                .projects(activeProjects.stream()
                        .map(p -> HierarchyRolesPageDto.TargetOptionDto.builder()
                                .id(p.getId()).name(p.getName()).subtitle(p.getProjectCode()).build())
                        .toList())
                .auditLogs(auditLogs)
                .build();
    }

    @Transactional
    public HierarchyRoleTemplateDto updateHierarchyRolePermissions(
            String roleCode,
            UpdateRolePermissionsRequestDto request) {
        AccessContext ctx = requirePermissionsEditContext();
        Organization org = ctx.organization();
        ensureSeedSettings(org);

        var spec = HierarchyRoleTemplateCatalog.findSpec(roleCode)
                .orElseThrow(() -> new ResourceNotFoundException("Role template not found: " + roleCode));
        if (HierarchyRoleTemplateCatalog.ROLE_OWNER.equals(spec.roleCode())) {
            throw new ForbiddenException("Organization Owner role permissions are immutable");
        }
        if (ctx.role() == MembershipRole.ADMIN && HierarchyRoleTemplateCatalog.ROLE_ADMIN.equals(spec.roleCode())) {
            throw new ForbiddenException("Organization Admins cannot modify Admin-tier permissions");
        }

        List<RolePermission> rows = hierarchyRolePermissionRepository
                .findByOrganizationIdAndRoleCode(org.getId(), spec.roleCode());
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Role permission rows missing for: " + spec.roleCode());
        }

        Map<String, Map<String, Boolean>> beforeState = new LinkedHashMap<>();
        for (RolePermission row : rows) {
            beforeState.put(row.getModuleName(), Map.of(
                    "view", row.isCanView(),
                    "create", row.isCanCreate(),
                    "edit", row.isCanEdit(),
                    "delete", row.isCanDelete()
            ));
        }

        if (request != null && request.getDescription() != null && !request.getDescription().isBlank()) {
            String desc = request.getDescription().trim();
            rows.forEach(r -> r.setRoleDescription(desc));
        }
        if (request != null && request.getModulePermissions() != null) {
            Map<String, Map<String, Boolean>> normalizedInput = new LinkedHashMap<>();
            for (Map.Entry<String, Map<String, Boolean>> e : request.getModulePermissions().entrySet()) {
                normalizedInput.put(HierarchyRoleTemplateCatalog.normalizeModuleName(e.getKey()), e.getValue());
            }
            for (RolePermission row : rows) {
                Map<String, Boolean> flags = normalizedInput.get(row.getModuleName());
                if (flags == null) {
                    continue;
                }
                if (ctx.role() == MembershipRole.ADMIN) {
                    enforceAdminCannotExceedOwnAuthority(ctx, row.getModuleName(), flags);
                }
                if (flags.containsKey("view")) row.setCanView(Boolean.TRUE.equals(flags.get("view")));
                if (flags.containsKey("create")) row.setCanCreate(Boolean.TRUE.equals(flags.get("create")));
                if (flags.containsKey("edit")) row.setCanEdit(Boolean.TRUE.equals(flags.get("edit")));
                if (flags.containsKey("delete")) row.setCanDelete(Boolean.TRUE.equals(flags.get("delete")));
            }
        }

        hierarchyRolePermissionRepository.saveAll(rows);
        syncHierarchyIntoLegacyMatrix(org, spec.roleCode(), rows);

        Map<String, Map<String, Boolean>> afterState = new LinkedHashMap<>();
        for (RolePermission row : rows) {
            afterState.put(row.getModuleName(), Map.of(
                    "view", row.isCanView(),
                    "create", row.isCanCreate(),
                    "edit", row.isCanEdit(),
                    "delete", row.isCanDelete()
            ));
        }
        auditLogService.record(org, ctx.user(), ctx.role(), "ROLE_PERMISSIONS_UPDATED", "ROLE", null,
                Map.of("roleCode", spec.roleCode(), "permissions", beforeState),
                Map.of("roleCode", spec.roleCode(), "permissions", afterState),
                "Updated role permission matrix for " + spec.roleName());

        return getHierarchyRolesData().getRoles().stream()
                .filter(r -> r.getRoleCode().equalsIgnoreCase(spec.roleCode()))
                .findFirst()
                .orElseThrow();
    }

    @Transactional
    public ManagerScopeDto assignManagerScope(CreateManagerScopeRequestDto request) {
        AccessContext ctx = requirePermissionsEditContext();
        Organization org = ctx.organization();
        if (request == null || (request.getUserId() == null && request.getEmployeeId() == null)) {
            throw new BadRequestException("Target Manager userId or employeeId is required");
        }
        TargetMember resolved = resolveActiveTargetMember(org, request.getUserId(), request.getEmployeeId());
        if (resolved.membership().getRole() != MembershipRole.MANAGER) {
            throw new BadRequestException("Scope assignments are for users with the MANAGER role. Update the user's org role to MANAGER first.");
        }

        ManagerScopeType scopeType = parseManagerScopeType(request.getScopeType());
        Department dept = null;
        Team team = null;
        Project project = null;
        if (scopeType == ManagerScopeType.ORGANIZATION) {
            if (managerScopeAssignmentRepository.existsByOrganizationIdAndUserIdAndScopeTypeAndActiveTrue(
                    org.getId(), resolved.user().getId(), ManagerScopeType.ORGANIZATION)) {
                throw new ConflictException("This manager already has an active ORGANIZATION scope assignment");
            }
        } else if (scopeType == ManagerScopeType.DEPARTMENT) {
            if (request.getTargetId() == null) {
                throw new BadRequestException("Department targetId is required for DEPARTMENT scope");
            }
            dept = departmentRepository.findByIdAndOrganizationId(request.getTargetId(), org.getId())
                    .orElseThrow(() -> new BadRequestException("Department not found in this organization"));
            if (managerScopeAssignmentRepository.existsByOrganizationIdAndUserIdAndDepartmentIdAndActiveTrue(
                    org.getId(), resolved.user().getId(), dept.getId())) {
                throw new ConflictException("This manager is already assigned to department: " + dept.getName());
            }
        } else if (scopeType == ManagerScopeType.TEAM) {
            if (request.getTargetId() == null) {
                throw new BadRequestException("Team targetId is required for TEAM scope");
            }
            team = teamRepository.findByIdAndOrganizationIdWithDetails(request.getTargetId(), org.getId())
                    .orElseThrow(() -> new BadRequestException("Team not found in this organization"));
            if (managerScopeAssignmentRepository.existsByOrganizationIdAndUserIdAndTeamIdAndActiveTrue(
                    org.getId(), resolved.user().getId(), team.getId())) {
                throw new ConflictException("This manager is already assigned to team: " + team.getName());
            }
        } else if (scopeType == ManagerScopeType.PROJECT) {
            if (request.getTargetId() == null) {
                throw new BadRequestException("Project targetId is required for PROJECT scope");
            }
            project = projectRepository.findByOrganizationIdAndId(org.getId(), request.getTargetId())
                    .orElseThrow(() -> new BadRequestException("Project not found in this organization"));
            if (managerScopeAssignmentRepository.existsByOrganizationIdAndUserIdAndProjectIdAndActiveTrue(
                    org.getId(), resolved.user().getId(), project.getId())) {
                throw new ConflictException("This manager is already assigned to project: " + project.getName());
            }
        }

        ManagerScopeAssignment saved = managerScopeAssignmentRepository.save(ManagerScopeAssignment.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .user(resolved.user())
                .employee(resolved.employee())
                .scopeType(scopeType)
                .department(dept)
                .team(team)
                .project(project)
                .canManageWork(request.getCanManageWork() == null || Boolean.TRUE.equals(request.getCanManageWork()))
                .canApproveRequests(Boolean.TRUE.equals(request.getCanApproveRequests()))
                .canViewAttendance(Boolean.TRUE.equals(request.getCanViewAttendance()))
                .active(true)
                .assignedBy(ctx.user())
                .build());

        ManagerScopeDto dto = toManagerScopeDto(saved);
        auditLogService.record(org, ctx.user(), ctx.role(), "MANAGER_SCOPE_ASSIGNED", "MANAGER_SCOPE", saved.getId(),
                null, Map.of("managerEmail", resolved.user().getEmail(), "scopeType", scopeType.name(), "target", dto.getTargetName()),
                "Assigned manager operational scope");
        return dto;
    }

    @Transactional
    public void revokeManagerScope(UUID scopeId) {
        AccessContext ctx = requirePermissionsEditContext();
        Organization org = ctx.organization();
        ManagerScopeAssignment assignment = managerScopeAssignmentRepository.findById(scopeId)
                .filter(a -> a.getOrganization() != null && Objects.equals(a.getOrganization().getId(), org.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Manager scope assignment not found: " + scopeId));
        assignment.setActive(false);
        managerScopeAssignmentRepository.save(assignment);
        auditLogService.record(org, ctx.user(), ctx.role(), "MANAGER_SCOPE_REVOKED", "MANAGER_SCOPE", scopeId,
                Map.of("managerEmail", assignment.getUser().getEmail(), "scopeType", assignment.getScopeType().name()),
                Map.of("active", false), "Revoked manager scope assignment");
    }

    @Transactional
    public UserPermissionOverrideDto createPermissionOverride(CreatePermissionOverrideRequestDto request) {
        AccessContext ctx = requirePermissionsEditContext();
        Organization org = ctx.organization();
        if (request == null || (request.getUserId() == null && request.getEmployeeId() == null)) {
            throw new BadRequestException("Target userId or employeeId is required");
        }
        TargetMember resolved = resolveActiveTargetMember(org, request.getUserId(), request.getEmployeeId());
        if (resolved.membership().getRole() == MembershipRole.OWNER) {
            throw new ForbiddenException("Organization Owner permissions cannot be overridden");
        }
        if (ctx.role() == MembershipRole.ADMIN && Objects.equals(resolved.user().getId(), ctx.user().getId())) {
            throw new ForbiddenException("Admins cannot grant themselves additional permission overrides");
        }

        String module = HierarchyRoleTemplateCatalog.normalizeModuleName(request.getModuleName());
        if (!HierarchyRoleTemplateCatalog.ALL_MODULES.contains(module)) {
            throw new BadRequestException("Unsupported module for permission override: " + request.getModuleName());
        }
        String action = normalizeActionName(request.getActionName());
        com.brick.security.PermissionScopeType scopeType;
        try {
            scopeType = com.brick.security.PermissionScopeType.parse(request.getScopeType());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException(ex.getMessage());
        }
        if (scopeType == com.brick.security.PermissionScopeType.PLATFORM) {
            throw new BadRequestException("Organization permission overrides cannot use PLATFORM scope");
        }
        UUID validatedScopeId = validateOverrideScopeTarget(org, scopeType, request.getScopeId(), resolved.user());
        if (request.getExpiresAt() != null && !request.getExpiresAt().isAfter(Instant.now())) {
            throw new BadRequestException("Override expiry timestamp must be in the future");
        }

        PermissionOverrideEffect effect = parseOverrideEffect(request.getEffect());
        if (ctx.role() == MembershipRole.ADMIN && effect == PermissionOverrideEffect.GRANT
                && !accessService.hasModulePermission(ctx, module, action, scopeType, validatedScopeId)) {
            throw new ForbiddenException("Admins cannot grant permissions above their own authority");
        }

        Boolean ovView = "VIEW".equals(action) ? (effect == PermissionOverrideEffect.GRANT) : null;
        Boolean ovCreate = "CREATE".equals(action) ? (effect == PermissionOverrideEffect.GRANT) : null;
        Boolean ovEdit = "EDIT".equals(action) ? (effect == PermissionOverrideEffect.GRANT) : null;
        Boolean ovDelete = "DELETE".equals(action) ? (effect == PermissionOverrideEffect.GRANT) : null;

        UserPermissionOverride saved = userPermissionOverrideRepository.save(UserPermissionOverride.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .user(resolved.user())
                .moduleName(module)
                .effect(effect)
                .canView(ovView)
                .canCreate(ovCreate)
                .canEdit(ovEdit)
                .canDelete(ovDelete)
                .scopeType(scopeType.name())
                .scopeId(validatedScopeId)
                .actionCode(action)
                .expiresAt(request.getExpiresAt())
                .reason(request.getReason() != null && !request.getReason().isBlank() ? request.getReason().trim() : null)
                .active(true)
                .grantedBy(ctx.user())
                .build());

        auditLogService.record(org, ctx.user(), ctx.role(), "USER_PERMISSION_OVERRIDE_ADDED", "PERMISSION_OVERRIDE", saved.getId(),
                null, Map.of("targetEmail", resolved.user().getEmail(), "module", module, "action", action,
                        "effect", effect.name(), "scopeType", scopeType.name(),
                        "scopeId", validatedScopeId != null ? validatedScopeId.toString() : "ORG"),
                saved.getReason());
        return toOverrideDto(org.getId(), saved);
    }

    @Transactional
    public void revokePermissionOverrideForUser(UUID targetUserOrEmpId, UUID overrideId) {
        AccessContext ctx = requirePermissionsEditContext();
        Organization org = ctx.organization();
        TargetMember resolved = userRepository.findById(targetUserOrEmpId).isPresent()
                ? resolveActiveTargetMember(org, targetUserOrEmpId, null)
                : resolveActiveTargetMember(org, null, targetUserOrEmpId);
        UserPermissionOverride override = userPermissionOverrideRepository.findById(overrideId)
                .filter(o -> o.getOrganization() != null && Objects.equals(o.getOrganization().getId(), org.getId())
                        && o.getUser() != null && Objects.equals(o.getUser().getId(), resolved.user().getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Permission override not found for user: " + overrideId));
        revokePermissionOverride(override.getId());
    }

    @Transactional
    public void revokePermissionOverride(UUID overrideId) {
        AccessContext ctx = requirePermissionsEditContext();
        Organization org = ctx.organization();
        UserPermissionOverride override = userPermissionOverrideRepository.findById(overrideId)
                .filter(o -> o.getOrganization() != null && Objects.equals(o.getOrganization().getId(), org.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Permission override not found: " + overrideId));
        if (ctx.role() == MembershipRole.ADMIN && Objects.equals(override.getUser().getId(), ctx.user().getId())) {
            throw new ForbiddenException("Admins cannot alter their own permission overrides");
        }
        override.setActive(false);
        override.setRevokedBy(ctx.user());
        userPermissionOverrideRepository.save(override);
        auditLogService.record(org, ctx.user(), ctx.role(), "USER_PERMISSION_OVERRIDE_REVOKED", "PERMISSION_OVERRIDE", overrideId,
                Map.of("targetEmail", override.getUser().getEmail(), "module", override.getModuleName(),
                        "action", extractOverrideActionLabel(override), "effect", override.getEffect().name()),
                Map.of("active", false), "Revoked custom permission override");
    }

    @Transactional
    public Map<String, Object> transferOwnership(TransferOwnershipRequestDto request) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (ctx.role() != MembershipRole.OWNER) {
            throw new ForbiddenException("Only the active Organization Owner can transfer organization ownership");
        }
        Organization org = ctx.organization();
        User currentOwner = ctx.user();

        if (request == null || (request.getTargetUserId() == null && request.getTargetEmployeeId() == null)) {
            throw new BadRequestException("Target user or employee is required to transfer ownership");
        }
        if (request.getCurrentPassword() == null || request.getCurrentPassword().isBlank()
                || !passwordEncoder.matches(request.getCurrentPassword(), currentOwner.getPasswordHash())) {
            throw new BadRequestException("Current password verification failed");
        }
        String confirm = request.getConfirmationText() != null ? request.getConfirmationText().trim() : "";
        if (!"TRANSFER".equalsIgnoreCase(confirm)
                && (org.getName() == null || !org.getName().trim().equalsIgnoreCase(confirm))) {
            throw new BadRequestException("Please type TRANSFER to confirm ownership transfer");
        }

        TargetMember target = resolveActiveTargetMember(org, request.getTargetUserId(), request.getTargetEmployeeId());
        if (Objects.equals(target.user().getId(), currentOwner.getId())) {
            throw new BadRequestException("You are already the Organization Owner");
        }

        OrganizationMembership currentMembership = ctx.membership();
        OrganizationMembership targetMembership = target.membership();

        currentMembership.setRole(MembershipRole.ADMIN);
        targetMembership.setRole(MembershipRole.OWNER);
        organizationMembershipRepository.save(currentMembership);
        organizationMembershipRepository.save(targetMembership);

        employeeRepository.findByOrganizationIdAndUserId(org.getId(), currentOwner.getId()).ifPresent(emp -> {
            emp.setRoleTitle("Organisation Admin");
            employeeRepository.save(emp);
        });
        if (target.employee() != null) {
            target.employee().setRoleTitle("Owner");
            employeeRepository.save(target.employee());
        }

        auditLogService.record(org, currentOwner, MembershipRole.OWNER,
                "ORGANIZATION_OWNERSHIP_TRANSFERRED", "ORGANIZATION", org.getId(),
                Map.of("previousOwnerEmail", currentOwner.getEmail()),
                Map.of("newOwnerEmail", target.user().getEmail(), "previousOwnerDemotedTo", "ADMIN"),
                request.getReason() != null && !request.getReason().isBlank()
                        ? request.getReason().trim() : "Ownership transferred");

        return Map.of(
                "transferred", true,
                "newOwnerUserId", target.user().getId().toString(),
                "newOwnerName", target.user().getFullName(),
                "newOwnerEmail", target.user().getEmail()
        );
    }

    // ── Helper: Seed initial setting records ──────────────────────
    private void ensureSeedSettings(Organization org) {
        if (settingRepository.findByOrganizationId(org.getId()).isEmpty()) {
            settingRepository.save(WorkspaceSetting.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .workspaceName(org.getName() != null && !org.getName().isBlank() ? org.getName() : "Workspace")
                    .workspaceType("Organisation workspace")
                    .workspaceUrl(buildWorkspaceUrl(org.getName()))
                    .logoInitials(buildLogoInitials(org.getName()))
                    .timezone("Asia/Kolkata (GMT+5:30)")
                    .language("English")
                    .weekStartsOn("Monday")
                    .build());
        }

        if (rolePermissionRepository.countByOrganizationId(org.getId()) == 0) {
            List<WorkspaceRolePermission> seedPerms = new ArrayList<>();

            // 1. Admin
            seedPerms.addAll(createRolePerms(org, "role-admin", "Admin",
                    "Manage organisation settings, members and access policies.", "shield", 1,
                    Map.of(
                            "Settings", new boolean[]{true, true, true, true},
                            "Projects", new boolean[]{true, true, true, true},
                            "Team", new boolean[]{true, true, true, true},
                            "Departments", new boolean[]{true, true, true, true},
                            "Documents", new boolean[]{true, true, true, true}
                    )));

            // 2. Team Admin
            seedPerms.addAll(createRolePerms(org, "role-team-admin", "Team Admin",
                    "Manage permitted team members and team resources.", "users", 2,
                    Map.of(
                            "Settings", new boolean[]{true, false, false, false},
                            "Projects", new boolean[]{true, true, true, false},
                            "Team", new boolean[]{true, true, true, false},
                            "Departments", new boolean[]{true, false, false, false},
                            "Documents", new boolean[]{true, true, true, true}
                    )));

            // 3. Member
            seedPerms.addAll(createRolePerms(org, "role-member", "Member",
                    "Create, contribute and collaborate within authorised spaces.", "user", 3,
                    Map.of(
                            "Settings", new boolean[]{true, false, false, false},
                            "Projects", new boolean[]{true, false, false, false},
                            "Team", new boolean[]{true, false, false, false},
                            "Departments", new boolean[]{true, false, false, false},
                            "Documents", new boolean[]{true, true, true, false}
                    )));

            // 4. Guest
            seedPerms.addAll(createRolePerms(org, "role-guest", "Guest",
                    "Access only explicitly shared projects or records.", "user-check", 4,
                    Map.of(
                            "Settings", new boolean[]{false, false, false, false},
                            "Projects", new boolean[]{true, false, false, false},
                            "Team", new boolean[]{false, false, false, false},
                            "Departments", new boolean[]{false, false, false, false},
                            "Documents", new boolean[]{false, false, false, false}
                    )));

            rolePermissionRepository.saveAll(seedPerms);
        }
        HierarchyRoleTemplateCatalog.ensureSeeded(org, hierarchyRolePermissionRepository);
        roleManagementService.ensureStandardRolesSeeded(org, null);

        if (integrationRepository.findByOrganizationIdOrderByCodeAsc(org.getId()).isEmpty()) {
            integrationRepository.save(WorkspaceIntegration.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .code("google")
                    .name("Google Calendar")
                    .description("Calendar events and scheduling")
                    .iconLetter("G")
                    .connected(true)
                    .build());

            integrationRepository.save(WorkspaceIntegration.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .code("microsoft")
                    .name("Microsoft 365")
                    .description("Calendar and collaboration services")
                    .iconLetter("M")
                    .connected(false)
                    .build());

            integrationRepository.save(WorkspaceIntegration.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .code("figma")
                    .name("Figma")
                    .description("Design references and project links")
                    .iconLetter("F")
                    .connected(false)
                    .build());
        }

        if (securityPolicyRepository.findByOrganizationId(org.getId()).isEmpty()) {
            securityPolicyRepository.save(WorkspaceSecurityPolicy.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .policyKey("access")
                    .title("Access policies")
                    .description("Membership, invitations and sharing rules")
                    .enabled(true)
                    .configJson("{\"requireAdminApproval\": true, \"allowGuestInvites\": false}")
                    .build());

            securityPolicyRepository.save(WorkspaceSecurityPolicy.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .policyKey("auth")
                    .title("Authentication")
                    .description("Login security and available sign-in controls")
                    .enabled(true)
                    .configJson("{\"mfaEnforced\": true, \"ssoProvider\": \"Google Workspace\"}")
                    .build());

            securityPolicyRepository.save(WorkspaceSecurityPolicy.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .policyKey("audit")
                    .title("Audit history")
                    .description("Record important administrative changes")
                    .enabled(true)
                    .configJson("{\"retentionDays\": 90, \"logSensitiveData\": false}")
                    .build());

            securityPolicyRepository.save(WorkspaceSecurityPolicy.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .policyKey("data")
                    .title("Data management")
                    .description("Exports, retention and organisation data")
                    .enabled(true)
                    .configJson("{\"dailyBackup\": true, \"exportFormat\": \"JSON\"}")
                    .build());
        }
    }

    private List<WorkspaceRolePermission> createRolePerms(Organization org, String roleCode, String roleName,
                                                           String desc, String icon, int sortOrder,
                                                           Map<String, boolean[]> moduleMap) {
        List<WorkspaceRolePermission> list = new ArrayList<>();
        List<String> modules = List.of("Settings", "Projects", "Team", "Departments", "Documents");
        for (String mod : modules) {
            boolean[] flags = moduleMap.getOrDefault(mod, new boolean[]{false, false, false, false});
            list.add(WorkspaceRolePermission.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .roleCode(roleCode)
                    .roleName(roleName)
                    .roleDescription(desc)
                    .roleIcon(icon)
                    .moduleName(mod)
                    .canView(flags[0])
                    .canCreate(flags[1])
                    .canEdit(flags[2])
                    .canDelete(flags[3])
                    .sortOrder(sortOrder)
                    .build());
        }
        return list;
    }

    private String buildWorkspaceUrl(String orgName) {
        if (orgName == null || orgName.isBlank()) {
            return "workspace.brick.app";
        }
        String slug = orgName.toLowerCase(java.util.Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        return (slug.isBlank() ? "workspace" : slug) + ".brick.app";
    }

    private String buildLogoInitials(String orgName) {
        if (orgName == null || orgName.isBlank()) {
            return "WS";
        }
        String trimmed = orgName.trim();
        return trimmed.length() >= 2
                ? trimmed.substring(0, 2).toUpperCase(java.util.Locale.ROOT)
                : trimmed.toUpperCase(java.util.Locale.ROOT);
    }

    private AccessContext requireAdminContext() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (!accessService.canManageOrganizationAdmin(ctx)) {
            throw new ForbiddenException("Only organization Owners or Admins can view or modify workspace settings");
        }
        return ctx;
    }

    private AccessContext requirePermissionsViewContext() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        boolean canView = ctx.role() == MembershipRole.OWNER
                || (ctx.role() == MembershipRole.ADMIN && (accessService.hasModulePermission(ctx, OrganizationAccessService.MODULE_SETTINGS, OrganizationAccessService.ACTION_VIEW)
                || accessService.hasModulePermission(ctx, OrganizationAccessService.MODULE_PERMISSIONS, OrganizationAccessService.ACTION_VIEW)));
        if (!canView) {
            throw new ForbiddenException("Only authorized Owners or Admins can view Roles & Permissions");
        }
        return ctx;
    }

    private AccessContext requirePermissionsEditContext() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (!accessService.canManagePermissions(ctx)) {
            throw new ForbiddenException("You do not have permission to modify organization roles or permissions");
        }
        return ctx;
    }

    private record TargetMember(User user, OrganizationMembership membership, Employee employee) {}

    private TargetMember resolveActiveTargetMember(Organization org, UUID userId, UUID employeeId) {
        Employee emp = null;
        User user = null;
        if (employeeId != null) {
            emp = employeeRepository.findByIdAndOrganizationId(employeeId, org.getId())
                    .orElseThrow(() -> new BadRequestException("Employee not found in this organization"));
            user = emp.getUser();
        }
        if (user == null && userId != null) {
            user = userRepository.findById(userId)
                    .orElseThrow(() -> new BadRequestException("User not found"));
            if (emp == null) {
                emp = employeeRepository.findByOrganizationIdAndUserId(org.getId(), userId).orElse(null);
            }
        }
        if (user == null) {
            throw new BadRequestException("Target user has not accepted their workspace invitation yet");
        }
        OrganizationMembership membership = organizationMembershipRepository
                .findByOrganizationIdAndUserId(org.getId(), user.getId())
                .filter(m -> m.getStatus() == MembershipStatus.ACTIVE)
                .orElseThrow(() -> new BadRequestException("Target user is not an active member of this organization"));
        return new TargetMember(user, membership, emp);
    }

    private ManagerScopeType parseManagerScopeType(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Scope type is required");
        }
        String norm = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return switch (norm) {
            case "ORG", "ORG_WIDE", "ORGANIZATION", "ORGANIZATION_WIDE" -> ManagerScopeType.ORGANIZATION;
            case "DEPT", "DEPARTMENT" -> ManagerScopeType.DEPARTMENT;
            case "TEAM" -> ManagerScopeType.TEAM;
            case "PROJECT" -> ManagerScopeType.PROJECT;
            default -> throw new BadRequestException("Unsupported manager scope type: " + raw);
        };
    }

    private PermissionOverrideEffect parseOverrideEffect(String raw) {
        if (raw == null || raw.isBlank()) {
            return PermissionOverrideEffect.GRANT;
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "GRANT", "ALLOW" -> PermissionOverrideEffect.GRANT;
            case "REVOKE", "DENY" -> PermissionOverrideEffect.REVOKE;
            default -> throw new BadRequestException("Unsupported override effect: " + raw);
        };
    }

    private String normalizeActionName(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Action name is required");
        }
        try {
            return com.brick.security.PermissionActionCode.normalize(raw);
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Unsupported permission action: " + raw);
        }
    }

    private UUID validateOverrideScopeTarget(
            Organization org,
            com.brick.security.PermissionScopeType scopeType,
            UUID scopeId,
            User targetUser) {
        if (scopeType == com.brick.security.PermissionScopeType.BUSINESS_UNIT) {
            return null;
        }
        if (scopeType == com.brick.security.PermissionScopeType.PERSONAL) {
            return scopeId != null ? scopeId : targetUser.getId();
        }
        if (scopeId == null) {
            throw new BadRequestException("scopeId target is required for " + scopeType.name() + " scoped overrides");
        }
        if (scopeType == com.brick.security.PermissionScopeType.DEPARTMENT) {
            departmentRepository.findByIdAndOrganizationId(scopeId, org.getId())
                    .orElseThrow(() -> new BadRequestException("Department target not found in this organization"));
            return scopeId;
        }
        if (scopeType == com.brick.security.PermissionScopeType.TEAM) {
            teamRepository.findByIdAndOrganizationIdWithDetails(scopeId, org.getId())
                    .orElseThrow(() -> new BadRequestException("Team target not found in this organization"));
            return scopeId;
        }
        if (scopeType == com.brick.security.PermissionScopeType.PROJECT) {
            projectRepository.findByOrganizationIdAndId(org.getId(), scopeId)
                    .orElseThrow(() -> new BadRequestException("Project target not found in this organization"));
            return scopeId;
        }
        return scopeId;
    }

    private void enforceAdminCannotExceedOwnAuthority(AccessContext ctx, String module, Map<String, Boolean> flags) {
        if (Boolean.TRUE.equals(flags.get("view")) && !accessService.hasModulePermission(ctx, module, OrganizationAccessService.ACTION_VIEW)) {
            throw new ForbiddenException("Admins cannot grant View permission on " + module + " above their own authority");
        }
        if (Boolean.TRUE.equals(flags.get("create")) && !accessService.hasModulePermission(ctx, module, OrganizationAccessService.ACTION_CREATE)) {
            throw new ForbiddenException("Admins cannot grant Create permission on " + module + " above their own authority");
        }
        if (Boolean.TRUE.equals(flags.get("edit")) && !accessService.hasModulePermission(ctx, module, OrganizationAccessService.ACTION_EDIT)) {
            throw new ForbiddenException("Admins cannot grant Edit permission on " + module + " above their own authority");
        }
        if (Boolean.TRUE.equals(flags.get("delete")) && !accessService.hasModulePermission(ctx, module, OrganizationAccessService.ACTION_DELETE)) {
            throw new ForbiddenException("Admins cannot grant Delete permission on " + module + " above their own authority");
        }
    }

    private void syncModulePermissionsToV38(Organization org, String hierarchyRoleCode,
                                            Map<String, Map<String, Boolean>> modulePermissions) {
        String v38Code = switch (hierarchyRoleCode) {
            case HierarchyRoleTemplateCatalog.ROLE_OWNER -> "ORG_OWNER";
            case HierarchyRoleTemplateCatalog.ROLE_ADMIN -> "ORG_ADMIN";
            case HierarchyRoleTemplateCatalog.ROLE_DEPT_HEAD -> "DEPARTMENT_HEAD";
            case HierarchyRoleTemplateCatalog.ROLE_MANAGER -> "TEAM_LEAD";
            case HierarchyRoleTemplateCatalog.ROLE_MEMBER -> "EMPLOYEE";
            default -> null;
        };
        if (v38Code == null || modulePermissions == null) {
            return;
        }
        OrgRole role = orgRoleRepository.findByOrganizationIdAndCodeIgnoreCase(org.getId(), v38Code).orElse(null);
        if (role == null) {
            return;
        }
        List<OrgRolePermission> existing = orgRolePermissionRepository.findByRoleIdIn(List.of(role.getId()));
        Map<String, OrgRolePermission> byCode = new HashMap<>();
        for (OrgRolePermission rp : existing) {
            byCode.put(rp.getPermissionCode(), rp);
        }
        for (Map.Entry<String, Map<String, Boolean>> entry : modulePermissions.entrySet()) {
            String mod = HierarchyRoleTemplateCatalog.normalizeModuleName(entry.getKey());
            Map<String, Boolean> flags = entry.getValue();
            if (flags == null) continue;
            applyV38Flag(role, byCode, mod, "view", flags.get("view"));
            applyV38Flag(role, byCode, mod, "create", flags.get("create"));
            applyV38Flag(role, byCode, mod, "edit", flags.get("edit"));
            applyV38Flag(role, byCode, mod, "delete", flags.get("delete"));
        }
    }

    private void applyV38Flag(OrgRole role, Map<String, OrgRolePermission> byCode, String mod, String flag, Boolean enabled) {
        if (enabled == null) return;
        List<String> permCodes = switch (mod.toLowerCase(Locale.ROOT) + ":" + flag) {
            case "projects:view" -> List.of("PROJECT_VIEW");
            case "projects:create" -> List.of("PROJECT_CREATE");
            case "projects:edit" -> List.of("PROJECT_EDIT");
            case "projects:delete" -> List.of("PROJECT_ARCHIVE");
            case "tasks:view" -> List.of("TASK_VIEW");
            case "tasks:create" -> List.of("TASK_CREATE");
            case "tasks:edit" -> List.of("TASK_UPDATE", "TASK_ASSIGN");
            case "tasks:delete" -> List.of("TASK_DELETE");
            case "documents:view" -> List.of("DOCUMENT_VIEW");
            case "documents:create" -> List.of("DOCUMENT_UPLOAD");
            case "documents:edit" -> List.of("DOCUMENT_EDIT");
            case "documents:delete" -> List.of("DOCUMENT_DELETE");
            case "departments:view" -> List.of("DEPARTMENT_VIEW");
            case "departments:create" -> List.of("DEPARTMENT_CREATE");
            case "departments:edit" -> List.of("DEPARTMENT_EDIT");
            case "departments:delete" -> List.of("DEPARTMENT_ARCHIVE");
            case "teams:view" -> List.of("TEAM_VIEW");
            case "teams:create" -> List.of("TEAM_CREATE");
            case "teams:edit" -> List.of("TEAM_EDIT");
            case "teams:delete" -> List.of("TEAM_ARCHIVE");
            case "settings:view" -> List.of("SETTINGS_VIEW");
            case "settings:create", "settings:edit", "settings:delete" -> List.of("SETTINGS_MANAGE_ORG");
            default -> List.of();
        };
        for (String code : permCodes) {
            OrgRolePermission existing = byCode.get(code);
            if (Boolean.TRUE.equals(enabled) && existing == null) {
                OrgRolePermission saved = orgRolePermissionRepository.save(OrgRolePermission.builder()
                        .id(UUID.randomUUID())
                        .role(role)
                        .permissionCode(code)
                        .build());
                byCode.put(code, saved);
            } else if (Boolean.FALSE.equals(enabled) && existing != null) {
                orgRolePermissionRepository.delete(existing);
                byCode.remove(code);
            }
        }
    }

    private void syncLegacyIntoHierarchyMatrix(Organization org, String hierarchyRoleCode,
                                               Map<String, Map<String, Boolean>> modulePermissions) {
        for (Map.Entry<String, Map<String, Boolean>> e : modulePermissions.entrySet()) {
            String mod = HierarchyRoleTemplateCatalog.normalizeModuleName(e.getKey());
            hierarchyRolePermissionRepository
                    .findByOrganizationIdAndRoleCodeAndModuleName(org.getId(), hierarchyRoleCode, mod)
                    .ifPresent(row -> {
                        Map<String, Boolean> flags = e.getValue();
                        if (flags.containsKey("view")) row.setCanView(Boolean.TRUE.equals(flags.get("view")));
                        if (flags.containsKey("create")) row.setCanCreate(Boolean.TRUE.equals(flags.get("create")));
                        if (flags.containsKey("edit")) row.setCanEdit(Boolean.TRUE.equals(flags.get("edit")));
                        if (flags.containsKey("delete")) row.setCanDelete(Boolean.TRUE.equals(flags.get("delete")));
                        hierarchyRolePermissionRepository.save(row);
                    });
        }
    }

    private void syncHierarchyIntoLegacyMatrix(Organization org, String hierarchyRoleCode, List<RolePermission> updatedRows) {
        String legacyRoleCode = switch (hierarchyRoleCode) {
            case HierarchyRoleTemplateCatalog.ROLE_ADMIN -> "role-admin";
            case HierarchyRoleTemplateCatalog.ROLE_MANAGER -> "role-team-admin";
            case HierarchyRoleTemplateCatalog.ROLE_MEMBER -> "role-member";
            default -> null;
        };
        if (legacyRoleCode == null) {
            return;
        }
        List<WorkspaceRolePermission> legacyRows = rolePermissionRepository
                .findByOrganizationIdAndRoleCode(org.getId(), legacyRoleCode);
        if (legacyRows.isEmpty()) {
            return;
        }
        Map<String, RolePermission> byMod = new HashMap<>();
        for (RolePermission rp : updatedRows) {
            byMod.put(rp.getModuleName(), rp);
        }
        for (WorkspaceRolePermission lp : legacyRows) {
            RolePermission matching = byMod.get(HierarchyRoleTemplateCatalog.normalizeModuleName(lp.getModuleName()));
            if (matching != null) {
                lp.setCanView(matching.isCanView());
                lp.setCanCreate(matching.isCanCreate());
                lp.setCanEdit(matching.isCanEdit());
                lp.setCanDelete(matching.isCanDelete());
            }
        }
        rolePermissionRepository.saveAll(legacyRows);
    }

    private Map<String, Integer> computeHierarchyRoleCounts(
            UUID orgId,
            List<OrganizationMembership> memberships,
            List<Department> activeDepts,
            List<Team> activeTeams,
            List<Project> activeProjects) {
        Map<String, Integer> counts = new HashMap<>();
        counts.put(HierarchyRoleTemplateCatalog.ROLE_OWNER,
                (int) memberships.stream().filter(m -> m.getRole() == MembershipRole.OWNER).count());
        counts.put(HierarchyRoleTemplateCatalog.ROLE_ADMIN,
                (int) memberships.stream().filter(m -> m.getRole() == MembershipRole.ADMIN).count());
        counts.put(HierarchyRoleTemplateCatalog.ROLE_MANAGER,
                (int) memberships.stream().filter(m -> m.getRole() == MembershipRole.MANAGER).count());
        counts.put(HierarchyRoleTemplateCatalog.ROLE_MEMBER,
                (int) memberships.stream().filter(m -> m.getRole() == MembershipRole.MEMBER).count());

        Set<UUID> deptHeads = new HashSet<>();
        Set<UUID> deptAssts = new HashSet<>();
        for (Department d : activeDepts) {
            if (d.getHeadEmployee() != null) deptHeads.add(d.getHeadEmployee().getId());
            if (d.getAssistantDepartmentHead() != null) deptAssts.add(d.getAssistantDepartmentHead().getId());
        }
        counts.put(HierarchyRoleTemplateCatalog.ROLE_DEPT_HEAD, deptHeads.size());
        counts.put(HierarchyRoleTemplateCatalog.ROLE_DEPT_ASST, deptAssts.size());
        counts.put(HierarchyRoleTemplateCatalog.ROLE_DEPT_MEMBER,
                (int) departmentMemberRepository.countDistinctActiveEmployeesByOrganizationId(orgId));

        Set<UUID> teamLeads = new HashSet<>();
        Set<UUID> teamAssts = new HashSet<>();
        for (Team t : activeTeams) {
            if (t.getTeamLead() != null) teamLeads.add(t.getTeamLead().getId());
            if (t.getAssistantTeamLead() != null) teamAssts.add(t.getAssistantTeamLead().getId());
        }
        counts.put(HierarchyRoleTemplateCatalog.ROLE_TEAM_LEAD, teamLeads.size());
        counts.put(HierarchyRoleTemplateCatalog.ROLE_TEAM_ASST, teamAssts.size());
        counts.put(HierarchyRoleTemplateCatalog.ROLE_TEAM_MEMBER,
                (int) teamMemberRepository.countDistinctActiveMembersByOrganizationId(orgId));

        Set<UUID> projOwners = new HashSet<>();
        Set<UUID> projManagers = new HashSet<>();
        for (Project p : activeProjects) {
            if (p.getOwner() != null) projOwners.add(p.getOwner().getId());
            if (p.getTeamLead() != null) projManagers.add(p.getTeamLead().getId());
        }
        int projContribs = 0;
        int projViewers = 0;
        for (Project p : activeProjects) {
            for (ProjectMember pm : projectMemberRepository.findByOrganizationIdAndProjectId(orgId, p.getId())) {
                String r = pm.getRole() != null ? pm.getRole().toUpperCase(Locale.ROOT) : "";
                if (r.contains("OWNER") && pm.getUser() != null) projOwners.add(pm.getUser().getId());
                else if (r.contains("MANAGER") && pm.getUser() != null) projManagers.add(pm.getUser().getId());
                else if (r.contains("VIEW")) projViewers++;
                else projContribs++;
            }
        }
        counts.put(HierarchyRoleTemplateCatalog.ROLE_PROJ_OWNER, projOwners.size());
        counts.put(HierarchyRoleTemplateCatalog.ROLE_PROJ_MANAGER, projManagers.size());
        counts.put(HierarchyRoleTemplateCatalog.ROLE_PROJ_CONTRIBUTOR, projContribs);
        counts.put(HierarchyRoleTemplateCatalog.ROLE_PROJ_VIEWER, projViewers);
        return counts;
    }

    private ManagerScopeDto toManagerScopeDto(ManagerScopeAssignment m) {
        String targetName = "Entire Organization";
        UUID targetId = null;
        if (m.getScopeType() == ManagerScopeType.DEPARTMENT && m.getDepartment() != null) {
            targetId = m.getDepartment().getId();
            targetName = m.getDepartment().getName();
        } else if (m.getScopeType() == ManagerScopeType.TEAM && m.getTeam() != null) {
            targetId = m.getTeam().getId();
            targetName = m.getTeam().getName();
        } else if (m.getScopeType() == ManagerScopeType.PROJECT && m.getProject() != null) {
            targetId = m.getProject().getId();
            targetName = m.getProject().getName();
        }
        return ManagerScopeDto.builder()
                .id(m.getId())
                .userId(m.getUser().getId())
                .employeeId(m.getEmployee() != null ? m.getEmployee().getId() : null)
                .managerName(m.getUser().getFullName())
                .managerEmail(m.getUser().getEmail())
                .managerInitials(OrganizationAccessService.computeInitials(m.getUser().getFullName()))
                .scopeType(m.getScopeType().name())
                .targetId(targetId)
                .targetName(targetName)
                .canManageWork(m.isCanManageWork())
                .canApproveRequests(m.isCanApproveRequests())
                .canViewAttendance(m.isCanViewAttendance())
                .createdAt(m.getCreatedAt())
                .build();
    }

    private UserPermissionOverrideDto toOverrideDto(UUID orgId, UserPermissionOverride o) {
        UUID empId = employeeRepository.findByOrganizationIdAndUserId(orgId, o.getUser().getId())
                .map(Employee::getId)
                .orElse(null);
        String scopeType = o.getScopeType() != null && !o.getScopeType().isBlank() ? o.getScopeType() : "BUSINESS_UNIT";
        return UserPermissionOverrideDto.builder()
                .id(o.getId())
                .userId(o.getUser().getId())
                .employeeId(empId)
                .userName(o.getUser().getFullName())
                .userEmail(o.getUser().getEmail())
                .moduleName(o.getModuleName())
                .actionName(extractOverrideActionLabel(o))
                .effect(o.getEffect().name())
                .scopeType(scopeType)
                .scopeId(o.getScopeId())
                .scopeTargetName(resolveOverrideScopeTargetName(orgId, scopeType, o.getScopeId()))
                .reason(o.getReason())
                .grantedByName(o.getGrantedBy() != null ? o.getGrantedBy().getFullName() : "Admin")
                .expiresAt(o.getExpiresAt())
                .createdAt(o.getCreatedAt())
                .build();
    }

    private String resolveOverrideScopeTargetName(UUID orgId, String scopeType, UUID scopeId) {
        if (scopeId == null || "BUSINESS_UNIT".equalsIgnoreCase(scopeType)) {
            return "All Business Unit";
        }
        if ("DEPARTMENT".equalsIgnoreCase(scopeType)) {
            return departmentRepository.findByIdAndOrganizationId(scopeId, orgId)
                    .map(Department::getName).orElse("Department");
        }
        if ("TEAM".equalsIgnoreCase(scopeType)) {
            return teamRepository.findByIdAndOrganizationIdWithDetails(scopeId, orgId)
                    .map(Team::getName).orElse("Team");
        }
        if ("PROJECT".equalsIgnoreCase(scopeType)) {
            return projectRepository.findByOrganizationIdAndId(orgId, scopeId)
                    .map(Project::getName).orElse("Project");
        }
        if ("PERSONAL".equalsIgnoreCase(scopeType)) {
            return "Personal Scope";
        }
        return scopeType;
    }

    private String extractOverrideActionLabel(UserPermissionOverride o) {
        if (o.getActionCode() != null && !o.getActionCode().isBlank()) {
            return o.getActionCode().trim().toUpperCase(Locale.ROOT);
        }
        List<String> actions = new ArrayList<>();
        if (o.getCanView() != null) actions.add("VIEW");
        if (o.getCanCreate() != null) actions.add("CREATE");
        if (o.getCanEdit() != null) actions.add("EDIT");
        if (o.getCanDelete() != null) actions.add("DELETE");
        return actions.isEmpty() ? "ALL" : String.join(", ", actions);
    }

    private RoleAuditLogDto toRoleAuditLogDto(AuditLog a) {
        return RoleAuditLogDto.builder()
                .id(a.getId())
                .actorName(a.getActorUser() != null ? a.getActorUser().getFullName() : a.getActorEmail())
                .actorEmail(a.getActorEmail())
                .actorRole(a.getActorRole())
                .action(a.getAction())
                .entityType(a.getEntityType())
                .entityId(a.getEntityId())
                .beforeState(a.getBeforeJson())
                .afterState(a.getAfterJson())
                .reason(a.getReason())
                .createdAt(a.getCreatedAt())
                .build();
    }

    private boolean isRoleOrPermissionAuditAction(String action) {
        if (action == null) return false;
        String upper = action.toUpperCase(Locale.ROOT);
        return upper.contains("ROLE")
                || upper.contains("PERMISSION")
                || upper.contains("MANAGER_SCOPE")
                || upper.contains("OWNERSHIP")
                || upper.contains("DEPARTMENT_HEAD")
                || upper.contains("TEAM_LEAD")
                || upper.contains("EMPLOYEE_INVITED");
    }

    private String formatMembershipRole(MembershipRole role) {
        if (role == null) return "Member";
        return switch (role) {
            case OWNER -> "Organization Owner";
            case ADMIN -> "Organization Admin";
            case MANAGER -> "Manager";
            case MEMBER -> "Member";
        };
    }

    private MembershipRole mapLabelToMembershipRole(String raw) {
        String norm = raw.trim().toLowerCase(Locale.ROOT);
        if (norm.contains("owner")) return MembershipRole.OWNER;
        if (norm.contains("admin") && !norm.contains("team")) return MembershipRole.ADMIN;
        if (norm.contains("manager") || norm.contains("team")) return MembershipRole.MANAGER;
        return MembershipRole.MEMBER;
    }
}
