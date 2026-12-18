package com.brick.security;

import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.entity.OrganizationStatus;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.security.entity.OrgRole;
import com.brick.security.entity.UserRoleAssignment;
import com.brick.security.repository.OrgRolePermissionRepository;
import com.brick.security.repository.OrgRoleRepository;
import com.brick.security.repository.RoleChangeHistoryRepository;
import com.brick.security.repository.UserRoleAssignmentRepository;
import com.brick.security.service.RbacBackfillService;
import com.brick.security.service.RbacBackfillService.BackfillReport;
import com.brick.settings.entity.RolePermission;
import com.brick.settings.entity.RolePermissionCategory;
import com.brick.settings.repository.RolePermissionRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class RbacV45MigrationIntegrationTest {

    @Autowired private RbacBackfillService rbacBackfillService;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private RolePermissionRepository legacyRolePermissionRepository;
    @Autowired private OrgRoleRepository orgRoleRepository;
    @Autowired private OrgRolePermissionRepository orgRolePermissionRepository;
    @Autowired private UserRoleAssignmentRepository userRoleAssignmentRepository;
    @Autowired private RoleChangeHistoryRepository roleChangeHistoryRepository;
    @Autowired private OrganizationAccessService accessService;

    @Test
    @DisplayName("V45 RBAC backfill is idempotent, detects unscoped MANAGER conflict, and enforces V38 permissions")
    void v45BackfillIdempotentConflictDetectionAndV38Enforcement() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Organization org = organizationRepository.save(Organization.builder()
                .id(UUID.randomUUID())
                .name("V45 Org " + suffix)
                .status(OrganizationStatus.ACTIVE)
                .build());

        User owner = userRepository.save(User.builder()
                .id(UUID.randomUUID())
                .email("v45_owner_" + suffix + "@brick.test")
                .fullName("V45 Owner")
                .passwordHash("hash")
                .status(UserStatus.ACTIVE)
                .build());
        User unscopedManager = userRepository.save(User.builder()
                .id(UUID.randomUUID())
                .email("v45_mgr_" + suffix + "@brick.test")
                .fullName("V45 Unscoped Manager")
                .passwordHash("hash")
                .status(UserStatus.ACTIVE)
                .build());
        User member = userRepository.save(User.builder()
                .id(UUID.randomUUID())
                .email("v45_emp_" + suffix + "@brick.test")
                .fullName("V45 Employee")
                .passwordHash("hash")
                .status(UserStatus.ACTIVE)
                .build());

        membershipRepository.save(OrganizationMembership.builder()
                .organization(org).user(owner).role(MembershipRole.OWNER).status(MembershipStatus.ACTIVE).build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(org).user(unscopedManager).role(MembershipRole.MANAGER).status(MembershipStatus.ACTIVE).build());
        OrganizationMembership empMembership = membershipRepository.save(OrganizationMembership.builder()
                .organization(org).user(member).role(MembershipRole.MEMBER).status(MembershipStatus.ACTIVE).build());

        // Legacy explicit grant on Departments:view=true, delete=false for role-member
        legacyRolePermissionRepository.save(RolePermission.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .roleCategory(RolePermissionCategory.ORGANIZATION)
                .roleCode("role-member")
                .roleName("Member")
                .moduleName("Departments")
                .canView(true)
                .canCreate(false)
                .canEdit(false)
                .canDelete(false)
                .build());

        // 1st backfill run
        BackfillReport first = rbacBackfillService.backfillOrganization(org);
        assertThat(first.getConflicts())
                .anyMatch(c -> c.contains("MANAGER membership") && c.contains(unscopedManager.getId().toString()));

        // Verify assignments
        List<UserRoleAssignment> mgrAssignments = userRoleAssignmentRepository
                .findActiveByOrganizationIdAndUserId(org.getId(), unscopedManager.getId());
        assertThat(mgrAssignments).hasSize(1);
        assertThat(mgrAssignments.get(0).getRole().getCode()).isEqualTo("TEAM_LEAD");
        assertThat(roleChangeHistoryRepository.findDetailedByRoleIdOrderByCreatedAtDesc(mgrAssignments.get(0).getRole().getId()))
                .anyMatch(h -> "V45_MIGRATION_CONFLICT".equals(h.getActionType()));

        List<UserRoleAssignment> empAssignments = userRoleAssignmentRepository
                .findActiveByOrganizationIdAndUserId(org.getId(), member.getId());
        assertThat(empAssignments).hasSize(1);
        assertThat(empAssignments.get(0).getRole().getCode()).isEqualTo("EMPLOYEE");

        // Verify V38 permission enforcement: EMPLOYEE can VIEW Departments, CANNOT DELETE Departments or MANAGE Settings
        AccessContext empCtx = new AccessContext(org, member, empMembership, MembershipRole.MEMBER, null);
        assertThat(accessService.hasModulePermission(empCtx, OrganizationAccessService.MODULE_DEPARTMENTS, OrganizationAccessService.ACTION_VIEW)).isTrue();
        assertThat(accessService.hasModulePermission(empCtx, OrganizationAccessService.MODULE_DEPARTMENTS, OrganizationAccessService.ACTION_DELETE)).isFalse();
        assertThat(accessService.hasModulePermission(empCtx, OrganizationAccessService.MODULE_SETTINGS, OrganizationAccessService.ACTION_EDIT)).isFalse();

        // 2nd backfill run -> strictly idempotent (0 new permissions, 0 new assignments, no duplicate roles)
        int roleCountBefore = orgRoleRepository.findByOrganizationIdOrderBySortOrderAscNameAsc(org.getId()).size();
        OrgRole empRole = empAssignments.get(0).getRole();
        int empPermCountBefore = orgRolePermissionRepository.findByRoleIdIn(List.of(empRole.getId())).size();

        BackfillReport second = rbacBackfillService.backfillOrganization(org);
        assertThat(second.getAssignmentsBackfilled()).isZero();
        assertThat(second.getPermissionsBackfilled()).isZero();
        assertThat(orgRoleRepository.findByOrganizationIdOrderBySortOrderAscNameAsc(org.getId())).hasSize(roleCountBefore);
        assertThat(orgRolePermissionRepository.findByRoleIdIn(List.of(empRole.getId()))).hasSize(empPermCountBefore);
    }
}
