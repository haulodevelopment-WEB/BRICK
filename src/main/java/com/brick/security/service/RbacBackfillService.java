package com.brick.security.service;

import com.brick.department.repository.DepartmentHeadAssignmentRepository;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.security.entity.OrgRole;
import com.brick.security.entity.OrgRolePermission;
import com.brick.security.entity.RoleChangeHistory;
import com.brick.security.entity.UserRoleAssignment;
import com.brick.security.repository.OrgRolePermissionRepository;
import com.brick.security.repository.OrgRoleRepository;
import com.brick.security.repository.RoleChangeHistoryRepository;
import com.brick.security.repository.UserRoleAssignmentRepository;
import com.brick.settings.entity.RolePermission;
import com.brick.settings.repository.RolePermissionRepository;
import com.brick.team.repository.TeamLeadAssignmentRepository;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/**
 * Idempotent Java counterpart to V45__consolidate_rbac_to_v38.sql for backfill,
 * conflict detection, and migration verification.
 */
@Service
@RequiredArgsConstructor
public class RbacBackfillService {

    private final RoleManagementService roleManagementService;
    private final OrgRoleRepository orgRoleRepository;
    private final OrgRolePermissionRepository orgRolePermissionRepository;
    private final UserRoleAssignmentRepository userRoleAssignmentRepository;
    private final RolePermissionRepository legacyRolePermissionRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final EmployeeRepository employeeRepository;
    private final DepartmentHeadAssignmentRepository departmentHeadAssignmentRepository;
    private final TeamLeadAssignmentRepository teamLeadAssignmentRepository;
    private final RoleChangeHistoryRepository roleChangeHistoryRepository;

    @Data
    @Builder
    public static class BackfillReport {
        private int permissionsBackfilled;
        private int assignmentsBackfilled;
        private List<String> conflicts;
    }

    @Transactional
    public BackfillReport backfillOrganization(Organization org) {
        roleManagementService.ensureStandardRolesSeeded(org, null);

        UUID orgId = org.getId();
        Map<String, OrgRole> rolesByCode = new HashMap<>();
        for (OrgRole r : orgRoleRepository.findByOrganizationIdOrderBySortOrderAscNameAsc(orgId)) {
            rolesByCode.put(r.getCode().toUpperCase(Locale.ROOT), r);
        }

        int permsAdded = 0;
        List<RolePermission> legacyPerms = legacyRolePermissionRepository
                .findByOrganizationIdOrderBySortOrderAscRoleCodeAscModuleNameAsc(orgId);
        for (RolePermission lp : legacyPerms) {
            String targetCode = switch (lp.getRoleCode().toLowerCase(Locale.ROOT)) {
                case "role-owner" -> "ORG_OWNER";
                case "role-admin" -> "ORG_ADMIN";
                case "role-dept-head" -> "DEPARTMENT_HEAD";
                case "role-manager", "role-team-lead" -> "TEAM_LEAD";
                case "role-member" -> "EMPLOYEE";
                default -> null;
            };
            OrgRole targetRole = targetCode != null ? rolesByCode.get(targetCode) : null;
            if (targetRole == null) continue;

            Set<String> existingPerms = new HashSet<>();
            for (OrgRolePermission rp : orgRolePermissionRepository.findByRoleIdIn(List.of(targetRole.getId()))) {
                existingPerms.add(rp.getPermissionCode());
            }

            List<String> toGrant = new ArrayList<>();
            if (lp.isCanView()) toGrant.addAll(mapLegacyFlagToV38(lp.getModuleName(), "view"));
            if (lp.isCanCreate()) toGrant.addAll(mapLegacyFlagToV38(lp.getModuleName(), "create"));
            if (lp.isCanEdit()) toGrant.addAll(mapLegacyFlagToV38(lp.getModuleName(), "edit"));
            if (lp.isCanDelete()) toGrant.addAll(mapLegacyFlagToV38(lp.getModuleName(), "delete"));

            for (String code : toGrant) {
                if (!existingPerms.contains(code)) {
                    orgRolePermissionRepository.save(OrgRolePermission.builder()
                            .id(UUID.randomUUID())
                            .role(targetRole)
                            .permissionCode(code)
                            .build());
                    existingPerms.add(code);
                    permsAdded++;
                }
            }
        }

        int assignmentsAdded = 0;
        List<String> conflicts = new ArrayList<>();

        List<OrganizationMembership> activeMembers = membershipRepository.findByOrganizationIdAndStatusWithUser(orgId, MembershipStatus.ACTIVE);
        for (OrganizationMembership om : activeMembers) {
            if (om.getUser() == null) continue;
            UUID userId = om.getUser().getId();
            List<UserRoleAssignment> existing = userRoleAssignmentRepository.findActiveByOrganizationIdAndUserId(orgId, userId);
            if (existing.size() > 1) {
                conflicts.add("User " + userId + " has " + existing.size() + " active role assignments in org " + orgId);
            }

            Employee emp = employeeRepository.findByOrganizationIdAndUserId(orgId, userId).orElse(null);
            boolean isDeptHead = emp != null && !departmentHeadAssignmentRepository
                    .findActiveByOrganizationIdAndEmployeeId(orgId, emp.getId()).isEmpty();
            boolean isTeamLead = emp != null && !teamLeadAssignmentRepository
                    .findByOrganizationIdAndLeadEmployeeIdAndActiveTrue(orgId, emp.getId()).isEmpty();

            if (isDeptHead && isTeamLead) {
                conflicts.add("User " + userId + " holds both DepartmentHead and TeamLead assignments; mapped to DEPARTMENT_HEAD.");
            }
            if (om.getRole() == MembershipRole.MANAGER && !isDeptHead && !isTeamLead) {
                String msg = "MANAGER membership for user " + userId + " has no active DepartmentHead or TeamLead scope assignment; backfilled as TEAM_LEAD.";
                conflicts.add(msg);
                OrgRole leadRole = rolesByCode.get("TEAM_LEAD");
                if (leadRole != null && roleChangeHistoryRepository.findDetailedByRoleIdOrderByCreatedAtDesc(leadRole.getId())
                        .stream().noneMatch(h -> "V45_MIGRATION_CONFLICT".equals(h.getActionType()) && msg.equals(h.getNewSummary()))) {
                    roleChangeHistoryRepository.save(RoleChangeHistory.builder()
                            .id(UUID.randomUUID())
                            .organization(org)
                            .role(leadRole)
                            .actionType("V45_MIGRATION_CONFLICT")
                            .newSummary(msg)
                            .affectedUserCount(1)
                            .reason("V45 idempotent conflict detection")
                            .build());
                }
            }

            if (!existing.isEmpty()) {
                continue;
            }

            String targetCode = switch (om.getRole()) {
                case OWNER -> "ORG_OWNER";
                case ADMIN -> "ORG_ADMIN";
                case MANAGER -> isDeptHead ? "DEPARTMENT_HEAD" : "TEAM_LEAD";
                case MEMBER -> isDeptHead ? "DEPARTMENT_HEAD" : (isTeamLead ? "TEAM_LEAD" : "EMPLOYEE");
            };
            OrgRole targetRole = rolesByCode.get(targetCode);
            if (targetRole != null) {
                userRoleAssignmentRepository.save(UserRoleAssignment.builder()
                        .id(UUID.randomUUID())
                        .organization(org)
                        .user(om.getUser())
                        .role(targetRole)
                        .assignedAt(Instant.now())
                        .effectiveFrom(Instant.now())
                        .status("ACTIVE")
                        .build());
                assignmentsAdded++;
            }
        }

        return BackfillReport.builder()
                .permissionsBackfilled(permsAdded)
                .assignmentsBackfilled(assignmentsAdded)
                .conflicts(conflicts)
                .build();
    }

    private List<String> mapLegacyFlagToV38(String moduleName, String flag) {
        if (moduleName == null) return List.of();
        return switch (moduleName.toLowerCase(Locale.ROOT) + ":" + flag) {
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
            case "teams:view", "team:view" -> List.of("TEAM_VIEW");
            case "teams:create", "team:create" -> List.of("TEAM_CREATE");
            case "teams:edit", "team:edit" -> List.of("TEAM_EDIT");
            case "teams:delete", "team:delete" -> List.of("TEAM_ARCHIVE");
            case "settings:view" -> List.of("SETTINGS_VIEW");
            case "settings:create", "settings:edit", "settings:delete" -> List.of("SETTINGS_MANAGE_ORG");
            default -> List.of();
        };
    }
}
