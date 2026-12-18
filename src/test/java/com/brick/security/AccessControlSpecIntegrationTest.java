package com.brick.security;

import com.brick.activity.repository.AuditLogRepository;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.*;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.settings.entity.PermissionOverrideEffect;
import com.brick.settings.entity.UserPermissionOverride;
import com.brick.settings.repository.UserPermissionOverrideRepository;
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
import org.springframework.data.domain.PageRequest;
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

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
public class AccessControlSpecIntegrationTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private OrganizationRepository organizationRepository;
    @Autowired
    private OrganizationMembershipRepository membershipRepository;
    @Autowired
    private EmployeeRepository employeeRepository;
    @Autowired
    private UserPermissionOverrideRepository overrideRepository;
    @Autowired
    private AuditLogRepository auditLogRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;
    private Organization org;

    private User ownerUser;
    private User adminUser;
    private User leadUser;
    private User empAUser;
    private User empBUser;

    private Employee ownerEmp;
    private Employee leadEmp;
    private Employee empA;
    private Employee empB;

    private UUID deptId;
    private UUID teamAId;
    private UUID teamBId;

    private MockHttpSession ownerSession;
    private MockHttpSession adminSession;
    private MockHttpSession empASession;
    private MockHttpSession platformSession;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .defaultRequest(get("/").with(csrf()))
                .build();

        cleanDatabase();

        org = organizationRepository.save(Organization.builder()
                .id(UUID.randomUUID())
                .name("Brick Spec Org")
                .status(OrganizationStatus.ACTIVE)
                .build());

        ownerUser = createOrgUser("owner.spec@brick.test", "Olivia Owner", MembershipRole.OWNER);
        adminUser = createOrgUser("admin.spec@brick.test", "Adam Admin", MembershipRole.ADMIN);
        leadUser = createOrgUser("lead.spec@brick.test", "Liam Lead", MembershipRole.MEMBER);
        empAUser = createOrgUser("empa.spec@brick.test", "David EmpA", MembershipRole.MEMBER);
        empBUser = createOrgUser("empb.spec@brick.test", "Nora EmpB", MembershipRole.MEMBER);

        userRepository.save(User.builder()
                .id(UUID.randomUUID())
                .email("platform.op@brick.test")
                .passwordHash(passwordEncoder.encode("Password123!"))
                .fullName("Brick Platform Operator")
                .status(UserStatus.ACTIVE)
                .platformAdmin(true)
                .build());

        ownerEmp = createEmployee(ownerUser, "EMP-501", "Olivia Owner", "Founder", "Owner");
        createEmployee(adminUser, "EMP-502", "Adam Admin", "Operations Admin", "Admin");
        leadEmp = createEmployee(leadUser, "EMP-503", "Liam Lead", "Staff Engineer", "Team Lead");
        empA = createEmployee(empAUser, "EMP-504", "David EmpA", "Software Engineer", "Member");
        empB = createEmployee(empBUser, "EMP-505", "Nora EmpB", "QA Engineer", "Member");

        ownerSession = login("owner.spec@brick.test");
        adminSession = login("admin.spec@brick.test");
        empASession = login("empa.spec@brick.test");
        platformSession = login("platform.op@brick.test");

        MvcResult deptRes = mockMvc.perform(post("/api/departments")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Engineering",
                                  "code": "ENG",
                                  "description": "Core software",
                                  "departmentHeadId": "%s",
                                  "memberIds": ["%s", "%s", "%s", "%s"]
                                }
                                """.formatted(ownerEmp.getId(), ownerEmp.getId(), leadEmp.getId(), empA.getId(), empB.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        deptId = UUID.fromString(JsonPath.read(deptRes.getResponse().getContentAsString(), "$.id"));

        MvcResult teamARes = mockMvc.perform(post("/api/teams")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Backend Team",
                                  "code": "BE",
                                  "description": "Backend APIs",
                                  "departmentId": "%s",
                                  "teamLeadId": "%s",
                                  "visibility": "Organization-wide",
                                  "members": [{"employeeId": "%s", "memberRole": "Developer"}]
                                }
                                """.formatted(deptId, leadEmp.getId(), empA.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        teamAId = UUID.fromString(JsonPath.read(teamARes.getResponse().getContentAsString(), "$.id"));

        MvcResult teamBRes = mockMvc.perform(post("/api/teams")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Frontend Team",
                                  "code": "FE",
                                  "description": "Web UI",
                                  "departmentId": "%s",
                                  "teamLeadId": "%s",
                                  "visibility": "Organization-wide",
                                  "members": [{"employeeId": "%s", "memberRole": "Developer"}]
                                }
                                """.formatted(deptId, leadEmp.getId(), empB.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        teamBId = UUID.fromString(JsonPath.read(teamBRes.getResponse().getContentAsString(), "$.id"));
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    @Test
    @DisplayName("Access Levels L1-L5 catalog, user access summary, role permission endpoints, and no self-escalation")
    void accessLevelsCatalogAssignmentAndNoSelfEscalation() throws Exception {
        mockMvc.perform(get("/api/access-levels").session(empASession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[0].code", is("L1")))
                .andExpect(jsonPath("$[4].code", is("L5")));

        mockMvc.perform(get("/api/roles").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].roleCode", hasItem("role-admin")));

        mockMvc.perform(get("/api/roles/role-member/permissions").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roleCode", is("role-member")));

        mockMvc.perform(get("/api/auth/me").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessLevelCode", is("L5")))
                .andExpect(jsonPath("$.data.platformAdmin", is(false)));

        mockMvc.perform(get("/api/users/{id}/access", empAUser.getId()).session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessLevelCode", is("L1")))
                .andExpect(jsonPath("$.membershipRole", is("MEMBER")));

        // Self-promotion must be denied (L1 Member -> L4 Admin; and L4 Admin -> L5 Owner)
        mockMvc.perform(put("/api/users/{id}/access", empAUser.getId())
                        .session(empASession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accessLevelCode\":\"L4\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/users/{id}/access", adminUser.getId())
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accessLevelCode\":\"L5\"}"))
                .andExpect(status().isForbidden());

        // L2 Team Lead requires an assigned teamId
        mockMvc.perform(put("/api/users/{id}/access", empAUser.getId())
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accessLevelCode\":\"L2\"}"))
                .andExpect(status().isBadRequest());

        // Assign L2 Team Lead for Backend Team via PUT /api/users/{id}/access
        mockMvc.perform(put("/api/users/{id}/access", empAUser.getId())
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"accessLevelCode":"L2","teamId":"%s","reason":"Promoted to Backend Lead"}
                                """.formatted(teamAId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessLevelCode", is("L2")))
                .andExpect(jsonPath("$.leadTeams[0].id", is(teamAId.toString())));
    }

    @Test
    @DisplayName("Scoped permission override grants action only within target Team A, denies Team B, enforces revocation and expiry")
    void scopedPermissionOverrideEnforcedAndRevoked() throws Exception {
        // Without override, L1 employee cannot edit Backend Team or Frontend Team
        mockMvc.perform(put("/api/teams/{id}", teamAId)
                        .session(empASession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"Attempt before grant\"}"))
                .andExpect(status().isForbidden());

        // Grant TEAM-scoped EDIT permission on Team A ONLY
        MvcResult ovRes = mockMvc.perform(post("/api/users/{id}/permission-overrides", empAUser.getId())
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "moduleName": "Teams",
                                  "actionName": "EDIT",
                                  "effect": "GRANT",
                                  "scopeType": "TEAM",
                                  "scopeId": "%s",
                                  "expiresAt": "%s",
                                  "reason": "Sprint co-admin for Backend"
                                }
                                """.formatted(teamAId, Instant.now().plus(2, ChronoUnit.DAYS).toString())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.scopeType", is("TEAM")))
                .andExpect(jsonPath("$.scopeTargetName", is("Backend Team")))
                .andReturn();
        UUID overrideId = UUID.fromString(JsonPath.read(ovRes.getResponse().getContentAsString(), "$.id"));

        // Team A edit now succeeds, while Team B edit MUST still be 403 Forbidden
        mockMvc.perform(put("/api/teams/{id}", teamAId)
                        .session(empASession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"Updated via scoped grant\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description", is("Updated via scoped grant")));

        mockMvc.perform(put("/api/teams/{id}", teamBId)
                        .session(empASession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"Unauthorized Frontend edit\"}"))
                .andExpect(status().isForbidden());

        // Revoking override removes access immediately
        mockMvc.perform(delete("/api/users/{id}/permission-overrides/{ovId}", empAUser.getId(), overrideId)
                        .session(ownerSession))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/teams/{id}", teamAId)
                        .session(empASession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"After revoke\"}"))
                .andExpect(status().isForbidden());

        // Expired override persisted in DB must NOT grant access
        overrideRepository.save(UserPermissionOverride.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .user(empAUser)
                .moduleName("Teams")
                .effect(PermissionOverrideEffect.GRANT)
                .canEdit(true)
                .actionCode("EDIT")
                .scopeType("TEAM")
                .scopeId(teamAId)
                .expiresAt(Instant.now().minus(1, ChronoUnit.HOURS))
                .active(true)
                .grantedBy(ownerUser)
                .reason("Already expired")
                .build());

        mockMvc.perform(put("/api/teams/{id}", teamAId)
                        .session(empASession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"Using expired override\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Platform Admin is isolated from customer business data until Owner grants temporary audited support access")
    void platformAdminIsolationAndAuditedSupportGrant() throws Exception {
        // Business users cannot access /api/platform/**
        mockMvc.perform(get("/api/platform/health").session(ownerSession))
                .andExpect(status().isForbidden());

        // Platform Admin accesses platform health & tenant directory, but has ZERO access to tenant workspaces
        mockMvc.perform(get("/api/platform/health").session(platformSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("UP")))
                .andExpect(jsonPath("$.tenantCount", is(1)));

        mockMvc.perform(get("/api/platform/tenants").session(platformSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name", is("Brick Spec Org")));

        mockMvc.perform(get("/api/teams").session(platformSession))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/platform/tenants/{orgId}/support-overview", org.getId()).session(platformSession))
                .andExpect(status().isForbidden());

        // Owner grants time-limited support access -> Platform Admin gains audited support view
        MvcResult grantRes = mockMvc.perform(post("/api/platform/support-grants")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "platformUserEmail": "platform.op@brick.test",
                                  "reason": "Ticket #SUP-404 sync troubleshooting",
                                  "durationMinutes": 30
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.active", is(true)))
                .andReturn();
        UUID grantId = UUID.fromString(JsonPath.read(grantRes.getResponse().getContentAsString(), "$.id"));

        mockMvc.perform(get("/api/platform/tenants/{orgId}/support-overview", org.getId()).session(platformSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organizationName", is("Brick Spec Org")))
                .andExpect(jsonPath("$.activeMemberCount", is(5)));

        assertThat(auditLogRepository.findRecentWithActor(org.getId(), PageRequest.of(0, 50)))
                .anyMatch(a -> "PLATFORM_SUPPORT_ACCESS".equals(a.getAction()));

        // Owner revokes support grant -> Platform Admin blocked immediately
        mockMvc.perform(delete("/api/platform/support-grants/{grantId}", grantId).session(ownerSession))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/platform/tenants/{orgId}/support-overview", org.getId()).session(platformSession))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Suspending an employee invalidates their active HTTP session on the very next request")
    void suspendedAccountSessionImmediatelyRejected() throws Exception {
        mockMvc.perform(get("/api/auth/me").session(empASession))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/employees/{id}/status", empA.getId())
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/me").session(empASession))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/teams").session(empASession))
                .andExpect(status().isForbidden());
    }

    private void cleanDatabase() {
        jdbcTemplate.execute("DELETE FROM platform_support_grants");
        jdbcTemplate.execute("DELETE FROM user_permission_overrides");
        jdbcTemplate.execute("DELETE FROM manager_scope_assignments");
        jdbcTemplate.execute("DELETE FROM role_permissions");
        jdbcTemplate.execute("DELETE FROM workspace_role_permissions");
        jdbcTemplate.execute("DELETE FROM workspace_security_policies");
        jdbcTemplate.execute("DELETE FROM workspace_integrations");
        jdbcTemplate.execute("DELETE FROM workspace_settings");
        jdbcTemplate.execute("DELETE FROM task_subtasks");
        jdbcTemplate.execute("DELETE FROM activity_events");
        jdbcTemplate.execute("DELETE FROM tasks");
        jdbcTemplate.execute("DELETE FROM project_members");
        jdbcTemplate.execute("DELETE FROM project_team_assignments");
        jdbcTemplate.execute("DELETE FROM projects");
        jdbcTemplate.execute("DELETE FROM team_activity");
        jdbcTemplate.execute("DELETE FROM department_activity");
        jdbcTemplate.execute("DELETE FROM team_permissions");
        jdbcTemplate.execute("DELETE FROM team_lead_assignments");
        jdbcTemplate.execute("DELETE FROM team_members");
        jdbcTemplate.execute("DELETE FROM department_head_assignments");
        jdbcTemplate.execute("DELETE FROM department_members");
        jdbcTemplate.execute("DELETE FROM audit_logs");
        jdbcTemplate.execute("UPDATE departments SET head_employee_id = NULL, assistant_department_head_id = NULL, reporting_manager_id = NULL, parent_department_id = NULL");
        jdbcTemplate.execute("UPDATE employees SET reporting_manager_id = NULL, department_id = NULL");
        jdbcTemplate.execute("DELETE FROM teams");
        jdbcTemplate.execute("DELETE FROM employees");
        jdbcTemplate.execute("DELETE FROM departments");
        jdbcTemplate.execute("DELETE FROM organization_memberships");
        jdbcTemplate.execute("DELETE FROM notifications");
        jdbcTemplate.execute("DELETE FROM user_sessions");
        jdbcTemplate.execute("DELETE FROM user_security_events");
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
