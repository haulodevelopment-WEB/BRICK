package com.brick.security;

import com.brick.employee.entity.Employee;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.*;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
public class RoleManagementIntegrationTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private OrganizationRepository organizationRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private OrganizationMembershipRepository membershipRepository;
    @Autowired
    private EmployeeRepository employeeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;
    private Organization org;
    private User ownerUser;
    private User adminUser;
    private User memberUser;
    private MockHttpSession ownerSession;
    private MockHttpSession adminSession;
    private MockHttpSession memberSession;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .defaultRequest(get("/").with(csrf()))
                .build();

        cleanDatabase();

        org = organizationRepository.save(Organization.builder()
                .id(UUID.randomUUID())
                .name("Brick Roles Spec Org")
                .status(OrganizationStatus.ACTIVE)
                .build());

        ownerUser = createOrgUser("owner.roles@brick.test", "Olivia Owner", MembershipRole.OWNER);
        adminUser = createOrgUser("admin.roles@brick.test", "Adam Admin", MembershipRole.ADMIN);
        memberUser = createOrgUser("emp.roles@brick.test", "Maya Employee", MembershipRole.MEMBER);

        createEmployee(ownerUser, "EMP-701", "Olivia Owner", "Founder", "Owner");
        createEmployee(adminUser, "EMP-702", "Adam Admin", "Operations Admin", "Admin");
        createEmployee(memberUser, "EMP-703", "Maya Employee", "Backend Engineer", "Member");

        ownerSession = login("owner.roles@brick.test");
        adminSession = login("admin.roles@brick.test");
        memberSession = login("emp.roles@brick.test");
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    @Test
    @DisplayName("Seeds 5 standard system roles automatically and exposes grouped permission catalog")
    void shouldSeedFiveStandardSystemRolesAndCatalog() throws Exception {
        mockMvc.perform(get("/api/org-roles").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allCount", is(5)))
                .andExpect(jsonPath("$.systemCount", is(5)))
                .andExpect(jsonPath("$.customCount", is(0)))
                .andExpect(jsonPath("$.archivedCount", is(0)))
                .andExpect(jsonPath("$.canCreateRole", is(true)))
                .andExpect(jsonPath("$.roles", hasSize(5)))
                .andExpect(jsonPath("$.roles[*].code", containsInAnyOrder(
                        "ORG_OWNER", "ORG_ADMIN", "DEPARTMENT_HEAD", "TEAM_LEAD", "EMPLOYEE")));

        mockMvc.perform(get("/api/permissions").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].moduleName", hasItems("Dashboard", "Employees", "Projects", "Tasks", "Settings", "Security")));
    }

    @Test
    @DisplayName("Enforces unique role names, dependency rules, edit preview, user assignment, and archive guards")
    void shouldCreateEditAssignArchiveAndRestoreCustomRole() throws Exception {
        // 1. Reject missing dependency (PROJECT_EDIT requires PROJECT_VIEW)
        mockMvc.perform(post("/api/org-roles")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Project Coordinator",
                                  "description": "Manages assigned projects",
                                  "accessScope": "ASSIGNED_PROJECTS",
                                  "accessLevel": 2,
                                  "permissionCodes": ["PROJECT_EDIT"]
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("PROJECT_VIEW")));

        // 2. Create custom role cleanly
        MvcResult createRes = mockMvc.perform(post("/api/org-roles")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Project Manager",
                                  "description": "Manage assigned projects, milestones and project tasks.",
                                  "accessScope": "ASSIGNED_PROJECTS",
                                  "accessLevel": 2,
                                  "permissionCodes": ["DASHBOARD_VIEW", "PROJECT_VIEW", "PROJECT_EDIT", "TASK_VIEW", "TASK_ASSIGN"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roleType", is("CUSTOM")))
                .andExpect(jsonPath("$.permissionCount", is(5)))
                .andReturn();

        String customRoleId = JsonPath.read(createRes.getResponse().getContentAsString(), "$.id");

        // 3. Reject duplicate name (case-insensitive + trimmed)
        mockMvc.perform(post("/api/roles")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "  project manager ",
                                  "description": "Duplicate attempt",
                                  "accessScope": "ASSIGNED_PROJECTS",
                                  "permissionCodes": ["PROJECT_VIEW"]
                                }
                                """))
                .andExpect(status().isConflict());

        // 4. Assign custom role to employee and inspect effective permissions
        mockMvc.perform(put("/api/users/" + memberUser.getId() + "/role")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "roleId": "%s",
                                  "reason": "Assigned PM custom access for Q1"
                                }
                                """.formatted(customRoleId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roleName", is("Project Manager")))
                .andExpect(jsonPath("$.permissionCodes", hasItems("PROJECT_EDIT", "TASK_ASSIGN")));

        mockMvc.perform(get("/api/users/" + memberUser.getId() + "/effective-permissions")
                        .session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roleName", is("Project Manager")))
                .andExpect(jsonPath("$.permissionCodes", hasItems("PROJECT_EDIT", "TASK_ASSIGN")));

        // 5. Preview edit impact and update custom role
        mockMvc.perform(post("/api/org-roles/" + customRoleId + "/preview-edit")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accessScope": "DEPARTMENT",
                                  "permissionCodes": ["DASHBOARD_VIEW", "PROJECT_VIEW", "PROJECT_EDIT", "TASK_VIEW", "TASK_ASSIGN", "REPORT_VIEW_PERSONAL"]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.affectedUserCount", is(1)))
                .andExpect(jsonPath("$.permissionsAdded", hasItem("REPORT_VIEW_PERSONAL")));

        mockMvc.perform(put("/api/roles/" + customRoleId)
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Project Manager Lead",
                                  "description": "Expanded project and reporting permissions",
                                  "accessScope": "DEPARTMENT",
                                  "accessLevel": 3,
                                  "permissionCodes": ["DASHBOARD_VIEW", "PROJECT_VIEW", "PROJECT_EDIT", "TASK_VIEW", "TASK_ASSIGN", "REPORT_VIEW_PERSONAL"],
                                  "reason": "Added personal reports"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name", is("Project Manager Lead")))
                .andExpect(jsonPath("$.permissionCount", is(6)));

        // 6. Inspect 6-tab detail endpoint via /api/roles/{uuid}
        mockMvc.perform(get("/api/roles/" + customRoleId).session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedUsers", hasSize(1)))
                .andExpect(jsonPath("$.history[0].actionType", is("UPDATED")));

        // 7. Block archiving while employee still assigned -> reassign to Employee -> archive -> restore
        mockMvc.perform(post("/api/org-roles/" + customRoleId + "/archive")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Retire role\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("Reassign")));

        String employeeRoleId = JsonPath.read(
                mockMvc.perform(get("/api/org-roles?filter=SYSTEM").session(ownerSession))
                        .andReturn().getResponse().getContentAsString(),
                "$.roles[?(@.code=='EMPLOYEE')].id").toString()
                .replaceAll("[\\[\\]\"]", "");

        mockMvc.perform(put("/api/users/" + memberUser.getId() + "/role")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "roleId": "%s",
                                  "reason": "Reassign before archiving"
                                }
                                """.formatted(employeeRoleId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roleCode", is("EMPLOYEE")));

        mockMvc.perform(post("/api/roles/" + customRoleId + "/archive")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"No longer needed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ARCHIVED")));

        mockMvc.perform(post("/api/roles/" + customRoleId + "/restore")
                        .session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ACTIVE")));
    }

    @Test
    @DisplayName("Prevents privilege escalation, system-role tampering, and unauthorized mutations")
    void shouldEnforcePrivilegeBoundaries() throws Exception {
        String rolesJson = mockMvc.perform(get("/api/org-roles").session(ownerSession))
                .andReturn().getResponse().getContentAsString();
        String ownerRoleId = JsonPath.read(rolesJson, "$.roles[?(@.code=='ORG_OWNER')].id")
                .toString().replaceAll("[\\[\\]\"]", "");

        // 1. Member cannot create role or assign role
        mockMvc.perform(post("/api/org-roles")
                        .session(memberSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Shadow Admin",
                                  "description": "Unauthorized",
                                  "accessScope": "ORGANIZATION",
                                  "permissionCodes": ["DASHBOARD_VIEW"]
                                }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/users/" + memberUser.getId() + "/role")
                        .session(memberSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleId\":\"" + ownerRoleId + "\"}"))
                .andExpect(status().isForbidden());

        // 2. Protected system Owner role cannot be edited or archived even by Owner
        mockMvc.perform(put("/api/org-roles/" + ownerRoleId)
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Modified Owner",
                                  "description": "Should fail",
                                  "accessScope": "ORGANIZATION",
                                  "permissionCodes": ["DASHBOARD_VIEW"]
                                }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/org-roles/" + ownerRoleId + "/archive")
                        .session(ownerSession))
                .andExpect(status().isForbidden());

        // 3. Admin cannot assign Owner role or modify Owner user
        mockMvc.perform(put("/api/users/" + adminUser.getId() + "/role")
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleId\":\"" + ownerRoleId + "\"}"))
                .andExpect(status().isForbidden());

        // 4. Admin cannot create custom role granting SECURITY_SESSION_MANAGE (Owner-only system permission)
        mockMvc.perform(post("/api/org-roles")
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Escalated Security Admin",
                                  "description": "Attempts unheld system permission",
                                  "accessScope": "ORGANIZATION",
                                  "accessLevel": 3,
                                  "permissionCodes": ["SECURITY_AUDIT_VIEW", "SECURITY_SESSION_MANAGE"]
                                }
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Supports custom operational tiers, reuse, description edits without permission drift, and zero privilege escalation")
    void shouldCreateReuseAndUpdateCustomOperationalTierWithoutElevatingAuthority() throws Exception {
        // 1. Create custom role with Custom operational tier referencing L5 (must NOT grant L5 authority)
        MvcResult createRes = mockMvc.perform(post("/api/org-roles")
                        .session(ownerSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Regional Project Coordinator",
                                  "description": "Coordinates regional projects and tracks milestones across assigned teams.",
                                  "accessScope": "ASSIGNED_TEAM",
                                  "operationalTierType": "CUSTOM",
                                  "customTierName": "Regional Coordinator Tier",
                                  "customTierDescription": "Coordinates projects across selected teams and monitors delivery progress.",
                                  "referenceLevel": "L5",
                                  "hierarchyPosition": "Between Level 02 and Level 03",
                                  "permissionCodes": ["PROJECT_VIEW", "TASK_VIEW"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roleType", is("CUSTOM")))
                .andExpect(jsonPath("$.isProtected", is(false)))
                .andExpect(jsonPath("$.accessLevel").value(nullValue()))
                .andExpect(jsonPath("$.operationalTierType", is("CUSTOM")))
                .andExpect(jsonPath("$.customTierName", is("Regional Coordinator Tier")))
                .andExpect(jsonPath("$.referenceLevel", is("L5")))
                .andExpect(jsonPath("$.hierarchyPosition", is("Between Level 02 and Level 03")))
                .andExpect(jsonPath("$.customTierId", notNullValue()))
                .andReturn();

        String roleId = JsonPath.read(createRes.getResponse().getContentAsString(), "$.id");
        String tierId = JsonPath.read(createRes.getResponse().getContentAsString(), "$.customTierId");

        // 2. Assign role to memberUser and verify referencing L5 does NOT grant role-management permissions
        mockMvc.perform(put("/api/users/" + memberUser.getId() + "/role")
                        .session(ownerSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleId\":\"" + roleId + "\",\"reason\":\"Assign custom tier role\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessLevel").value(nullValue()))
                .andExpect(jsonPath("$.permissionCodes", containsInAnyOrder("PROJECT_VIEW", "TASK_VIEW")));

        mockMvc.perform(post("/api/org-roles")
                        .session(memberSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Unauthorized Escalation Role",
                                  "description": "Should be rejected because custom tier L5 reference grants zero admin rights.",
                                  "accessScope": "PERSONAL",
                                  "accessLevel": 1,
                                  "permissionCodes": ["PROJECT_VIEW"]
                                }
                                """))
                .andExpect(status().isForbidden());

        // 3. Reuse saved custom tier on a second custom role
        mockMvc.perform(get("/api/org-roles/custom-tiers").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id", is(tierId)));

        MvcResult reuseRes = mockMvc.perform(post("/api/org-roles")
                        .session(ownerSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Delivery Operations Specialist",
                                  "description": "Monitors delivery timelines across teams using the shared regional tier.",
                                  "accessScope": "ASSIGNED_TEAM",
                                  "operationalTierType": "CUSTOM",
                                  "customTierId": "%s",
                                  "permissionCodes": ["PROJECT_VIEW"]
                                }
                                """.formatted(tierId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customTierId", is(tierId)))
                .andExpect(jsonPath("$.customTierName", is("Regional Coordinator Tier")))
                .andReturn();

        String secondRoleId = JsonPath.read(reuseRes.getResponse().getContentAsString(), "$.id");

        // 4. Edit custom tier description without altering existing role permissions
        mockMvc.perform(put("/api/org-roles/custom-tiers/" + tierId)
                        .session(ownerSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "description": "Updated regional coordination classification across multiple delivery squads.",
                                  "referenceLevel": "L2"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.referenceLevel", is("L2")))
                .andExpect(jsonPath("$.description", is("Updated regional coordination classification across multiple delivery squads.")));

        mockMvc.perform(get("/api/org-roles/" + secondRoleId).session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role.customTierDescription", is("Updated regional coordination classification across multiple delivery squads.")))
                .andExpect(jsonPath("$.role.referenceLevel", is("L2")))
                .andExpect(jsonPath("$.enabledPermissionCodes", contains("PROJECT_VIEW")));

        // 5. Reject scope resource IDs that do not belong to the organization
        mockMvc.perform(post("/api/org-roles")
                        .session(ownerSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Invalid Scope Resource Role",
                                  "description": "Should fail because the referenced team does not belong to this org.",
                                  "accessScope": "ASSIGNED_TEAM",
                                  "accessLevel": 2,
                                  "scopeResourceIds": ["%s"],
                                  "permissionCodes": ["PROJECT_VIEW"]
                                }
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isBadRequest());
    }

    private void cleanDatabase() {
        jdbcTemplate.execute("DELETE FROM role_change_history");
        jdbcTemplate.execute("DELETE FROM user_role_assignments");
        jdbcTemplate.execute("DELETE FROM org_role_permissions");
        jdbcTemplate.execute("DELETE FROM role_scope_assignments");
        jdbcTemplate.execute("DELETE FROM org_roles");
        jdbcTemplate.execute("DELETE FROM custom_operational_tiers");
        jdbcTemplate.execute("DELETE FROM task_linked_documents");
        jdbcTemplate.execute("DELETE FROM task_subtasks");
        jdbcTemplate.execute("DELETE FROM tasks");
        jdbcTemplate.execute("DELETE FROM project_document_collaborators");
        jdbcTemplate.execute("DELETE FROM project_documents");
        jdbcTemplate.execute("DELETE FROM project_decisions");
        jdbcTemplate.execute("DELETE FROM project_specifications");
        jdbcTemplate.execute("DELETE FROM project_members");
        jdbcTemplate.execute("DELETE FROM project_milestones");
        jdbcTemplate.execute("DELETE FROM project_team_assignments");
        jdbcTemplate.execute("DELETE FROM projects");
        jdbcTemplate.execute("DELETE FROM team_activity");
        jdbcTemplate.execute("DELETE FROM department_activity");
        jdbcTemplate.execute("DELETE FROM team_permissions");
        jdbcTemplate.execute("DELETE FROM team_lead_assignments");
        jdbcTemplate.execute("DELETE FROM team_members");
        jdbcTemplate.execute("DELETE FROM department_head_assignments");
        jdbcTemplate.execute("DELETE FROM department_members");
        jdbcTemplate.execute("DELETE FROM employee_transfers");
        jdbcTemplate.execute("DELETE FROM team_transfers");
        jdbcTemplate.execute("DELETE FROM invitations");
        jdbcTemplate.execute("DELETE FROM daily_updates");
        jdbcTemplate.execute("DELETE FROM notifications");
        jdbcTemplate.execute("DELETE FROM attendance_records");
        jdbcTemplate.execute("DELETE FROM calendar_events");
        jdbcTemplate.execute("DELETE FROM meetings");
        jdbcTemplate.execute("DELETE FROM inbox_items");
        jdbcTemplate.execute("DELETE FROM activity_events");
        jdbcTemplate.execute("DELETE FROM audit_logs");
        jdbcTemplate.execute("UPDATE employees SET reporting_manager_id = NULL, department_id = NULL");
        jdbcTemplate.execute("DELETE FROM teams");
        jdbcTemplate.execute("DELETE FROM employees");
        jdbcTemplate.execute("DELETE FROM departments");
        jdbcTemplate.execute("DELETE FROM organization_memberships");
        jdbcTemplate.execute("DELETE FROM legal_acceptances");
        jdbcTemplate.execute("DELETE FROM user_login_events");
        jdbcTemplate.execute("DELETE FROM user_sessions");
        jdbcTemplate.execute("DELETE FROM user_profiles");
        jdbcTemplate.execute("DELETE FROM users");
        jdbcTemplate.execute("DELETE FROM organizations");
    }

    private User createOrgUser(String email, String fullName, MembershipRole role) {
        User u = userRepository.save(User.builder()
                .id(UUID.randomUUID())
                .email(email)
                .passwordHash(passwordEncoder.encode("Password123!"))
                .fullName(fullName)
                .status(UserStatus.ACTIVE)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .user(u)
                .role(role)
                .status(MembershipStatus.ACTIVE)
                .build());
        return u;
    }

    private Employee createEmployee(User u, String code, String name, String jobTitle, String roleTitle) {
        return employeeRepository.save(Employee.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .user(u)
                .employeeIdNumber(code)
                .fullName(name)
                .initials(OrganizationAccessService.computeInitials(name))
                .email(u.getEmail())
                .jobTitle(jobTitle)
                .departmentName("Unassigned")
                .companyName(org.getName())
                .roleTitle(roleTitle)
                .employmentType("Full-time")
                .workLocation("Remote")
                .joiningDate(LocalDate.now())
                .status("ACTIVE")
                .build());
    }

    private MockHttpSession login(String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Password123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }
}
