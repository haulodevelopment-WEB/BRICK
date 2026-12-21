package com.brick.security.service;

import com.brick.activity.service.AuditLogService;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ConflictException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.department.entity.DepartmentHeadAssignment;
import com.brick.department.repository.DepartmentHeadAssignmentRepository;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.project.entity.Project;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.dto.RoleManagementDto.*;
import com.brick.security.entity.*;
import com.brick.security.repository.*;
import com.brick.security.service.PermissionCatalogRegistry.PermissionSpec;
import com.brick.security.service.PermissionCatalogRegistry.SystemRoleTemplate;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamLeadAssignment;
import com.brick.team.entity.TeamMember;
import com.brick.team.repository.TeamLeadAssignmentRepository;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserProfile;
import com.brick.user.repository.UserProfileRepository;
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
public class RoleManagementService {

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_ARCHIVED = "ARCHIVED";
    private static final String STATUS_ENDED = "ENDED";
    private static final String TYPE_SYSTEM = "SYSTEM";
    private static final String TYPE_CUSTOM = "CUSTOM";
    private static final String TIER_TYPE_PREDEFINED = "PREDEFINED";
    private static final String TIER_TYPE_CUSTOM = "CUSTOM";
    private static final Set<String> VALID_REFERENCE_LEVELS = Set.of("L1", "L2", "L3", "L4", "L5");

    private final OrgRoleRepository orgRoleRepository;
    private final CustomOperationalTierRepository customOperationalTierRepository;
    private final PermissionDefinitionRepository permissionDefinitionRepository;
    private final OrgRolePermissionRepository orgRolePermissionRepository;
    private final UserRoleAssignmentRepository userRoleAssignmentRepository;
    private final RoleScopeAssignmentRepository roleScopeAssignmentRepository;
    private final RoleChangeHistoryRepository roleChangeHistoryRepository;

    private final OrganizationMembershipRepository membershipRepository;
    private final EmployeeRepository employeeRepository;
    private final UserProfileRepository userProfileRepository;
    private final DepartmentHeadAssignmentRepository departmentHeadAssignmentRepository;
    private final TeamLeadAssignmentRepository teamLeadAssignmentRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final DepartmentRepository departmentRepository;
    private final TeamRepository teamRepository;
    private final ProjectRepository projectRepository;

    private final OrganizationAccessService accessService;
    private final AuditLogService auditLogService;

    /**
     * Synchronizes the central permission catalog table with PermissionCatalogRegistry.
     */
    @Transactional
    public void syncPermissionDefinitions() {
        List<PermissionDefinition> existing = permissionDefinitionRepository.findAll();
        Map<String, PermissionDefinition> byCode = existing.stream()
                .collect(Collectors.toMap(PermissionDefinition::getCode, p -> p, (a, b) -> a));

        List<PermissionDefinition> toSave = new ArrayList<>();
        for (PermissionSpec spec : PermissionCatalogRegistry.getAllPermissions()) {
            PermissionDefinition def = byCode.get(spec.getCode());
            if (def == null) {
                toSave.add(PermissionDefinition.builder()
                        .id(UUID.randomUUID())
                        .code(spec.getCode())
                        .moduleName(spec.getModuleName())
                        .name(spec.getName())
                        .description(spec.getDescription())
                        .riskLevel(spec.getRiskLevel())
                        .dependsOnCode(spec.getDependsOnCode())
                        .isSystemPermission(spec.isSystemPermission())
                        .sortOrder(spec.getSortOrder())
                        .build());
            } else {
                boolean changed = !Objects.equals(def.getModuleName(), spec.getModuleName())
                        || !Objects.equals(def.getName(), spec.getName())
                        || !Objects.equals(def.getDescription(), spec.getDescription())
                        || !Objects.equals(def.getRiskLevel(), spec.getRiskLevel())
                        || !Objects.equals(def.getDependsOnCode(), spec.getDependsOnCode())
                        || !Objects.equals(def.getIsSystemPermission(), spec.isSystemPermission())
                        || !Objects.equals(def.getSortOrder(), spec.getSortOrder());
                if (changed) {
                    def.setModuleName(spec.getModuleName());
                    def.setName(spec.getName());
                    def.setDescription(spec.getDescription());
                    def.setRiskLevel(spec.getRiskLevel());
                    def.setDependsOnCode(spec.getDependsOnCode());
                    def.setIsSystemPermission(spec.isSystemPermission());
                    def.setSortOrder(spec.getSortOrder());
                    toSave.add(def);
                }
            }
        }
        if (!toSave.isEmpty()) {
            permissionDefinitionRepository.saveAll(toSave);
        }
    }

    /**
     * Seeds all 5 standard system roles for an organization if not already present,
     * and backfills active user_role_assignments for active organization members lacking one.
     */
    @Transactional
    public void ensureStandardRolesSeeded(Organization organization, User actor) {
        if (organization == null || organization.getId() == null) {
            return;
        }
        syncPermissionDefinitions();

        UUID orgId = organization.getId();
        List<OrgRole> existingRoles = orgRoleRepository.findByOrganizationIdOrderBySortOrderAscNameAsc(orgId);
        Map<String, OrgRole> byCode = existingRoles.stream()
                .collect(Collectors.toMap(r -> r.getCode().toUpperCase(Locale.ROOT), r -> r, (a, b) -> a));

        Map<String, OrgRole> systemRoles = new HashMap<>();
        boolean createdAnyRole = false;

        for (SystemRoleTemplate tpl : PermissionCatalogRegistry.getStandardTemplates()) {
            OrgRole role = byCode.get(tpl.getCode());
            if (role == null) {
                role = orgRoleRepository.save(OrgRole.builder()
                        .id(UUID.randomUUID())
                        .organization(organization)
                        .code(tpl.getCode())
                        .name(tpl.getName())
                        .description(tpl.getDescription())
                        .roleType(TYPE_SYSTEM)
                        .accessLevel(tpl.getAccessLevel())
                        .accessScope(tpl.getAccessScope())
                        .isProtected(tpl.isProtected())
                        .colorHex(tpl.getColorHex())
                        .iconName(tpl.getIconName())
                        .status(STATUS_ACTIVE)
                        .sortOrder(tpl.getSortOrder())
                        .createdBy(actor)
                        .updatedBy(actor)
                        .build());

                List<OrgRolePermission> perms = new ArrayList<>();
                for (String permCode : tpl.getPermissionCodes()) {
                    perms.add(OrgRolePermission.builder()
                            .id(UUID.randomUUID())
                            .role(role)
                            .permissionCode(permCode)
                            .build());
                }
                orgRolePermissionRepository.saveAll(perms);

                roleChangeHistoryRepository.save(RoleChangeHistory.builder()
                        .id(UUID.randomUUID())
                        .organization(organization)
                        .role(role)
                        .actor(actor)
                        .actionType("SEEDED")
                        .newSummary("Standard system role initialized with Level " + tpl.getAccessLevel() + " defaults.")
                        .permissionsAdded(String.join(", ", tpl.getPermissionCodes()))
                        .affectedUserCount(0)
                        .reason("Automatic BRICK standard role provisioning")
                        .build());
                createdAnyRole = true;
            }
            systemRoles.put(tpl.getCode(), role);
        }

        // Backfill active user_role_assignments for active org members without one
        List<OrganizationMembership> activeMembers = membershipRepository.findByOrganizationIdAndStatusWithUser(
                orgId, MembershipStatus.ACTIVE);
        List<UserRoleAssignment> existingAssignments = userRoleAssignmentRepository.findByOrganizationIdAndStatus(
                orgId, STATUS_ACTIVE);
        Set<UUID> assignedUserIds = existingAssignments.stream()
                .map(a -> a.getUser().getId())
                .collect(Collectors.toSet());

        if (createdAnyRole || assignedUserIds.size() < activeMembers.size()) {
            Map<UUID, Employee> empByUserId = employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(orgId)
                    .stream()
                    .filter(e -> e.getUser() != null)
                    .collect(Collectors.toMap(e -> e.getUser().getId(), e -> e, (a, b) -> a));

            List<UserRoleAssignment> newAssignments = new ArrayList<>();
            for (OrganizationMembership m : activeMembers) {
                User memberUser = m.getUser();
                if (memberUser == null || assignedUserIds.contains(memberUser.getId())) {
                    continue;
                }
                String targetCode = resolveDefaultRoleCode(orgId, m.getRole(), empByUserId.get(memberUser.getId()));
                OrgRole targetRole = systemRoles.get(targetCode);
                if (targetRole == null) {
                    targetRole = systemRoles.get(PermissionCatalogRegistry.ROLE_CODE_EMPLOYEE);
                }
                if (targetRole != null) {
                    newAssignments.add(UserRoleAssignment.builder()
                            .id(UUID.randomUUID())
                            .organization(organization)
                            .user(memberUser)
                            .role(targetRole)
                            .assignedBy(actor)
                            .assignedAt(Instant.now())
                            .effectiveFrom(Instant.now())
                            .status(STATUS_ACTIVE)
                            .build());
                }
            }
            if (!newAssignments.isEmpty()) {
                userRoleAssignmentRepository.saveAll(newAssignments);
            }
        }
    }

    /**
     * Ensures a newly onboarded user receives an initial active role assignment matching their membership role.
     */
    @Transactional
    public void assignInitialRoleOnOnboarding(Organization organization, User user, MembershipRole membershipRole, User actor) {
        ensureStandardRolesSeeded(organization, actor);
        List<UserRoleAssignment> existing = userRoleAssignmentRepository.findActiveByOrganizationIdAndUserId(
                organization.getId(), user.getId());
        if (!existing.isEmpty()) {
            return;
        }
        String code = switch (membershipRole != null ? membershipRole : MembershipRole.MEMBER) {
            case OWNER -> PermissionCatalogRegistry.ROLE_CODE_OWNER;
            case ADMIN -> PermissionCatalogRegistry.ROLE_CODE_ADMIN;
            case MANAGER -> PermissionCatalogRegistry.ROLE_CODE_TEAM_LEAD;
            case MEMBER -> PermissionCatalogRegistry.ROLE_CODE_EMPLOYEE;
        };
        OrgRole role = orgRoleRepository.findByOrganizationIdAndCodeIgnoreCase(organization.getId(), code)
                .orElseGet(() -> orgRoleRepository.findByOrganizationIdAndCodeIgnoreCase(
                                organization.getId(), PermissionCatalogRegistry.ROLE_CODE_EMPLOYEE)
                        .orElse(null));
        if (role != null) {
            userRoleAssignmentRepository.save(UserRoleAssignment.builder()
                    .id(UUID.randomUUID())
                    .organization(organization)
                    .user(user)
                    .role(role)
                    .assignedBy(actor)
                    .assignedAt(Instant.now())
                    .effectiveFrom(Instant.now())
                    .status(STATUS_ACTIVE)
                    .build());
        }
    }

    public void assignSpecificRoleOnOnboarding(
            Organization organization, User user, OrgRole specificRole, MembershipRole fallbackRole, User actor) {
        if (specificRole == null || !STATUS_ACTIVE.equalsIgnoreCase(specificRole.getStatus())
                || specificRole.getOrganization() == null
                || !organization.getId().equals(specificRole.getOrganization().getId())) {
            assignInitialRoleOnOnboarding(organization, user, fallbackRole, actor);
            return;
        }
        ensureStandardRolesSeeded(organization, actor);
        List<UserRoleAssignment> existing = userRoleAssignmentRepository.findActiveByOrganizationIdAndUserId(
                organization.getId(), user.getId());
        if (!existing.isEmpty()) {
            return;
        }
        userRoleAssignmentRepository.save(UserRoleAssignment.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .user(user)
                .role(specificRole)
                .assignedBy(actor)
                .assignedAt(Instant.now())
                .effectiveFrom(Instant.now())
                .status(STATUS_ACTIVE)
                .build());
    }

    @Transactional
    public RoleListResponseDto listRoles(String filter, String search) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        ensureStandardRolesSeeded(org, ctx.user());

        UUID orgId = org.getId();
        List<OrgRole> allRoles = orgRoleRepository.findByOrganizationIdOrderBySortOrderAscNameAsc(orgId);
        List<UUID> roleIds = allRoles.stream().map(OrgRole::getId).toList();

        Map<UUID, Long> permCounts = new HashMap<>();
        if (!roleIds.isEmpty()) {
            for (OrgRolePermission p : orgRolePermissionRepository.findByRoleIdIn(roleIds)) {
                permCounts.merge(p.getRole().getId(), 1L, Long::sum);
            }
        }

        Map<UUID, Long> userCounts = new HashMap<>();
        for (UserRoleAssignment a : userRoleAssignmentRepository.findByOrganizationIdAndStatus(orgId, STATUS_ACTIVE)) {
            userCounts.merge(a.getRole().getId(), 1L, Long::sum);
        }

        int activeAllCount = 0;
        int systemCount = 0;
        int customCount = 0;
        int archivedCount = 0;
        for (OrgRole r : allRoles) {
            if (STATUS_ARCHIVED.equalsIgnoreCase(r.getStatus())) {
                archivedCount++;
            } else {
                activeAllCount++;
                if (TYPE_SYSTEM.equalsIgnoreCase(r.getRoleType())) {
                    systemCount++;
                } else {
                    customCount++;
                }
            }
        }

        boolean canManage = canActorManageRoles(ctx);
        String normFilter = filter == null ? "ALL" : filter.trim().toUpperCase(Locale.ROOT);
        String normSearch = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);

        List<RoleSummaryDto> filtered = allRoles.stream()
                .filter(r -> switch (normFilter) {
                    case "SYSTEM" -> !STATUS_ARCHIVED.equalsIgnoreCase(r.getStatus()) && TYPE_SYSTEM.equalsIgnoreCase(r.getRoleType());
                    case "CUSTOM" -> !STATUS_ARCHIVED.equalsIgnoreCase(r.getStatus()) && TYPE_CUSTOM.equalsIgnoreCase(r.getRoleType());
                    case "ARCHIVED" -> STATUS_ARCHIVED.equalsIgnoreCase(r.getStatus());
                    default -> !STATUS_ARCHIVED.equalsIgnoreCase(r.getStatus());
                })
                .filter(r -> normSearch.isEmpty()
                        || r.getName().toLowerCase(Locale.ROOT).contains(normSearch)
                        || r.getDescription().toLowerCase(Locale.ROOT).contains(normSearch)
                        || r.getCode().toLowerCase(Locale.ROOT).contains(normSearch))
                .map(r -> toSummaryDto(r, userCounts.getOrDefault(r.getId(), 0L), permCounts.getOrDefault(r.getId(), 0L), canManage, ctx))
                .toList();

        return RoleListResponseDto.builder()
                .totalCount(allRoles.size())
                .allCount(activeAllCount)
                .systemCount(systemCount)
                .customCount(customCount)
                .archivedCount(archivedCount)
                .canCreateRole(canManage)
                .canManageRoles(canManage)
                .canAssignRoles(canManage)
                .roles(filtered)
                .build();
    }

    @Transactional
    public List<PermissionCatalogGroupDto> getPermissionCatalog() {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        ensureStandardRolesSeeded(ctx.organization(), ctx.user());
        return buildGroupedPermissions(Set.of());
    }

    @Transactional
    public RoleDetailDto getRoleDetail(UUID roleId) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        ensureStandardRolesSeeded(ctx.organization(), ctx.user());

        OrgRole role = requireOrgRole(ctx.organization().getId(), roleId);
        List<OrgRolePermission> rolePerms = orgRolePermissionRepository.findByRoleId(role.getId());
        Set<String> enabledCodes = rolePerms.stream()
                .map(OrgRolePermission::getPermissionCode)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        List<AssignedUserRoleDto> assignedUsers = buildAssignedUsersList(ctx.organization().getId(), role.getId());
        List<RoleScopeItemDto> scopeAssignments = buildScopeAssignmentsList(ctx.organization().getId(), role);
        List<RoleHistoryItemDto> history = roleChangeHistoryRepository.findDetailedByRoleIdOrderByCreatedAtDesc(role.getId())
                .stream()
                .map(h -> RoleHistoryItemDto.builder()
                        .id(h.getId())
                        .actionType(h.getActionType())
                        .actorName(h.getActor() != null ? h.getActor().getFullName() : "BRICK System")
                        .actorEmail(h.getActor() != null ? h.getActor().getEmail() : null)
                        .previousSummary(h.getPreviousSummary())
                        .newSummary(h.getNewSummary())
                        .permissionsAdded(h.getPermissionsAdded())
                        .permissionsRemoved(h.getPermissionsRemoved())
                        .affectedUserCount(h.getAffectedUserCount())
                        .reason(h.getReason())
                        .createdAt(h.getCreatedAt())
                        .build())
                .toList();

        boolean canManage = canActorManageRoles(ctx);
        RoleSummaryDto summary = toSummaryDto(role, assignedUsers.size(), enabledCodes.size(), canManage, ctx);

        return RoleDetailDto.builder()
                .role(summary)
                .createdByName(role.getCreatedBy() != null ? role.getCreatedBy().getFullName() : "BRICK System")
                .updatedByName(role.getUpdatedBy() != null ? role.getUpdatedBy().getFullName() : "BRICK System")
                .permissionGroups(buildGroupedPermissions(enabledCodes))
                .enabledPermissionCodes(List.copyOf(enabledCodes))
                .assignedUsers(assignedUsers)
                .scopeAssignments(scopeAssignments)
                .history(history)
                .build();
    }

    @Transactional
    public List<PermissionCatalogGroupDto> getRolePermissions(UUID roleId) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        ensureStandardRolesSeeded(ctx.organization(), ctx.user());
        OrgRole role = requireOrgRole(ctx.organization().getId(), roleId);
        Set<String> enabledCodes = orgRolePermissionRepository.findByRoleId(role.getId()).stream()
                .map(OrgRolePermission::getPermissionCode)
                .collect(Collectors.toSet());
        return buildGroupedPermissions(enabledCodes);
    }

    @Transactional
    public List<AssignedUserRoleDto> getRoleAssignedUsers(UUID roleId) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        ensureStandardRolesSeeded(ctx.organization(), ctx.user());
        OrgRole role = requireOrgRole(ctx.organization().getId(), roleId);
        return buildAssignedUsersList(ctx.organization().getId(), role.getId());
    }

    @Transactional
    public RoleSummaryDto createCustomRole(CreateOrUpdateRoleRequestDto req) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        accessService.requireOrganizationAccountType(ctx.organization(), "Creating custom roles");
        requireCanManageRoles(ctx, "CREATE_ROLE");
        Organization org = ctx.organization();
        ensureStandardRolesSeeded(org, ctx.user());

        String name = requireValidName(req != null ? req.getName() : null);
        String description = requireValidDescription(req != null ? req.getDescription() : null);
        String scope = requireValidScope(req != null ? req.getAccessScope() : null);
        ResolvedOperationalTier tier = resolveOperationalTier(req, null, scope, org, ctx.user(), ctx);

        if (orgRoleRepository.existsByOrganizationIdAndNameIgnoreCase(org.getId(), name)) {
            throw new ConflictException("A role named '" + name + "' already exists in this organization.");
        }

        Set<String> validatedPerms = validateAndResolvePermissions(req != null ? req.getPermissionCodes() : null, ctx);
        validateActorPrivilegeCeiling(validatedPerms, ctx);

        String code = generateUniqueRoleCode(org.getId(), name);
        OrgRole role = orgRoleRepository.save(OrgRole.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .code(code)
                .name(name)
                .description(description)
                .roleType(TYPE_CUSTOM)
                .accessLevel(tier.accessLevel())
                .operationalTierType(tier.operationalTierType())
                .customTierId(tier.customTierId())
                .customTierName(tier.customTierName())
                .customTierDescription(tier.customTierDescription())
                .referenceLevel(tier.referenceLevel())
                .hierarchyPosition(tier.hierarchyPosition())
                .accessScope(scope)
                .isProtected(false)
                .colorHex(normalizeColor(req != null ? req.getColorHex() : null, "#6366F1"))
                .iconName(normalizeIcon(req != null ? req.getIconName() : null, "sparkles"))
                .status(STATUS_ACTIVE)
                .sortOrder(100)
                .createdBy(ctx.user())
                .updatedBy(ctx.user())
                .build());

        saveRolePermissions(role, validatedPerms);
        saveRoleScopeAssignments(org.getId(), role, scope, req != null ? req.getScopeResourceIds() : null);

        roleChangeHistoryRepository.save(RoleChangeHistory.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .role(role)
                .actor(ctx.user())
                .actionType("CREATED")
                .newSummary("Created custom role '" + name + "' with scope " + scope + " and " + validatedPerms.size() + " permissions.")
                .permissionsAdded(String.join(", ", validatedPerms))
                .affectedUserCount(0)
                .reason(trimToNull(req != null ? req.getReason() : null))
                .build());

        auditLogService.record(org, ctx.user(), ctx.role(), "ROLE_CREATED", "ORG_ROLE", role.getId(),
                null, Map.of("name", name, "code", code, "scope", scope, "permissions", validatedPerms),
                "Created custom role " + name);

        return toSummaryDto(role, 0L, validatedPerms.size(), true, ctx);
    }

    @Transactional(readOnly = true)
    public RoleEditPreviewDto previewRoleEdit(UUID roleId, CreateOrUpdateRoleRequestDto req) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        requireCanManageRoles(ctx, "PREVIEW_ROLE_EDIT");

        OrgRole role = requireOrgRole(ctx.organization().getId(), roleId);
        Set<String> currentPerms = orgRolePermissionRepository.findByRoleId(role.getId()).stream()
                .map(OrgRolePermission::getPermissionCode)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        List<String> requestedRaw = req != null && req.getPermissionCodes() != null ? req.getPermissionCodes() : List.of();
        Set<String> requestedNorm = requestedRaw.stream()
                .filter(Objects::nonNull)
                .map(c -> c.trim().toUpperCase(Locale.ROOT))
                .filter(c -> !c.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));

        List<String> dependencyWarnings = new ArrayList<>();
        for (String code : requestedNorm) {
            Optional<PermissionSpec> spec = PermissionCatalogRegistry.findPermission(code);
            if (spec.isPresent() && spec.get().getDependsOnCode() != null
                    && !requestedNorm.contains(spec.get().getDependsOnCode())) {
                dependencyWarnings.add(code + " requires " + spec.get().getDependsOnCode());
            }
        }

        List<String> added = requestedNorm.stream().filter(c -> !currentPerms.contains(c)).toList();
        List<String> removed = currentPerms.stream().filter(c -> !requestedNorm.contains(c)).toList();
        List<String> highRiskAdded = added.stream()
                .filter(c -> PermissionCatalogRegistry.findPermission(c)
                        .map(s -> "HIGH".equals(s.getRiskLevel()) || "CRITICAL".equals(s.getRiskLevel()))
                        .orElse(false))
                .toList();

        long affectedUsers = userRoleAssignmentRepository.countByRoleIdAndStatus(role.getId(), STATUS_ACTIVE);
        String proposedScope = req != null && req.getAccessScope() != null && !req.getAccessScope().isBlank()
                ? req.getAccessScope().trim().toUpperCase(Locale.ROOT)
                : role.getAccessScope();

        return RoleEditPreviewDto.builder()
                .roleId(role.getId())
                .roleName(role.getName())
                .currentScope(role.getAccessScope())
                .proposedScope(proposedScope)
                .affectedUserCount(affectedUsers)
                .permissionsAdded(added)
                .permissionsRemoved(removed)
                .dependencyWarnings(dependencyWarnings)
                .highRiskPermissionsAdded(highRiskAdded)
                .build();
    }

    @Transactional
    public RoleSummaryDto updateCustomRole(UUID roleId, CreateOrUpdateRoleRequestDto req) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        accessService.requireOrganizationAccountType(ctx.organization(), "Updating custom roles");
        requireCanManageRoles(ctx, "UPDATE_ROLE");
        Organization org = ctx.organization();

        OrgRole role = requireOrgRole(org.getId(), roleId);
        if (Boolean.TRUE.equals(role.getIsProtected()) || TYPE_SYSTEM.equalsIgnoreCase(role.getRoleType())) {
            throw new ForbiddenException("Protected system roles cannot be modified directly. Duplicate the role to create a customized variant.");
        }
        if (STATUS_ARCHIVED.equalsIgnoreCase(role.getStatus())) {
            throw new ConflictException("Archived roles cannot be edited. Restore the role first.");
        }

        String newName = requireValidName(req != null ? req.getName() : role.getName());
        String newDesc = requireValidDescription(req != null ? req.getDescription() : role.getDescription());
        String newScope = requireValidScope(req != null && req.getAccessScope() != null ? req.getAccessScope() : role.getAccessScope());
        ResolvedOperationalTier newTier = resolveOperationalTier(req, role, newScope, org, ctx.user(), ctx);

        if (orgRoleRepository.existsByOrganizationIdAndNameIgnoreCaseAndIdNot(org.getId(), newName, role.getId())) {
            throw new ConflictException("A role named '" + newName + "' already exists in this organization.");
        }

        Set<String> newPerms = validateAndResolvePermissions(req != null ? req.getPermissionCodes() : null, ctx);
        validateActorPrivilegeCeiling(newPerms, ctx);

        Set<String> oldPerms = orgRolePermissionRepository.findByRoleId(role.getId()).stream()
                .map(OrgRolePermission::getPermissionCode)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        List<String> added = newPerms.stream().filter(c -> !oldPerms.contains(c)).toList();
        List<String> removed = oldPerms.stream().filter(c -> !newPerms.contains(c)).toList();

        String previousSummary = role.getName() + " (" + role.getAccessScope() + ", " + oldPerms.size() + " permissions)";

        role.setName(newName);
        role.setDescription(newDesc);
        role.setAccessScope(newScope);
        role.setAccessLevel(newTier.accessLevel());
        role.setOperationalTierType(newTier.operationalTierType());
        role.setCustomTierId(newTier.customTierId());
        role.setCustomTierName(newTier.customTierName());
        role.setCustomTierDescription(newTier.customTierDescription());
        role.setReferenceLevel(newTier.referenceLevel());
        role.setHierarchyPosition(newTier.hierarchyPosition());
        if (req != null && req.getColorHex() != null && !req.getColorHex().isBlank()) {
            role.setColorHex(normalizeColor(req.getColorHex(), role.getColorHex()));
        }
        if (req != null && req.getIconName() != null && !req.getIconName().isBlank()) {
            role.setIconName(normalizeIcon(req.getIconName(), role.getIconName()));
        }
        role.setUpdatedBy(ctx.user());
        role = orgRoleRepository.save(role);

        // Preserve all existing employee tasks, projects, memberships, and work history — update only role capability mappings.
        orgRolePermissionRepository.deleteByRoleId(role.getId());
        orgRolePermissionRepository.flush();
        saveRolePermissions(role, newPerms);

        roleScopeAssignmentRepository.deleteByRoleId(role.getId());
        roleScopeAssignmentRepository.flush();
        saveRoleScopeAssignments(org.getId(), role, newScope, req != null ? req.getScopeResourceIds() : null);

        long affectedUsers = userRoleAssignmentRepository.countByRoleIdAndStatus(role.getId(), STATUS_ACTIVE);
        String newSummary = newName + " (" + newScope + ", " + newPerms.size() + " permissions)";

        roleChangeHistoryRepository.save(RoleChangeHistory.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .role(role)
                .actor(ctx.user())
                .actionType("UPDATED")
                .previousSummary(previousSummary)
                .newSummary(newSummary)
                .permissionsAdded(String.join(", ", added))
                .permissionsRemoved(String.join(", ", removed))
                .affectedUserCount((int) affectedUsers)
                .reason(trimToNull(req != null ? req.getReason() : null))
                .build());

        auditLogService.record(org, ctx.user(), ctx.role(), "ROLE_UPDATED", "ORG_ROLE", role.getId(),
                Map.of("summary", previousSummary, "permissions", oldPerms),
                Map.of("summary", newSummary, "permissions", newPerms, "affectedUsers", affectedUsers),
                trimToNull(req != null ? req.getReason() : "Updated custom role " + newName));

        return toSummaryDto(role, affectedUsers, newPerms.size(), true, ctx);
    }

    @Transactional
    public RoleSummaryDto duplicateRole(UUID sourceRoleId, DuplicateRoleRequestDto req) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        accessService.requireOrganizationAccountType(ctx.organization(), "Duplicating roles");
        requireCanManageRoles(ctx, "DUPLICATE_ROLE");
        Organization org = ctx.organization();

        OrgRole source = requireOrgRole(org.getId(), sourceRoleId);
        Set<String> sourcePerms = orgRolePermissionRepository.findByRoleId(source.getId()).stream()
                .map(OrgRolePermission::getPermissionCode)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        // Non-Owner cannot duplicate a role carrying Owner-exclusive system permissions without stripping/blocking escalation
        if (ctx.role() != MembershipRole.OWNER) {
            sourcePerms = sourcePerms.stream()
                    .filter(code -> PermissionCatalogRegistry.findPermission(code)
                            .map(spec -> !spec.isSystemPermission() || !"SECURITY_SESSION_MANAGE".equals(code))
                            .orElse(true))
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            validateActorPrivilegeCeiling(sourcePerms, ctx);
        }

        String requestedName = req != null && req.getName() != null && !req.getName().isBlank()
                ? req.getName().trim()
                : generateUniqueCopyName(org.getId(), source.getName());
        if (orgRoleRepository.existsByOrganizationIdAndNameIgnoreCase(org.getId(), requestedName)) {
            throw new ConflictException("A role named '" + requestedName + "' already exists in this organization.");
        }

        String description = req != null && req.getDescription() != null && !req.getDescription().isBlank()
                ? req.getDescription().trim()
                : source.getDescription();
        String scope = req != null && req.getAccessScope() != null && !req.getAccessScope().isBlank()
                ? requireValidScope(req.getAccessScope())
                : source.getAccessScope();

        boolean isCustomTier = TIER_TYPE_CUSTOM.equalsIgnoreCase(source.getOperationalTierType());
        Integer cappedLevel = isCustomTier ? null : (source.getAccessLevel() != null ? Math.min(source.getAccessLevel(), ctx.role() == MembershipRole.OWNER ? 4 : 3) : 2);
        String code = generateUniqueRoleCode(org.getId(), requestedName);

        OrgRole copy = orgRoleRepository.save(OrgRole.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .code(code)
                .name(requestedName)
                .description(description)
                .roleType(TYPE_CUSTOM)
                .accessLevel(cappedLevel)
                .operationalTierType(isCustomTier ? TIER_TYPE_CUSTOM : TIER_TYPE_PREDEFINED)
                .customTierId(isCustomTier ? source.getCustomTierId() : null)
                .customTierName(isCustomTier ? source.getCustomTierName() : null)
                .customTierDescription(isCustomTier ? source.getCustomTierDescription() : null)
                .referenceLevel(isCustomTier ? source.getReferenceLevel() : null)
                .hierarchyPosition(isCustomTier ? source.getHierarchyPosition() : null)
                .accessScope(scope)
                .isProtected(false)
                .colorHex(normalizeColor(req != null ? req.getColorHex() : source.getColorHex(), "#6366F1"))
                .iconName(normalizeIcon(req != null ? req.getIconName() : source.getIconName(), "copy"))
                .status(STATUS_ACTIVE)
                .sortOrder(100)
                .createdBy(ctx.user())
                .updatedBy(ctx.user())
                .build());

        saveRolePermissions(copy, sourcePerms);

        roleChangeHistoryRepository.save(RoleChangeHistory.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .role(copy)
                .actor(ctx.user())
                .actionType("DUPLICATED")
                .previousSummary("Duplicated from " + source.getName() + " (" + source.getCode() + ")")
                .newSummary("Created custom role '" + requestedName + "' with " + sourcePerms.size() + " copied permissions.")
                .permissionsAdded(String.join(", ", sourcePerms))
                .affectedUserCount(0)
                .reason("Duplicated from role " + source.getName())
                .build());

        auditLogService.record(org, ctx.user(), ctx.role(), "ROLE_DUPLICATED", "ORG_ROLE", copy.getId(),
                Map.of("sourceRoleId", source.getId(), "sourceName", source.getName()),
                Map.of("newRoleId", copy.getId(), "newName", copy.getName()),
                "Duplicated role " + source.getName() + " as " + copy.getName());

        return toSummaryDto(copy, 0L, sourcePerms.size(), true, ctx);
    }

    @Transactional
    public RoleSummaryDto archiveRole(UUID roleId, ArchiveRoleRequestDto req) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        accessService.requireOrganizationAccountType(ctx.organization(), "Archiving roles");
        requireCanManageRoles(ctx, "ARCHIVE_ROLE");
        Organization org = ctx.organization();

        OrgRole role = requireOrgRole(org.getId(), roleId);
        if (Boolean.TRUE.equals(role.getIsProtected()) || TYPE_SYSTEM.equalsIgnoreCase(role.getRoleType())) {
            throw new ForbiddenException("System roles cannot be archived.");
        }
        if (STATUS_ARCHIVED.equalsIgnoreCase(role.getStatus())) {
            throw new ConflictException("Role '" + role.getName() + "' is already archived.");
        }

        long activeUsers = userRoleAssignmentRepository.countByRoleIdAndStatus(role.getId(), STATUS_ACTIVE);
        if (activeUsers > 0) {
            throw new ConflictException("Reassign all " + activeUsers + " active employee(s) before archiving role '" + role.getName() + "'.");
        }

        role.setStatus(STATUS_ARCHIVED);
        role.setArchivedAt(Instant.now());
        role.setUpdatedBy(ctx.user());
        role = orgRoleRepository.save(role);

        String reason = trimToNull(req != null ? req.getReason() : null);
        roleChangeHistoryRepository.save(RoleChangeHistory.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .role(role)
                .actor(ctx.user())
                .actionType("ARCHIVED")
                .previousSummary("ACTIVE")
                .newSummary("ARCHIVED")
                .affectedUserCount(0)
                .reason(reason != null ? reason : "Role archived by administrator")
                .build());

        auditLogService.record(org, ctx.user(), ctx.role(), "ROLE_ARCHIVED", "ORG_ROLE", role.getId(),
                Map.of("status", STATUS_ACTIVE), Map.of("status", STATUS_ARCHIVED),
                reason != null ? reason : "Archived custom role " + role.getName());

        long permCount = orgRolePermissionRepository.countByRoleId(role.getId());
        return toSummaryDto(role, 0L, permCount, true, ctx);
    }

    @Transactional
    public RoleSummaryDto restoreRole(UUID roleId) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        accessService.requireOrganizationAccountType(ctx.organization(), "Restoring roles");
        requireCanManageRoles(ctx, "RESTORE_ROLE");
        Organization org = ctx.organization();

        OrgRole role = requireOrgRole(org.getId(), roleId);
        if (!STATUS_ARCHIVED.equalsIgnoreCase(role.getStatus())) {
            throw new ConflictException("Role '" + role.getName() + "' is already active.");
        }

        role.setStatus(STATUS_ACTIVE);
        role.setArchivedAt(null);
        role.setUpdatedBy(ctx.user());
        role = orgRoleRepository.save(role);

        roleChangeHistoryRepository.save(RoleChangeHistory.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .role(role)
                .actor(ctx.user())
                .actionType("RESTORED")
                .previousSummary("ARCHIVED")
                .newSummary("ACTIVE")
                .affectedUserCount(0)
                .reason("Restored from archive")
                .build());

        auditLogService.record(org, ctx.user(), ctx.role(), "ROLE_RESTORED", "ORG_ROLE", role.getId(),
                Map.of("status", STATUS_ARCHIVED), Map.of("status", STATUS_ACTIVE),
                "Restored custom role " + role.getName());

        long permCount = orgRolePermissionRepository.countByRoleId(role.getId());
        return toSummaryDto(role, 0L, permCount, true, ctx);
    }

    @Transactional
    public EffectivePermissionsDto assignUserRole(UUID targetUserId, AssignUserRoleRequestDto req) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        accessService.requireOrganizationAccountType(ctx.organization(), "Assigning user roles");
        requireCanManageRoles(ctx, "ASSIGN_USER_ROLE");
        Organization org = ctx.organization();
        ensureStandardRolesSeeded(org, ctx.user());

        if (req == null || req.getRoleId() == null) {
            throw new BadRequestException("target roleId is required.");
        }

        OrganizationMembership targetMembership = membershipRepository.findByOrganizationIdAndUserId(org.getId(), targetUserId)
                .filter(m -> m.getStatus() == MembershipStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Active organization member not found."));

        OrgRole newRole = requireOrgRole(org.getId(), req.getRoleId());
        if (STATUS_ARCHIVED.equalsIgnoreCase(newRole.getStatus())) {
            throw new ConflictException("Cannot assign an archived role.");
        }

        // Prevent privilege escalation or tampering with Owner role
        if (PermissionCatalogRegistry.ROLE_CODE_OWNER.equalsIgnoreCase(newRole.getCode()) && ctx.role() != MembershipRole.OWNER) {
            auditLogService.recordSecurityDenial(org, ctx.user(), ctx.role(),
                    "ROLE_ASSIGNMENT_DENIED", "USER_ROLE", targetUserId,
                    "Non-owner attempted to assign Organization Owner role");
            throw new ForbiddenException("Only the Organization Owner can assign Owner authority.");
        }
        if (targetMembership.getRole() == MembershipRole.OWNER && ctx.role() != MembershipRole.OWNER) {
            auditLogService.recordSecurityDenial(org, ctx.user(), ctx.role(),
                    "ROLE_ASSIGNMENT_DENIED", "USER_ROLE", targetUserId,
                    "Non-owner attempted to modify the Organization Owner's role");
            throw new ForbiddenException("Only an Organization Owner can modify the Organization Owner's role assignment.");
        }
        if (targetMembership.getRole() == MembershipRole.OWNER
                && !PermissionCatalogRegistry.ROLE_CODE_OWNER.equalsIgnoreCase(newRole.getCode())) {
            long activeOwnerCount = membershipRepository.findByOrganizationIdAndStatusWithUser(org.getId(), MembershipStatus.ACTIVE)
                    .stream().filter(m -> m.getRole() == MembershipRole.OWNER).count();
            if (activeOwnerCount <= 1) {
                throw new ConflictException("Cannot reassign the sole active Organization Owner without transferring ownership first.");
            }
        }

        Set<String> newRolePerms = orgRolePermissionRepository.findByRoleId(newRole.getId()).stream()
                .map(OrgRolePermission::getPermissionCode)
                .collect(Collectors.toSet());
        if (ctx.role() != MembershipRole.OWNER) {
            validateActorPrivilegeCeiling(newRolePerms, ctx);
        }

        List<UserRoleAssignment> currentActive = userRoleAssignmentRepository.findActiveByOrganizationIdAndUserId(
                org.getId(), targetUserId);
        String previousRoleName = currentActive.isEmpty() ? targetMembership.getRole().name() : currentActive.get(0).getRole().getName();
        Instant now = Instant.now();
        for (UserRoleAssignment active : currentActive) {
            active.setStatus(STATUS_ENDED);
            active.setEffectiveUntil(now);
        }
        if (!currentActive.isEmpty()) {
            userRoleAssignmentRepository.saveAll(currentActive);
        }

        User targetUser = targetMembership.getUser();
        userRoleAssignmentRepository.save(UserRoleAssignment.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .user(targetUser)
                .role(newRole)
                .assignedBy(ctx.user())
                .assignedAt(now)
                .effectiveFrom(now)
                .status(STATUS_ACTIVE)
                .build());

        // Sync underlying organization membership tier safely for standard roles
        MembershipRole syncedOrgRole = syncMembershipRoleForAssignedRole(targetMembership, newRole);
        if (syncedOrgRole != targetMembership.getRole()) {
            targetMembership.setRole(syncedOrgRole);
            membershipRepository.save(targetMembership);
        }

        String reason = trimToNull(req.getReason());
        roleChangeHistoryRepository.save(RoleChangeHistory.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .role(newRole)
                .actor(ctx.user())
                .actionType("USER_ASSIGNED")
                .previousSummary(targetUser.getFullName() + " previously held role: " + previousRoleName)
                .newSummary("Assigned " + targetUser.getFullName() + " to role " + newRole.getName())
                .affectedUserCount(1)
                .reason(reason != null ? reason : "Role assignment updated")
                .build());

        auditLogService.record(org, ctx.user(), ctx.role(), "USER_ROLE_ASSIGNED", "USER", targetUserId,
                Map.of("roleName", previousRoleName),
                Map.of("roleId", newRole.getId(), "roleName", newRole.getName(), "roleCode", newRole.getCode()),
                reason != null ? reason : "Assigned role " + newRole.getName() + " to " + targetUser.getFullName());

        return buildEffectivePermissionsDto(org, targetUser, newRole, newRolePerms);
    }

    @Transactional
    public EffectivePermissionsDto getUserEffectivePermissions(UUID targetUserId) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        ensureStandardRolesSeeded(org, ctx.user());

        boolean isSelf = ctx.user().getId().equals(targetUserId);
        if (!isSelf && !canActorManageRoles(ctx) && ctx.role() != MembershipRole.OWNER && ctx.role() != MembershipRole.ADMIN) {
            throw new ForbiddenException("You do not have permission to inspect another employee's effective permissions.");
        }

        OrganizationMembership targetMembership = membershipRepository.findByOrganizationIdAndUserId(org.getId(), targetUserId)
                .filter(m -> m.getStatus() == MembershipStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Active organization member not found."));

        OrgRole role = resolveActiveRoleForUser(org, targetUserId, targetMembership.getRole());
        Set<String> perms = orgRolePermissionRepository.findByRoleId(role.getId()).stream()
                .map(OrgRolePermission::getPermissionCode)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        return buildEffectivePermissionsDto(org, targetMembership.getUser(), role, perms);
    }

    // -------------------------------------------------------------------------
    // Internal helpers
    // -------------------------------------------------------------------------

    private OrgRole resolveActiveRoleForUser(Organization org, UUID userId, MembershipRole fallbackRole) {
        Optional<UserRoleAssignment> assignOpt = userRoleAssignmentRepository
                .findFirstByOrganizationIdAndUserIdAndStatusOrderByAssignedAtDesc(org.getId(), userId, STATUS_ACTIVE);
        if (assignOpt.isPresent()) {
            return assignOpt.get().getRole();
        }
        Employee emp = employeeRepository.findByOrganizationIdAndUserId(org.getId(), userId).orElse(null);
        String code = resolveDefaultRoleCode(org.getId(), fallbackRole, emp);
        return orgRoleRepository.findByOrganizationIdAndCodeIgnoreCase(org.getId(), code)
                .orElseGet(() -> orgRoleRepository.findByOrganizationIdAndCodeIgnoreCase(
                                org.getId(), PermissionCatalogRegistry.ROLE_CODE_EMPLOYEE)
                        .orElseThrow(() -> new ResourceNotFoundException("Standard role catalog not initialized.")));
    }

    private String resolveDefaultRoleCode(UUID orgId, MembershipRole membershipRole, Employee employee) {
        if (membershipRole == MembershipRole.OWNER) {
            return PermissionCatalogRegistry.ROLE_CODE_OWNER;
        }
        if (membershipRole == MembershipRole.ADMIN) {
            return PermissionCatalogRegistry.ROLE_CODE_ADMIN;
        }
        if (employee != null) {
            List<DepartmentHeadAssignment> deptHeads = departmentHeadAssignmentRepository
                    .findActiveByOrganizationIdAndEmployeeId(orgId, employee.getId());
            if (!deptHeads.isEmpty()) {
                return PermissionCatalogRegistry.ROLE_CODE_DEPARTMENT_HEAD;
            }
            List<TeamLeadAssignment> teamLeads = teamLeadAssignmentRepository
                    .findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(orgId, employee.getId());
            if (!teamLeads.isEmpty()) {
                return PermissionCatalogRegistry.ROLE_CODE_TEAM_LEAD;
            }
        }
        if (membershipRole == MembershipRole.MANAGER) {
            return PermissionCatalogRegistry.ROLE_CODE_TEAM_LEAD;
        }
        return PermissionCatalogRegistry.ROLE_CODE_EMPLOYEE;
    }

    private MembershipRole syncMembershipRoleForAssignedRole(OrganizationMembership existing, OrgRole newRole) {
        String code = newRole.getCode() != null ? newRole.getCode().toUpperCase(Locale.ROOT) : "";
        if (PermissionCatalogRegistry.ROLE_CODE_OWNER.equals(code)) {
            return MembershipRole.OWNER;
        }
        if (PermissionCatalogRegistry.ROLE_CODE_ADMIN.equals(code)) {
            return MembershipRole.ADMIN;
        }
        if (PermissionCatalogRegistry.ROLE_CODE_DEPARTMENT_HEAD.equals(code)
                || PermissionCatalogRegistry.ROLE_CODE_TEAM_LEAD.equals(code)) {
            return existing.getRole() == MembershipRole.OWNER ? MembershipRole.OWNER : MembershipRole.MANAGER;
        }
        if (PermissionCatalogRegistry.ROLE_CODE_EMPLOYEE.equals(code)) {
            return existing.getRole() == MembershipRole.OWNER ? MembershipRole.OWNER : MembershipRole.MEMBER;
        }
        // Custom role preserves Member unless escalated; keep OWNER intact
        return existing.getRole() == MembershipRole.OWNER ? MembershipRole.OWNER
                : (existing.getRole() == MembershipRole.ADMIN ? MembershipRole.MEMBER : existing.getRole());
    }

    private boolean canActorManageRoles(OrganizationAccessService.AccessContext ctx) {
        if (ctx.role() == MembershipRole.OWNER || ctx.role() == MembershipRole.ADMIN) {
            return true;
        }
        Optional<UserRoleAssignment> assignOpt = userRoleAssignmentRepository
                .findFirstByOrganizationIdAndUserIdAndStatusOrderByAssignedAtDesc(
                        ctx.organization().getId(), ctx.user().getId(), STATUS_ACTIVE);
        if (assignOpt.isPresent()) {
            return orgRolePermissionRepository.findByRoleId(assignOpt.get().getRole().getId()).stream()
                    .anyMatch(p -> "ROLE_MANAGE".equals(p.getPermissionCode()));
        }
        return false;
    }

    private void requireCanManageRoles(OrganizationAccessService.AccessContext ctx, String action) {
        if (!canActorManageRoles(ctx)) {
            auditLogService.recordSecurityDenial(ctx.organization(), ctx.user(), ctx.role(),
                    action + "_DENIED", "ORG_ROLE", null,
                    "User attempted privileged role management action without ROLE_MANAGE authority");
            throw new ForbiddenException("You do not have permission to manage workspace roles or permissions.");
        }
    }

    private void validateActorPrivilegeCeiling(Set<String> requestedPerms, OrganizationAccessService.AccessContext ctx) {
        if (ctx.role() == MembershipRole.OWNER) {
            return;
        }
        Set<String> actorPerms = orgRolePermissionRepository
                .findByRoleId(resolveActiveRoleForUser(ctx.organization(), ctx.user().getId(), ctx.role()).getId())
                .stream()
                .map(OrgRolePermission::getPermissionCode)
                .collect(Collectors.toSet());

        if (ctx.role() == MembershipRole.ADMIN) {
            // Admin inherits Level 4 capabilities; block Owner-only system governance unless explicitly held
            for (String code : requestedPerms) {
                Optional<PermissionSpec> spec = PermissionCatalogRegistry.findPermission(code);
                if (spec.isPresent() && spec.get().isSystemPermission() && !actorPerms.contains(code)) {
                    auditLogService.recordSecurityDenial(ctx.organization(), ctx.user(), ctx.role(),
                            "PRIVILEGE_ESCALATION_BLOCKED", "ORG_ROLE", null,
                            "Actor attempted to grant restricted system permission: " + code);
                    throw new ForbiddenException("You cannot grant system permission '" + code + "' because your role does not hold it.");
                }
            }
            return;
        }

        for (String code : requestedPerms) {
            if (!actorPerms.contains(code)) {
                auditLogService.recordSecurityDenial(ctx.organization(), ctx.user(), ctx.role(),
                        "PRIVILEGE_ESCALATION_BLOCKED", "ORG_ROLE", null,
                        "Actor attempted to grant permission above own authority: " + code);
                throw new ForbiddenException("Privilege escalation blocked: you cannot grant permission '" + code + "' that you do not hold.");
            }
        }
    }

    private Set<String> validateAndResolvePermissions(List<String> rawCodes, OrganizationAccessService.AccessContext ctx) {
        if (rawCodes == null || rawCodes.isEmpty()) {
            throw new BadRequestException("Select at least one permission for the role.");
        }
        Set<String> resolved = new LinkedHashSet<>();
        for (String raw : rawCodes) {
            if (raw == null || raw.isBlank()) continue;
            String code = raw.trim().toUpperCase(Locale.ROOT);
            PermissionCatalogRegistry.findPermission(code)
                    .orElseThrow(() -> new BadRequestException("Unknown permission code: " + code));
            resolved.add(code);
        }
        if (resolved.isEmpty()) {
            throw new BadRequestException("Select at least one permission for the role.");
        }
        // Dependency check
        for (String code : resolved) {
            PermissionSpec spec = PermissionCatalogRegistry.findPermission(code).orElseThrow();
            String dep = spec.getDependsOnCode();
            if (dep != null && !resolved.contains(dep)) {
                throw new BadRequestException("Permission dependency missing: '" + code + "' requires '" + dep + "' to also be enabled.");
            }
        }
        return resolved;
    }

    private void saveRolePermissions(OrgRole role, Set<String> permCodes) {
        List<OrgRolePermission> list = new ArrayList<>();
        for (String code : permCodes) {
            list.add(OrgRolePermission.builder()
                    .id(UUID.randomUUID())
                    .role(role)
                    .permissionCode(code)
                    .build());
        }
        orgRolePermissionRepository.saveAll(list);
    }

    private void saveRoleScopeAssignments(UUID orgId, OrgRole role, String scopeType, List<UUID> resourceIds) {
        if (resourceIds == null || resourceIds.isEmpty()
                || PermissionCatalogRegistry.SCOPE_PERSONAL.equals(scopeType)
                || PermissionCatalogRegistry.SCOPE_ORGANIZATION.equals(scopeType)) {
            roleScopeAssignmentRepository.save(RoleScopeAssignment.builder()
                    .id(UUID.randomUUID())
                    .role(role)
                    .scopeType(scopeType)
                    .scopeResourceId(null)
                    .build());
            return;
        }
        List<RoleScopeAssignment> entries = new ArrayList<>();
        for (UUID resourceId : resourceIds.stream().filter(Objects::nonNull).distinct().toList()) {
            validateScopeResourceBelongsToOrg(orgId, scopeType, resourceId);
            entries.add(RoleScopeAssignment.builder()
                    .id(UUID.randomUUID())
                    .role(role)
                    .scopeType(scopeType)
                    .scopeResourceId(resourceId)
                    .build());
        }
        roleScopeAssignmentRepository.saveAll(entries);
    }

    private void validateScopeResourceBelongsToOrg(UUID orgId, String scopeType, UUID resourceId) {
        switch (scopeType) {
            case PermissionCatalogRegistry.SCOPE_DEPARTMENT -> {
                Department dept = departmentRepository.findById(resourceId)
                        .orElseThrow(() -> new BadRequestException("Selected department does not exist."));
                if (dept.getOrganization() == null || !orgId.equals(dept.getOrganization().getId())) {
                    throw new BadRequestException("Selected department does not belong to this organization.");
                }
            }
            case PermissionCatalogRegistry.SCOPE_ASSIGNED_TEAM -> {
                Team team = teamRepository.findById(resourceId)
                        .orElseThrow(() -> new BadRequestException("Selected team does not exist."));
                if (team.getOrganization() == null || !orgId.equals(team.getOrganization().getId())) {
                    throw new BadRequestException("Selected team does not belong to this organization.");
                }
            }
            case PermissionCatalogRegistry.SCOPE_ASSIGNED_PROJECTS -> {
                Project project = projectRepository.findById(resourceId)
                        .orElseThrow(() -> new BadRequestException("Selected project does not exist."));
                if (project.getOrganization() == null || !orgId.equals(project.getOrganization().getId())) {
                    throw new BadRequestException("Selected project does not belong to this organization.");
                }
            }
            default -> throw new BadRequestException("Scope type " + scopeType + " does not accept specific resource IDs.");
        }
    }

    private List<PermissionCatalogGroupDto> buildGroupedPermissions(Set<String> enabledCodes) {
        Map<String, List<PermissionDefinition>> byModule = new LinkedHashMap<>();
        List<PermissionDefinition> all = permissionDefinitionRepository.findAllByOrderBySortOrderAscCodeAsc();
        for (PermissionDefinition def : all) {
            byModule.computeIfAbsent(def.getModuleName(), k -> new ArrayList<>()).add(def);
        }

        List<PermissionCatalogGroupDto> groups = new ArrayList<>();
        for (Map.Entry<String, List<PermissionDefinition>> entry : byModule.entrySet()) {
            int enabledCount = 0;
            List<PermissionItemDto> items = new ArrayList<>();
            for (PermissionDefinition def : entry.getValue()) {
                boolean enabled = enabledCodes.contains(def.getCode());
                if (enabled) enabledCount++;
                items.add(PermissionItemDto.builder()
                        .code(def.getCode())
                        .moduleName(def.getModuleName())
                        .name(def.getName())
                        .description(def.getDescription())
                        .riskLevel(def.getRiskLevel())
                        .dependsOnCode(def.getDependsOnCode())
                        .systemPermission(def.getIsSystemPermission())
                        .enabled(enabled)
                        .sortOrder(def.getSortOrder())
                        .build());
            }
            groups.add(PermissionCatalogGroupDto.builder()
                    .moduleName(entry.getKey())
                    .totalCount(items.size())
                    .enabledCount(enabledCount)
                    .permissions(items)
                    .build());
        }
        return groups;
    }

    private List<AssignedUserRoleDto> buildAssignedUsersList(UUID orgId, UUID roleId) {
        List<UserRoleAssignment> assignments = userRoleAssignmentRepository.findDetailedByRoleIdAndStatus(roleId, STATUS_ACTIVE);
        if (assignments.isEmpty()) {
            return List.of();
        }
        Map<UUID, Employee> empByUserId = employeeRepository.findByOrganizationIdOrderBySortOrderAscCreatedAtAsc(orgId)
                .stream()
                .filter(e -> e.getUser() != null)
                .collect(Collectors.toMap(e -> e.getUser().getId(), e -> e, (a, b) -> a));
        Map<UUID, MembershipRole> membershipRoleByUserId = membershipRepository
                .findByOrganizationIdAndStatusWithUser(orgId, MembershipStatus.ACTIVE)
                .stream()
                .collect(Collectors.toMap(m -> m.getUser().getId(), OrganizationMembership::getRole, (a, b) -> a));
        Map<UUID, String> teamNameByEmpId = new HashMap<>();
        for (TeamMember tm : teamMemberRepository.findAllActiveByOrganizationId(orgId)) {
            if (tm.getEmployee() != null && tm.getTeam() != null) {
                teamNameByEmpId.merge(tm.getEmployee().getId(), tm.getTeam().getName(), (a, b) -> a + ", " + b);
            }
        }

        List<AssignedUserRoleDto> out = new ArrayList<>();
        for (UserRoleAssignment a : assignments) {
            User u = a.getUser();
            Employee emp = empByUserId.get(u.getId());
            UserProfile profile = userProfileRepository.findByUserId(u.getId()).orElse(null);
            MembershipRole mr = membershipRoleByUserId.getOrDefault(u.getId(), MembershipRole.MEMBER);
            String resolvedTeamName = emp != null ? teamNameByEmpId.getOrDefault(emp.getId(), "Unassigned") : "Unassigned";

            out.add(AssignedUserRoleDto.builder()
                    .userId(u.getId())
                    .employeeId(emp != null ? emp.getId() : null)
                    .fullName(u.getFullName())
                    .email(u.getEmail())
                    .jobTitle(emp != null && emp.getJobTitle() != null ? emp.getJobTitle()
                            : (profile != null ? profile.getJobTitle() : "Team Member"))
                    .departmentName(emp != null && emp.getDepartment() != null ? emp.getDepartment().getName() : "Unassigned")
                    .teamName(resolvedTeamName)
                    .avatarUrl(profile != null ? profile.getAvatarUrl() : null)
                    .organizationRole(mr.name())
                    .assignedByName(a.getAssignedBy() != null ? a.getAssignedBy().getFullName() : "BRICK System")
                    .assignedAt(a.getAssignedAt())
                    .effectiveFrom(a.getEffectiveFrom())
                    .status(a.getStatus())
                    .build());
        }
        return out;
    }

    private List<RoleScopeItemDto> buildScopeAssignmentsList(UUID orgId, OrgRole role) {
        List<RoleScopeAssignment> raw = roleScopeAssignmentRepository.findByRoleIdOrderByCreatedAtAsc(role.getId());
        if (raw.isEmpty()) {
            return List.of(RoleScopeItemDto.builder()
                    .id(role.getId())
                    .scopeType(role.getAccessScope())
                    .scopeResourceId(null)
                    .scopeResourceName(describeDefaultScope(role.getAccessScope()))
                    .build());
        }
        List<RoleScopeItemDto> items = new ArrayList<>();
        for (RoleScopeAssignment s : raw) {
            String name = resolveScopeResourceName(orgId, s.getScopeType(), s.getScopeResourceId());
            items.add(RoleScopeItemDto.builder()
                    .id(s.getId())
                    .scopeType(s.getScopeType())
                    .scopeResourceId(s.getScopeResourceId())
                    .scopeResourceName(name)
                    .build());
        }
        return items;
    }

    private String resolveScopeResourceName(UUID orgId, String scopeType, UUID resourceId) {
        if (resourceId == null) {
            return describeDefaultScope(scopeType);
        }
        if (PermissionCatalogRegistry.SCOPE_DEPARTMENT.equalsIgnoreCase(scopeType)) {
            return departmentRepository.findById(resourceId).map(Department::getName).orElse("Department");
        }
        if (PermissionCatalogRegistry.SCOPE_ASSIGNED_TEAM.equalsIgnoreCase(scopeType)) {
            return teamRepository.findById(resourceId).map(Team::getName).orElse("Team");
        }
        if (PermissionCatalogRegistry.SCOPE_ASSIGNED_PROJECTS.equalsIgnoreCase(scopeType)) {
            return projectRepository.findByIdAndOrganizationId(resourceId, orgId).map(Project::getName).orElse("Project");
        }
        return describeDefaultScope(scopeType);
    }

    private String describeDefaultScope(String scope) {
        return switch (scope != null ? scope : PermissionCatalogRegistry.SCOPE_PERSONAL) {
            case PermissionCatalogRegistry.SCOPE_ORGANIZATION -> "Organization-wide boundary";
            case PermissionCatalogRegistry.SCOPE_DEPARTMENT -> "Assigned department & subordinate teams";
            case PermissionCatalogRegistry.SCOPE_ASSIGNED_TEAM -> "Assigned teams only";
            case PermissionCatalogRegistry.SCOPE_ASSIGNED_PROJECTS -> "Explicitly assigned projects only";
            default -> "Own personal workspace & direct assignments";
        };
    }

    private EffectivePermissionsDto buildEffectivePermissionsDto(
            Organization org, User user, OrgRole role, Set<String> permCodes) {
        return EffectivePermissionsDto.builder()
                .userId(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .roleId(role.getId())
                .roleCode(role.getCode())
                .roleName(role.getName())
                .roleType(role.getRoleType())
                .accessLevel(role.getAccessLevel())
                .accessScope(role.getAccessScope())
                .permissionCodes(List.copyOf(permCodes))
                .permissionGroups(buildGroupedPermissions(permCodes))
                .build();
    }

    private RoleSummaryDto toSummaryDto(
            OrgRole r, long assignedUsers, long permCount, boolean canManage, OrganizationAccessService.AccessContext ctx) {
        boolean isSystem = TYPE_SYSTEM.equalsIgnoreCase(r.getRoleType()) || Boolean.TRUE.equals(r.getIsProtected());
        boolean isArchived = STATUS_ARCHIVED.equalsIgnoreCase(r.getStatus());
        boolean isOwnerRole = PermissionCatalogRegistry.ROLE_CODE_OWNER.equalsIgnoreCase(r.getCode());

        return RoleSummaryDto.builder()
                .id(r.getId())
                .code(r.getCode())
                .name(r.getName())
                .description(r.getDescription())
                .roleType(r.getRoleType())
                .accessLevel(r.getAccessLevel())
                .operationalTierType(r.getOperationalTierType() != null ? r.getOperationalTierType() : TIER_TYPE_PREDEFINED)
                .customTierId(r.getCustomTierId())
                .customTierName(r.getCustomTierName())
                .customTierDescription(r.getCustomTierDescription())
                .referenceLevel(r.getReferenceLevel())
                .hierarchyPosition(r.getHierarchyPosition())
                .accessScope(r.getAccessScope())
                .isProtected(r.getIsProtected())
                .colorHex(r.getColorHex())
                .iconName(r.getIconName())
                .status(r.getStatus())
                .sortOrder(r.getSortOrder())
                .assignedUserCount(assignedUsers)
                .permissionCount(permCount)
                .createdAt(r.getCreatedAt())
                .updatedAt(r.getUpdatedAt())
                .archivedAt(r.getArchivedAt())
                .canEdit(canManage && !isSystem && !isArchived)
                .canDuplicate(canManage && !isArchived)
                .canArchive(canManage && !isSystem && !isArchived)
                .canRestore(canManage && !isSystem && isArchived)
                .canAssignUsers(canManage && !isArchived && (!isOwnerRole || ctx.role() == MembershipRole.OWNER))
                .build();
    }

    private OrgRole requireOrgRole(UUID orgId, UUID roleId) {
        return orgRoleRepository.findByIdAndOrganizationId(roleId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Role not found in this organization."));
    }

    private static final Set<String> RESERVED_SYSTEM_ROLE_NAMES = Set.of(
            "ORGANIZATION OWNER",
            "ORG OWNER",
            "ORGANIZATION ADMIN",
            "ORGANIZATION ADMINISTRATOR",
            "ORG ADMIN",
            "DEPARTMENT HEAD",
            "TEAM LEAD",
            "EMPLOYEE",
            "BRICK PLATFORM ADMINISTRATOR"
    );

    private String requireValidName(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Role name is required.");
        }
        String trimmed = raw.trim();
        if (trimmed.length() < 2 || trimmed.length() > 60) {
            throw new BadRequestException("Role name must be between 2 and 60 characters.");
        }
        if (RESERVED_SYSTEM_ROLE_NAMES.contains(trimmed.toUpperCase(Locale.ROOT))) {
            throw new BadRequestException("Role name '" + trimmed + "' is reserved for standard system roles.");
        }
        return trimmed;
    }

    private String requireValidDescription(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Role description is required.");
        }
        String trimmed = raw.trim();
        if (trimmed.length() > 500) {
            throw new BadRequestException("Role description must not exceed 500 characters.");
        }
        return trimmed;
    }

    private String requireValidScope(String raw) {
        if (raw == null || raw.isBlank()) {
            return PermissionCatalogRegistry.SCOPE_PERSONAL;
        }
        String norm = raw.trim().toUpperCase(Locale.ROOT);
        if (!PermissionCatalogRegistry.VALID_SCOPES.contains(norm)) {
            throw new BadRequestException("Unsupported access scope: " + raw);
        }
        return norm;
    }

    @Transactional(readOnly = true)
    public List<CustomOperationalTierDto> listCustomOperationalTiers() {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        return customOperationalTierRepository.findByOrganizationIdOrderByNameAsc(ctx.organization().getId())
                .stream()
                .map(this::toCustomTierDto)
                .toList();
    }

    @Transactional
    public CustomOperationalTierDto updateCustomOperationalTier(UUID tierId, UpdateCustomOperationalTierRequestDto req) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        accessService.requireOrganizationAccountType(ctx.organization(), "Updating custom operational tiers");
        requireCanManageRoles(ctx, "UPDATE_CUSTOM_TIER");
        Organization org = ctx.organization();

        CustomOperationalTier tier = customOperationalTierRepository.findByIdAndOrganizationId(tierId, org.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Custom operational level not found in this organization."));

        String newName = req != null && req.getName() != null ? requireValidCustomTierName(req.getName()) : tier.getName();
        if (customOperationalTierRepository.existsByOrganizationIdAndNameIgnoreCaseAndIdNot(org.getId(), newName, tier.getId())) {
            throw new ConflictException("A custom operational level named '" + newName + "' already exists.");
        }
        String newDesc = req != null && req.getDescription() != null
                ? requireValidCustomTierDescription(req.getDescription())
                : tier.getDescription();
        String newRef = req != null && req.getReferenceLevel() != null
                ? normalizeReferenceLevel(req.getReferenceLevel())
                : tier.getReferenceLevel();
        String newPos = req != null && req.getHierarchyPosition() != null
                ? requireValidHierarchyPosition(req.getHierarchyPosition())
                : tier.getHierarchyPosition();

        tier.setName(newName);
        tier.setDescription(newDesc);
        tier.setReferenceLevel(newRef);
        tier.setHierarchyPosition(newPos);
        tier.setUpdatedBy(ctx.user());
        tier = customOperationalTierRepository.save(tier);

        // Sync descriptive metadata on linked custom roles without altering their permissions or scopes.
        List<OrgRole> linkedRoles = orgRoleRepository.findByCustomTierId(tier.getId());
        for (OrgRole linked : linkedRoles) {
            linked.setCustomTierName(newName);
            linked.setCustomTierDescription(newDesc);
            linked.setReferenceLevel(newRef);
            linked.setHierarchyPosition(newPos);
        }
        if (!linkedRoles.isEmpty()) {
            orgRoleRepository.saveAll(linkedRoles);
        }

        auditLogService.record(org, ctx.user(), ctx.role(), "CUSTOM_TIER_UPDATED", "CUSTOM_OPERATIONAL_TIER", tier.getId(),
                null, Map.of("name", newName, "referenceLevel", newRef, "hierarchyPosition", newPos),
                "Updated custom operational level " + newName);

        return toCustomTierDto(tier);
    }

    private CustomOperationalTierDto toCustomTierDto(CustomOperationalTier t) {
        return CustomOperationalTierDto.builder()
                .id(t.getId())
                .name(t.getName())
                .description(t.getDescription())
                .referenceLevel(t.getReferenceLevel())
                .hierarchyPosition(t.getHierarchyPosition())
                .createdAt(t.getCreatedAt())
                .updatedAt(t.getUpdatedAt())
                .build();
    }

    private record ResolvedOperationalTier(
            String operationalTierType,
            Integer accessLevel,
            UUID customTierId,
            String customTierName,
            String customTierDescription,
            String referenceLevel,
            String hierarchyPosition
    ) {}

    private ResolvedOperationalTier resolveOperationalTier(
            CreateOrUpdateRoleRequestDto req,
            OrgRole existingRole,
            String scope,
            Organization org,
            User actor,
            OrganizationAccessService.AccessContext ctx) {

        String rawType = (req != null && req.getOperationalTierType() != null && !req.getOperationalTierType().isBlank())
                ? req.getOperationalTierType().trim().toUpperCase(Locale.ROOT)
                : (req == null && existingRole != null && existingRole.getOperationalTierType() != null
                    ? existingRole.getOperationalTierType()
                    : TIER_TYPE_PREDEFINED);

        if (!TIER_TYPE_PREDEFINED.equals(rawType) && !TIER_TYPE_CUSTOM.equals(rawType)) {
            throw new BadRequestException("Unsupported operational tier type: " + rawType);
        }

        if (TIER_TYPE_CUSTOM.equals(rawType)) {
            UUID requestedTierId = req != null ? req.getCustomTierId() : (existingRole != null ? existingRole.getCustomTierId() : null);
            boolean hasInlineName = req != null && req.getCustomTierName() != null && !req.getCustomTierName().isBlank();

            if (requestedTierId != null && !hasInlineName) {
                CustomOperationalTier existingTier = customOperationalTierRepository.findByIdAndOrganizationId(requestedTierId, org.getId())
                        .orElseThrow(() -> new ResourceNotFoundException("Custom operational level not found in this organization."));
                return new ResolvedOperationalTier(
                        TIER_TYPE_CUSTOM,
                        null,
                        existingTier.getId(),
                        existingTier.getName(),
                        existingTier.getDescription(),
                        existingTier.getReferenceLevel(),
                        existingTier.getHierarchyPosition()
                );
            }

            String tierName = requireValidCustomTierName(req != null ? req.getCustomTierName() : (existingRole != null ? existingRole.getCustomTierName() : null));
            String tierDesc = requireValidCustomTierDescription(req != null ? req.getCustomTierDescription() : (existingRole != null ? existingRole.getCustomTierDescription() : null));
            String refLevel = normalizeReferenceLevel(req != null ? req.getReferenceLevel() : (existingRole != null ? existingRole.getReferenceLevel() : null));
            String hierarchyPos = requireValidHierarchyPosition(req != null ? req.getHierarchyPosition() : (existingRole != null ? existingRole.getHierarchyPosition() : null));

            CustomOperationalTier savedTier = customOperationalTierRepository.findByOrganizationIdAndNameIgnoreCase(org.getId(), tierName)
                    .orElseGet(() -> customOperationalTierRepository.save(CustomOperationalTier.builder()
                            .id(UUID.randomUUID())
                            .organization(org)
                            .name(tierName)
                            .description(tierDesc)
                            .referenceLevel(refLevel)
                            .hierarchyPosition(hierarchyPos)
                            .createdBy(actor)
                            .updatedBy(actor)
                            .build()));

            return new ResolvedOperationalTier(
                    TIER_TYPE_CUSTOM,
                    null,
                    savedTier.getId(),
                    tierName,
                    tierDesc,
                    refLevel,
                    hierarchyPos
            );
        }

        Integer requestedLevel = req != null ? req.getAccessLevel() : (existingRole != null ? existingRole.getAccessLevel() : null);
        Integer resolvedLevel = resolveCustomAccessLevel(requestedLevel, scope, ctx);
        return new ResolvedOperationalTier(TIER_TYPE_PREDEFINED, resolvedLevel, null, null, null, null, null);
    }

    private String requireValidCustomTierName(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Custom operational level name is required.");
        }
        String trimmed = raw.trim();
        if (trimmed.length() < 2 || trimmed.length() > 100) {
            throw new BadRequestException("Custom operational level name must be between 2 and 100 characters.");
        }
        return trimmed;
    }

    private String requireValidCustomTierDescription(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Custom operational level description is required.");
        }
        String trimmed = raw.trim();
        if (trimmed.length() < 10 || trimmed.length() > 500) {
            throw new BadRequestException("Custom operational level description must be between 10 and 500 characters.");
        }
        return trimmed;
    }

    private String normalizeReferenceLevel(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Reference level (L1-L5) is required for a custom operational level.");
        }
        String norm = raw.trim().toUpperCase(Locale.ROOT);
        if (norm.matches("^[1-5]$")) {
            norm = "L" + norm;
        } else if (norm.matches("^0[1-5]$")) {
            norm = "L" + norm.substring(1);
        }
        if (!VALID_REFERENCE_LEVELS.contains(norm)) {
            throw new BadRequestException("Reference level must be between L1 and L5.");
        }
        return norm;
    }

    private String requireValidHierarchyPosition(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Custom hierarchy position is required.");
        }
        String trimmed = raw.trim();
        if (trimmed.length() < 2 || trimmed.length() > 120) {
            throw new BadRequestException("Custom hierarchy position must be between 2 and 120 characters.");
        }
        return trimmed;
    }

    private Integer resolveCustomAccessLevel(Integer requested, String scope, OrganizationAccessService.AccessContext ctx) {
        if (requested != null) {
            if (requested < 1 || requested > 4) {
                throw new BadRequestException("Custom roles must specify an operational level between 1 and 4.");
            }
            if (ctx.role() != MembershipRole.OWNER && requested >= 4) {
                throw new ForbiddenException("Only the Organization Owner can create custom roles at administrative Level 4.");
            }
            return requested;
        }
        return switch (scope) {
            case PermissionCatalogRegistry.SCOPE_ORGANIZATION -> ctx.role() == MembershipRole.OWNER ? 4 : 3;
            case PermissionCatalogRegistry.SCOPE_DEPARTMENT -> 3;
            case PermissionCatalogRegistry.SCOPE_ASSIGNED_TEAM, PermissionCatalogRegistry.SCOPE_ASSIGNED_PROJECTS -> 2;
            default -> 1;
        };
    }

    private String generateUniqueRoleCode(UUID orgId, String name) {
        String base = "CUSTOM_" + name.toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        if (base.equals("CUSTOM_")) {
            base = "CUSTOM_ROLE";
        }
        if (base.length() > 64) {
            base = base.substring(0, 64);
        }
        String candidate = base;
        int suffix = 2;
        while (orgRoleRepository.existsByOrganizationIdAndCodeIgnoreCase(orgId, candidate)) {
            candidate = base + "_" + suffix++;
        }
        return candidate;
    }

    private String generateUniqueCopyName(UUID orgId, String sourceName) {
        String candidate = sourceName + " (Copy)";
        int suffix = 2;
        while (orgRoleRepository.existsByOrganizationIdAndNameIgnoreCase(orgId, candidate)) {
            candidate = sourceName + " (Copy " + suffix++ + ")";
        }
        return candidate;
    }

    private String normalizeColor(String raw, String fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String trimmed = raw.trim();
        return trimmed.length() <= 20 ? trimmed : fallback;
    }

    private String normalizeIcon(String raw, String fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String trimmed = raw.trim().toLowerCase(Locale.ROOT);
        return trimmed.length() <= 40 ? trimmed : fallback;
    }

    private String trimToNull(String s) {
        if (s == null || s.isBlank()) return null;
        return s.trim();
    }
}
