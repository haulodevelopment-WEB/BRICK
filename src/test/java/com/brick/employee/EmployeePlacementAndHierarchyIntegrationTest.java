package com.brick.employee;

import com.brick.employee.entity.Employee;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.*;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.security.OrganizationAccessService;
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
public class EmployeePlacementAndHierarchyIntegrationTest {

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
    private User headUser;
    private User leadUser;
    private User emmaUser;
    private User unassignedUser;

    private Employee ownerEmp;
    private Employee headEmp;
    private Employee leadEmp;
    private Employee emmaEmp;

    private UUID designDeptId;
    private UUID productDesignTeamId;

    private MockHttpSession ownerSession;
    private MockHttpSession emmaSession;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .defaultRequest(get("/").with(csrf()))
                .build();

        cleanDatabase();

        org = organizationRepository.save(Organization.builder()
                .id(UUID.randomUUID())
                .name("Brick Hierarchy HQ")
                .status(OrganizationStatus.ACTIVE)
                .build());

        ownerUser = createOrgUser("owner.h@brick.test", "Olivia Owner", MembershipRole.OWNER);
        adminUser = createOrgUser("admin.h@brick.test", "James Miller", MembershipRole.ADMIN);
        headUser = createOrgUser("sarah.h@brick.test", "Sarah Johnson", MembershipRole.MEMBER);
        leadUser = createOrgUser("david.h@brick.test", "David Carter", MembershipRole.MEMBER);
        emmaUser = createOrgUser("emma.h@brick.test", "Emma Wilson", MembershipRole.MEMBER);
        unassignedUser = createOrgUser("unassigned.h@brick.test", "Noah Pending", MembershipRole.MEMBER);

        ownerEmp = createEmployee(ownerUser, "EMP-01", "Olivia Owner", "Founder", "Owner", null);
        createEmployee(adminUser, "EMP-02", "James Miller", "Operations Admin", "Admin", ownerEmp);
        headEmp = createEmployee(headUser, "EMP-03", "Sarah Johnson", "Head of Design", "Employee", ownerEmp);
        leadEmp = createEmployee(leadUser, "EMP-04", "David Carter", "Design Lead", "Employee", headEmp);
        // Senior UI/UX Designer job title must NOT grant Team Lead permissions (remains Level 01 Employee)
        emmaEmp = createEmployee(emmaUser, "EMP-05", "Emma Wilson", "Senior UI/UX Designer", "Employee", leadEmp);
        createEmployee(unassignedUser, "EMP-06", "Noah Pending", "Product Analyst", "Employee", null);

        ownerSession = login("owner.h@brick.test");
        emmaSession = login("emma.h@brick.test");

        MvcResult deptRes = mockMvc.perform(post("/api/departments")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Design",
                                  "code": "DES",
                                  "description": "Product and brand design",
                                  "departmentHeadId": "%s",
                                  "memberIds": ["%s", "%s"]
                                }
                                """.formatted(headEmp.getId(), leadEmp.getId(), emmaEmp.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        designDeptId = UUID.fromString(JsonPath.read(deptRes.getResponse().getContentAsString(), "$.id"));

        MvcResult team1Res = mockMvc.perform(post("/api/teams")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Product Design",
                                  "code": "PD",
                                  "description": "Core UI/UX",
                                  "departmentId": "%s",
                                  "teamLeadId": "%s",
                                  "visibility": "Organization-wide",
                                  "members": [{"employeeId": "%s", "memberRole": "Senior Designer"}]
                                }
                                """.formatted(designDeptId, leadEmp.getId(), emmaEmp.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        productDesignTeamId = UUID.fromString(JsonPath.read(team1Res.getResponse().getContentAsString(), "$.id"));

        // Second team in same department where Emma also belongs (multi-team support)
        mockMvc.perform(post("/api/teams")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Brand Systems",
                                  "code": "BS",
                                  "description": "Visual identity",
                                  "departmentId": "%s",
                                  "teamLeadId": "%s",
                                  "visibility": "Organization-wide",
                                  "members": [{"employeeId": "%s", "memberRole": "Contributor"}]
                                }
                                """.formatted(designDeptId, leadEmp.getId(), emmaEmp.getId())))
                .andExpect(status().isCreated());
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    @Test
    @DisplayName("Separates job title from access level and resolves full placement + reporting chain")
    void shouldResolvePlacementAndReportingHierarchy() throws Exception {
        // Seed standard roles first
        mockMvc.perform(get("/api/org-roles").session(ownerSession))
                .andExpect(status().isOk());

        // Emma is Level 01 Employee even with Senior UI/UX Designer title
        mockMvc.perform(get("/api/employees/" + emmaEmp.getId() + "/organization-placement").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessLevel", is(1)))
                .andExpect(jsonPath("$.accessLevelLabel", is("LEVEL 01")))
                .andExpect(jsonPath("$.accessRoleName", is("Employee")))
                .andExpect(jsonPath("$.jobTitle", is("Senior UI/UX Designer")))
                .andExpect(jsonPath("$.departmentName", is("Design")))
                .andExpect(jsonPath("$.departmentHeadName", is("Sarah Johnson")))
                .andExpect(jsonPath("$.teamLeadName", is("David Carter")))
                .andExpect(jsonPath("$.organizationOwnerName", is("Olivia Owner")))
                .andExpect(jsonPath("$.reportingManagerName", is("David Carter")))
                .andExpect(jsonPath("$.teams", hasSize(2)))
                .andExpect(jsonPath("$.unassigned", is(false)));

        // Reporting hierarchy walks Level 05 -> Level 03 -> Level 02 -> Level 01
        mockMvc.perform(get("/api/employees/" + emmaEmp.getId() + "/reporting-hierarchy").session(emmaSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chain[*].fullName", contains(
                        "Olivia Owner", "Sarah Johnson", "David Carter", "Emma Wilson")))
                .andExpect(jsonPath("$.chain[*].accessLevel", contains(5, 3, 2, 1)));

        // Directory filters by level and unassigned status accurately
        mockMvc.perform(get("/api/employees?accessLevel=5").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employees", hasSize(1)))
                .andExpect(jsonPath("$.employees[0].fullName", is("Olivia Owner")));

        mockMvc.perform(get("/api/employees?teamId=" + productDesignTeamId).session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employees[*].fullName", hasItems("David Carter", "Emma Wilson")));

        mockMvc.perform(get("/api/employees?unassigned=true").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employees[*].fullName", hasItem("Noah Pending")))
                .andExpect(jsonPath("$.employees[*].fullName", not(hasItem("Emma Wilson"))));
    }

    @Test
    @DisplayName("Builds expandable org tree showing multi-team members and enforces visibility rules")
    void shouldReturnAuthorizedOrganizationHierarchy() throws Exception {
        mockMvc.perform(get("/api/workspace/organization-hierarchy").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organizationName", is("Brick Hierarchy HQ")))
                .andExpect(jsonPath("$.owner.fullName", is("Olivia Owner")))
                .andExpect(jsonPath("$.owner.accessLevel", is(5)))
                .andExpect(jsonPath("$.orgAdmins[0].fullName", is("James Miller")))
                .andExpect(jsonPath("$.departments[0].departmentName", is("Design")))
                .andExpect(jsonPath("$.departments[0].departmentHead.fullName", is("Sarah Johnson")))
                .andExpect(jsonPath("$.departments[0].teams", hasSize(2)))
                .andExpect(jsonPath("$.departments[0].teams[0].members[*].fullName", hasItem("Emma Wilson")))
                .andExpect(jsonPath("$.departments[0].teams[1].members[*].fullName", hasItem("Emma Wilson")))
                .andExpect(jsonPath("$.unassignedEmployees[*].fullName", hasItem("Noah Pending")));

        // Normal employee Emma cannot see unassigned outsider Noah in unauthorized organization-wide view
        mockMvc.perform(get("/api/workspace/organization-hierarchy").session(emmaSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.departments[0].departmentName", is("Design")))
                .andExpect(jsonPath("$.unassignedEmployees", hasSize(0)));
    }

    @Test
    @DisplayName("Updates reporting manager with history preservation and synchronizes role reassignment")
    void shouldUpdateReportingManagerAndRoleCleanly() throws Exception {
        String rolesJson = mockMvc.perform(get("/api/org-roles").session(ownerSession))
                .andReturn().getResponse().getContentAsString();
        String teamLeadRoleId = JsonPath.read(rolesJson, "$.roles[?(@.code=='TEAM_LEAD')].id")
                .toString().replaceAll("[\\[\\]\"]", "");

        // 1. Emma cannot change her own reporting manager (403 Forbidden)
        mockMvc.perform(put("/api/employees/" + emmaEmp.getId() + "/reporting-manager")
                        .session(emmaSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reportingManagerId": "%s",
                                  "reason": "Self update"
                                }
                                """.formatted(headEmp.getId())))
                .andExpect(status().isForbidden());

        // 2. Owner cannot make employee report to themselves (400 BadRequest)
        mockMvc.perform(put("/api/employees/" + emmaEmp.getId() + "/reporting-manager")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reportingManagerId": "%s",
                                  "reason": "Invalid self loop"
                                }
                                """.formatted(emmaEmp.getId())))
                .andExpect(status().isBadRequest());

        // 3. Owner changes Emma's reporting manager to Sarah Johnson (Dept Head) -> historical row preserved
        mockMvc.perform(put("/api/employees/" + emmaEmp.getId() + "/reporting-manager")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reportingManagerId": "%s",
                                  "relationshipType": "DIRECT_MANAGER",
                                  "reason": "Direct reporting line to Head of Design"
                                }
                                """.formatted(headEmp.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportingManagerName", is("Sarah Johnson")));

        mockMvc.perform(get("/api/employees/" + emmaEmp.getId() + "/reporting-hierarchy").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.history", hasSize(2)))
                .andExpect(jsonPath("$.history[0].managerName", is("Sarah Johnson")))
                .andExpect(jsonPath("$.history[0].status", is("ACTIVE")))
                .andExpect(jsonPath("$.history[1].managerName", is("David Carter")))
                .andExpect(jsonPath("$.history[1].status", is("ENDED")));

        // 4. Promote Emma's access role via PUT /api/employees/{id}/role and verify level syncs automatically
        mockMvc.perform(put("/api/employees/" + emmaEmp.getId() + "/role")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "roleId": "%s",
                                  "reason": "Promoted to Team Lead"
                                }
                                """.formatted(teamLeadRoleId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessLevel", is(2)))
                .andExpect(jsonPath("$.roleName", is("Team Lead")));

        mockMvc.perform(get("/api/employees/" + emmaEmp.getId() + "/organization-placement").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessLevel", is(2)))
                .andExpect(jsonPath("$.accessLevelLabel", is("LEVEL 02")))
                .andExpect(jsonPath("$.jobTitle", is("Senior UI/UX Designer")));

        mockMvc.perform(get("/api/employees/" + emmaEmp.getId() + "/profile").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessLevel", is(2)))
                .andExpect(jsonPath("$.accessLevelLabel", is("LEVEL 02")))
                .andExpect(jsonPath("$.accessRoleCode", is("TEAM_LEAD")))
                .andExpect(jsonPath("$.accessRoleName", is("Team Lead")))
                .andExpect(jsonPath("$.operationalRoleLabel", is("Team Lead")));
    }

    private void cleanDatabase() {
        jdbcTemplate.execute("DELETE FROM role_change_history");
        jdbcTemplate.execute("DELETE FROM user_role_assignments");
        jdbcTemplate.execute("DELETE FROM org_role_permissions");
        jdbcTemplate.execute("DELETE FROM role_scope_assignments");
        jdbcTemplate.execute("DELETE FROM org_roles");
        jdbcTemplate.execute("DELETE FROM reporting_relationships");
        jdbcTemplate.execute("DELETE FROM team_activity");
        jdbcTemplate.execute("DELETE FROM team_permissions");
        jdbcTemplate.execute("DELETE FROM team_lead_assignments");
        jdbcTemplate.execute("DELETE FROM team_members");
        jdbcTemplate.execute("DELETE FROM department_activity");
        jdbcTemplate.execute("DELETE FROM department_head_assignments");
        jdbcTemplate.execute("DELETE FROM department_members");
        jdbcTemplate.execute("DELETE FROM activity_events");
        jdbcTemplate.execute("DELETE FROM audit_logs");
        jdbcTemplate.execute("UPDATE departments SET head_employee_id = NULL, assistant_department_head_id = NULL, reporting_manager_id = NULL, parent_department_id = NULL");
        jdbcTemplate.execute("UPDATE employees SET reporting_manager_id = NULL, department_id = NULL");
        jdbcTemplate.execute("DELETE FROM teams");
        jdbcTemplate.execute("DELETE FROM employees");
        jdbcTemplate.execute("DELETE FROM departments");
        jdbcTemplate.execute("DELETE FROM organization_memberships");
        jdbcTemplate.execute("DELETE FROM notifications");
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

    private Employee createEmployee(User u, String code, String name, String jobTitle, String roleTitle, Employee manager) {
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
                .reportingManager(manager)
                .reportingManagerName(manager != null ? manager.getFullName() : null)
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
