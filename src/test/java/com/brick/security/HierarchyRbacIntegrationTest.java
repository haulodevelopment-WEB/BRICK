package com.brick.security;

import com.brick.activity.repository.AuditLogRepository;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.entity.OrganizationStatus;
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
import org.springframework.data.domain.PageRequest;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Full end-to-end verification of BRICK's 6-level Organizational Hierarchy & Permission Structure:
 * Owner -> Admin -> Manager (assigned scope) -> Department Head -> Team Lead -> Normal Employee.
 */
@SpringBootTest
@ActiveProfiles("test")
public class HierarchyRbacIntegrationTest {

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
    private AuditLogRepository auditLogRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;
    private Organization org;

    private User ownerUser;
    private User adminUser;
    private User managerUser;
    private User johnUser;   // Dept Head: Development
    private User sarahUser;  // Dept Head: Design
    private User alexUser;   // Team Lead: Backend Development
    private User davidUser;  // Team Lead: UI/UX Design
    private User peterUser;  // Normal Employee: Backend Development
    private User robertUser; // Normal Employee: Backend Development
    private User chloeUser;  // Normal Employee: UI/UX Design

    private Employee ownerEmp;
    private Employee managerEmp;
    private Employee johnEmp;
    private Employee sarahEmp;
    private Employee alexEmp;
    private Employee davidEmp;
    private Employee peterEmp;
    private Employee robertEmp;
    private Employee chloeEmp;

    private UUID devDeptId;
    private UUID designDeptId;
    private UUID backendTeamId;
    private UUID designTeamId;
    private UUID alphaProjectId;
    private UUID designProjectId;

    private MockHttpSession ownerSession;
    private MockHttpSession adminSession;
    private MockHttpSession managerSession;
    private MockHttpSession johnSession;
    private MockHttpSession alexSession;
    private MockHttpSession peterSession;
    private MockHttpSession robertSession;
    private MockHttpSession davidSession;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .defaultRequest(get("/").with(csrf()))
                .build();

        cleanDatabase();

        org = organizationRepository.save(Organization.builder()
                .id(UUID.randomUUID())
                .name("Brick Hierarchy Corp")
                .status(OrganizationStatus.ACTIVE)
                .build());

        ownerUser = createUser("owner@brick.test", "Olivia Owner", MembershipRole.OWNER);
        adminUser = createUser("admin@brick.test", "Aaron Admin", MembershipRole.ADMIN);
        managerUser = createUser("manager@brick.test", "Maya Manager", MembershipRole.MANAGER);
        johnUser = createUser("john@brick.test", "John Head", MembershipRole.MEMBER);
        sarahUser = createUser("sarah@brick.test", "Sarah Head", MembershipRole.MEMBER);
        alexUser = createUser("alex@brick.test", "Alex Lead", MembershipRole.MEMBER);
        davidUser = createUser("david@brick.test", "David Lead", MembershipRole.MEMBER);
        peterUser = createUser("peter@brick.test", "Peter Dev", MembershipRole.MEMBER);
        robertUser = createUser("robert@brick.test", "Robert Dev", MembershipRole.MEMBER);
        chloeUser = createUser("chloe@brick.test", "Chloe Design", MembershipRole.MEMBER);

        ownerEmp = createEmployee(ownerUser, "EMP-01", "Olivia Owner", "CEO", "Owner");
        createEmployee(adminUser, "EMP-02", "Aaron Admin", "Operations Director", "Organisation Admin");
        managerEmp = createEmployee(managerUser, "EMP-03", "Maya Manager", "Engineering Delivery Manager", "Manager");
        johnEmp = createEmployee(johnUser, "EMP-04", "John Head", "VP of Engineering", "Employee");
        sarahEmp = createEmployee(sarahUser, "EMP-05", "Sarah Head", "Head of Design", "Employee");
        alexEmp = createEmployee(alexUser, "EMP-06", "Alex Lead", "Backend Tech Lead", "Employee");
        davidEmp = createEmployee(davidUser, "EMP-07", "David Lead", "Design Lead", "Employee");
        peterEmp = createEmployee(peterUser, "EMP-08", "Peter Dev", "Backend Engineer", "Employee");
        robertEmp = createEmployee(robertUser, "EMP-09", "Robert Dev", "API Engineer", "Employee");
        chloeEmp = createEmployee(chloeUser, "EMP-10", "Chloe Design", "Product Designer", "Employee");

        ownerSession = login("owner@brick.test");
        adminSession = login("admin@brick.test");
        managerSession = login("manager@brick.test");
        johnSession = login("john@brick.test");
        alexSession = login("alex@brick.test");
        peterSession = login("peter@brick.test");
        robertSession = login("robert@brick.test");
        davidSession = login("david@brick.test");

        // Build Development Department (Head = John, Members = Alex, Peter, Robert)
        MvcResult devRes = mockMvc.perform(post("/api/departments")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Development",
                                  "description": "Core software engineering",
                                  "category": "Technical",
                                  "departmentHeadId": "%s",
                                  "visibility": "Organization-wide",
                                  "memberIds": ["%s", "%s", "%s", "%s"]
                                }
                                """.formatted(johnEmp.getId(), alexEmp.getId(), peterEmp.getId(), robertEmp.getId(), managerEmp.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        devDeptId = UUID.fromString(JsonPath.read(devRes.getResponse().getContentAsString(), "$.id"));

        // Build Design Department (Head = Sarah, Members = David, Chloe)
        MvcResult designRes = mockMvc.perform(post("/api/departments")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Design",
                                  "description": "Product and brand design",
                                  "category": "Creative",
                                  "departmentHeadId": "%s",
                                  "visibility": "Organization-wide",
                                  "memberIds": ["%s", "%s"]
                                }
                                """.formatted(sarahEmp.getId(), davidEmp.getId(), chloeEmp.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        designDeptId = UUID.fromString(JsonPath.read(designRes.getResponse().getContentAsString(), "$.id"));

        // Backend Development Team (Lead = Alex, Members = Peter, Robert)
        MvcResult backendTeamRes = mockMvc.perform(post("/api/teams")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Backend Development",
                                  "description": "Core APIs and RBAC",
                                  "departmentId": "%s",
                                  "teamLeadId": "%s",
                                  "visibility": "Organization-wide",
                                  "members": [
                                    {"employeeId": "%s", "memberRole": "Core Contributor"},
                                    {"employeeId": "%s", "memberRole": "Member"}
                                  ]
                                }
                                """.formatted(devDeptId, alexEmp.getId(), peterEmp.getId(), robertEmp.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        backendTeamId = UUID.fromString(JsonPath.read(backendTeamRes.getResponse().getContentAsString(), "$.id"));

        // UI/UX Design Team (Lead = David, Members = Chloe)
        MvcResult designTeamRes = mockMvc.perform(post("/api/teams")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "UI/UX Design",
                                  "description": "Design systems squad",
                                  "departmentId": "%s",
                                  "teamLeadId": "%s",
                                  "visibility": "Organization-wide",
                                  "members": [
                                    {"employeeId": "%s", "memberRole": "Core Contributor"}
                                  ]
                                }
                                """.formatted(designDeptId, davidEmp.getId(), chloeEmp.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        designTeamId = UUID.fromString(JsonPath.read(designTeamRes.getResponse().getContentAsString(), "$.id"));

        // Scope Maya Manager strictly to Development department (NO access to Design)
        mockMvc.perform(post("/api/settings/manager-scopes")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "%s",
                                  "scopeType": "DEPARTMENT",
                                  "targetId": "%s",
                                  "canManageWork": true,
                                  "canApproveRequests": true,
                                  "canViewAttendance": false
                                }
                                """.formatted(managerUser.getId(), devDeptId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.scopeType", is("DEPARTMENT")))
                .andExpect(jsonPath("$.targetName", is("Development")));

        // Create Project Alpha (Development / Backend Development)
        MvcResult alphaRes = mockMvc.perform(post("/api/projects")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Project Alpha",
                                  "description": "Backend RBAC rollout",
                                  "departmentId": "%s",
                                  "teamId": "%s",
                                  "ownerId": "%s"
                                }
                                """.formatted(devDeptId, backendTeamId, johnUser.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        alphaProjectId = UUID.fromString(JsonPath.read(alphaRes.getResponse().getContentAsString(), "$.id"));

        // Create Design System Overhaul (Design / UI/UX Design)
        MvcResult designProjRes = mockMvc.perform(post("/api/projects")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Design System Overhaul",
                                  "description": "Brand visual refresh",
                                  "departmentId": "%s",
                                  "teamId": "%s",
                                  "ownerId": "%s"
                                }
                                """.formatted(designDeptId, designTeamId, sarahUser.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        designProjectId = UUID.fromString(JsonPath.read(designProjRes.getResponse().getContentAsString(), "$.id"));
    }

    @Test
    @DisplayName("Enforces strict Department, Team, Employee, Privacy, Project, Task, Calendar, Activity & Insights isolation")
    void enforcesStrictHierarchyAndDataScoping() throws Exception {
        // 1. Peter (Normal Employee in Backend Development) sees ONLY Development & Backend Development
        mockMvc.perform(get("/api/departments/directory").session(peterSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].name", contains("Development")))
                .andExpect(jsonPath("$.items[*].name", not(hasItem("Design"))));

        mockMvc.perform(get("/api/departments/" + designDeptId).session(peterSession))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/teams/directory").session(peterSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].name", contains("Backend Development")))
                .andExpect(jsonPath("$.items[*].name", not(hasItem("UI/UX Design"))));

        mockMvc.perform(get("/api/teams/" + designTeamId + "/members").session(peterSession))
                .andExpect(status().isForbidden());

        // 2. Employee Directory: Peter sees Backend teammates with Limited Team Info (email masked for peer, full for self)
        mockMvc.perform(get("/api/employees").session(peterSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employees[*].fullName", hasItems("Peter Dev", "Robert Dev", "Alex Lead")))
                .andExpect(jsonPath("$.employees[*].fullName", not(hasItem("David Lead"))))
                .andExpect(jsonPath("$.employees[*].fullName", not(hasItem("Chloe Design"))));

        mockMvc.perform(get("/api/employees/" + chloeEmp.getId()).session(peterSession))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/employees/" + robertEmp.getId() + "/profile").session(peterSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.fullName", is("Robert Dev")))
                .andExpect(jsonPath("$.profile.email").value(nullValue()))
                .andExpect(jsonPath("$.tasks", hasSize(0)))
                .andExpect(jsonPath("$.transferHistory", hasSize(0)));

        // 3. Department Head (John) sees Development and can view all Development employees + projects, blocked from Design
        mockMvc.perform(get("/api/departments/" + devDeptId).session(johnSession))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/departments/" + designDeptId).session(johnSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/projects/data").session(johnSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projects[*].name", contains("Project Alpha")));

        // 4. Scoped Manager (Maya -> Development) manages Project Alpha, CANNOT view or edit Design
        mockMvc.perform(get("/api/projects/data").session(managerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projects[*].name", contains("Project Alpha")));
        mockMvc.perform(get("/api/projects/" + designProjectId + "/overview").session(managerSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/projects/" + alphaProjectId + "/specification")
                        .session(managerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Project Alpha Spec\",\"objectives\":[\"Updated by scoped Manager\"]}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/projects/" + designProjectId + "/specification")
                        .session(managerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Blocked Spec\",\"objectives\":[\"Unauthorized cross-dept edit\"]}"))
                .andExpect(status().isForbidden());

        // 5. Tasks: Peter cannot edit Robert's task, cannot assign task to Robert, cannot edit Project spec; Alex (Team Lead) CAN
        MvcResult robTaskRes = mockMvc.perform(post("/api/tasks")
                        .session(alexSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Implement JWT Guard",
                                  "column": "NOW",
                                  "priority": "HIGH",
                                  "projectId": "%s",
                                  "assigneeId": "%s"
                                }
                                """.formatted(alphaProjectId, robertUser.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        String robTaskId = JsonPath.read(robTaskRes.getResponse().getContentAsString(), "$.id");

        MvcResult desTaskRes = mockMvc.perform(post("/api/tasks")
                        .session(davidSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Design Typography Tokens",
                                  "column": "NOW",
                                  "priority": "HIGH",
                                  "projectId": "%s",
                                  "assigneeId": "%s"
                                }
                                """.formatted(designProjectId, chloeUser.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        String desTaskId = JsonPath.read(desTaskRes.getResponse().getContentAsString(), "$.id");

        // Peter CANNOT toggle or change Robert's task (403 Forbidden), nor view Design task
        mockMvc.perform(patch("/api/dashboard/tasks/" + robTaskId + "/toggle").session(peterSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/dashboard/tasks/" + robTaskId + "/status")
                        .session(peterSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/tasks/" + desTaskId).session(peterSession))
                .andExpect(status().isForbidden());

        // Peter CANNOT assign a new task to Robert (403)
        mockMvc.perform(post("/api/tasks")
                        .session(peterSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Unauthorized Assignment",
                                  "column": "NOW",
                                  "projectId": "%s",
                                  "assigneeId": "%s"
                                }
                                """.formatted(alphaProjectId, robertUser.getId())))
                .andExpect(status().isForbidden());

        // Peter CANNOT modify Project Alpha specification or lifecycle status
        mockMvc.perform(put("/api/projects/" + alphaProjectId + "/specification")
                        .session(peterSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Employee Overwrite\",\"objectives\":[\"Employee cannot overwrite spec\"]}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/dashboard/projects/" + alphaProjectId + "/status")
                        .session(peterSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isForbidden());

        // Robert CAN update his own task, and Alex (Team Lead) CAN update Robert's task
        mockMvc.perform(patch("/api/dashboard/tasks/" + robTaskId + "/toggle").session(robertSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed", is(true)));
        mockMvc.perform(patch("/api/dashboard/tasks/" + robTaskId + "/status")
                        .session(alexSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk());

        // 6. Calendar & Activity & Overview & Insights never leak Design data to Peter
        MvcResult designMeetingRes = mockMvc.perform(post("/api/calendar/events")
                        .session(davidSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Private Design Critique",
                                  "date": "%s",
                                  "startTime": "11:00",
                                  "endTime": "12:00",
                                  "project": "Design System Overhaul",
                                  "category": "meeting"
                                }
                                """.formatted(LocalDate.now().toString())))
                .andExpect(status().isCreated())
                .andReturn();
        String designMeetingId = JsonPath.read(designMeetingRes.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(get("/api/calendar/events/" + designMeetingId).session(peterSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/calendar/data").session(peterSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events[*].title", not(hasItem("Private Design Critique"))));

        // Invite Peter explicitly -> now Peter can view that invited meeting, but still cannot delete/edit it
        mockMvc.perform(post("/api/calendar/events")
                        .session(davidSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Cross-Team API & UI Sync",
                                  "date": "%s",
                                  "startTime": "14:00",
                                  "endTime": "15:00",
                                  "category": "meeting",
                                  "attendees": ["peter@brick.test"]
                                }
                                """.formatted(LocalDate.now().toString())))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/calendar/data").session(peterSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events[*].title", hasItem("Cross-Team API & UI Sync")));

        // Activity, Overview & Insights stay strictly scoped to Development
        mockMvc.perform(get("/api/activity/data").session(peterSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activities[*].targetTitle", not(hasItem("Design Typography Tokens"))));
        mockMvc.perform(get("/api/overview/data").session(peterSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projects[*].name", contains("Project Alpha")));
        mockMvc.perform(get("/api/insights/data").session(managerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.metrics.tasks.periods['30'].completedCount", containsString("of 1 tasks")));
    }

    @Test
    @DisplayName("Validates invitations, prevents privilege escalation, and exercises Settings Roles, Overrides & Ownership Transfer")
    void validatesInvitationsPermissionsAndSafeguardedOwnershipTransfer() throws Exception {
        // 1. Invitation Validation: mismatched team & department rejected with 400
        mockMvc.perform(post("/api/employees/invitations")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "mismatch@brick.test",
                                  "firstName": "Mismatch",
                                  "lastName": "User",
                                  "departmentId": "%s",
                                  "teamId": "%s",
                                  "orgRole": "MEMBER"
                                }
                                """.formatted(devDeptId, designTeamId)))
                .andExpect(status().isBadRequest());

        // Non-Owner (Admin) CANNOT invite an OWNER; Normal Employee CANNOT invite anyone
        mockMvc.perform(post("/api/employees/invitations")
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "rogue-owner@brick.test",
                                  "departmentId": "%s",
                                  "teamId": "%s",
                                  "orgRole": "OWNER"
                                }
                                """.formatted(devDeptId, backendTeamId)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/employees/invitations")
                        .session(peterSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "unauthorized@brick.test",
                                  "orgRole": "MEMBER"
                                }
                                """))
                .andExpect(status().isForbidden());

        // Valid invitation with Reporting Manager & deceptive Job Title ("Administrator") stays MEMBER
        mockMvc.perform(post("/api/employees/invitations")
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "sam.dev@brick.test",
                                  "firstName": "Sam",
                                  "lastName": "Dev",
                                  "jobTitle": "Administrator",
                                  "departmentId": "%s",
                                  "teamId": "%s",
                                  "reportingManagerId": "%s",
                                  "orgRole": "MEMBER"
                                }
                                """.formatted(devDeptId, backendTeamId, managerEmp.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orgRole", is("MEMBER")))
                .andExpect(jsonPath("$.reportingManagerName", is("Maya Manager")));

        // 2. Settings Hierarchy Roles & Permission Matrix Workbench
        mockMvc.perform(get("/api/settings/hierarchy-roles").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.owner", is(true)))
                .andExpect(jsonPath("$.modules", hasSize(14)))
                .andExpect(jsonPath("$.roles[*].roleCategory", hasItems("ORGANIZATION", "DEPARTMENT", "TEAM", "PROJECT")))
                .andExpect(jsonPath("$.managerScopes", hasSize(1)));

        // Non-Admin (Peter / Manager) CANNOT open Settings hierarchy
        mockMvc.perform(get("/api/settings/hierarchy-roles").session(peterSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/settings/hierarchy-roles").session(managerSession))
                .andExpect(status().isForbidden());

        // Owner permissions are immutable; Admin cannot modify Admin-tier or Owner roles
        mockMvc.perform(put("/api/settings/hierarchy-roles/role-owner/permissions")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modulePermissions\":{\"Settings\":{\"view\":false,\"create\":false,\"edit\":false,\"delete\":false}}}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/settings/hierarchy-roles/role-admin/permissions")
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modulePermissions\":{\"Permissions\":{\"view\":true,\"create\":true,\"edit\":true,\"delete\":true}}}"))
                .andExpect(status().isForbidden());

        // Admin cannot modify or demote the Organization Owner
        mockMvc.perform(put("/api/settings/members/" + ownerEmp.getId() + "/role")
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"Member\"}"))
                .andExpect(status().isForbidden());

        // 3. Dynamic User Permission Override: Grant Projects.CREATE to Peter -> Peter can create a project; Revoke -> 403 again
        String empProjectPayload = """
                        {"name":"Blocked Emp Project","description":"Team sprint","departmentId":"%s","teamId":"%s"}
                        """.formatted(devDeptId, backendTeamId);
        mockMvc.perform(post("/api/projects")
                        .session(peterSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(empProjectPayload))
                .andExpect(status().isForbidden());

        MvcResult ovRes = mockMvc.perform(post("/api/settings/overrides")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "%s",
                                  "moduleName": "Projects",
                                  "actionName": "CREATE",
                                  "effect": "GRANT",
                                  "reason": "Sprint delegation"
                                }
                                """.formatted(peterUser.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        String ovId = JsonPath.read(ovRes.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/projects")
                        .session(peterSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Delegated Emp Project","description":"Team sprint","departmentId":"%s","teamId":"%s"}
                                """.formatted(devDeptId, backendTeamId)))
                .andExpect(status().isCreated());

        mockMvc.perform(delete("/api/settings/overrides/" + ovId).session(ownerSession))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/projects")
                        .session(peterSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Blocked After Revoke","description":"Team sprint","departmentId":"%s","teamId":"%s"}
                                """.formatted(devDeptId, backendTeamId)))
                .andExpect(status().isForbidden());

        // 4. Safeguarded Ownership Transfer
        // Wrong password -> 400; Admin caller -> 403; Valid Owner -> 200 & old Owner becomes ADMIN
        mockMvc.perform(post("/api/settings/organization/transfer-ownership")
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetUserId": "%s",
                                  "currentPassword": "Password123!",
                                  "confirmationText": "TRANSFER"
                                }
                                """.formatted(adminUser.getId())))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/settings/organization/transfer-ownership")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetUserId": "%s",
                                  "currentPassword": "WrongPassword!",
                                  "confirmationText": "TRANSFER"
                                }
                                """.formatted(adminUser.getId())))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/settings/organization/transfer-ownership")
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetUserId": "%s",
                                  "currentPassword": "Password123!",
                                  "confirmationText": "TRANSFER",
                                  "reason": "Executive handoff"
                                }
                                """.formatted(adminUser.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transferred", is(true)))
                .andExpect(jsonPath("$.newOwnerEmail", is("admin@brick.test")));

        OrganizationMembership newOwnerMem = membershipRepository
                .findByOrganizationIdAndUserId(org.getId(), adminUser.getId()).orElseThrow();
        OrganizationMembership oldOwnerMem = membershipRepository
                .findByOrganizationIdAndUserId(org.getId(), ownerUser.getId()).orElseThrow();
        assertThat(newOwnerMem.getRole()).isEqualTo(MembershipRole.OWNER);
        assertThat(oldOwnerMem.getRole()).isEqualTo(MembershipRole.ADMIN);

        boolean hasAudit = auditLogRepository.findByOrganizationIdOrderByCreatedAtDesc(
                        org.getId(), PageRequest.of(0, 20))
                .stream()
                .anyMatch(a -> "ORGANIZATION_OWNERSHIP_TRANSFERRED".equals(a.getAction()));
        assertThat(hasAudit).isTrue();
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    private void cleanDatabase() {
        jdbcTemplate.execute("DELETE FROM user_permission_overrides");
        jdbcTemplate.execute("DELETE FROM manager_scope_assignments");
        jdbcTemplate.execute("DELETE FROM role_permissions");
        jdbcTemplate.execute("DELETE FROM inbox_action_history");
        jdbcTemplate.execute("DELETE FROM meeting_reschedule_requests");
        jdbcTemplate.execute("DELETE FROM meeting_reminders");
        jdbcTemplate.execute("DELETE FROM meeting_agenda_items");
        jdbcTemplate.execute("DELETE FROM meeting_attachments");
        jdbcTemplate.execute("DELETE FROM meeting_activity");
        jdbcTemplate.execute("DELETE FROM meeting_invitation_history");
        jdbcTemplate.execute("DELETE FROM meeting_comment_recipients");
        jdbcTemplate.execute("DELETE FROM meeting_comments");
        jdbcTemplate.execute("DELETE FROM meeting_mentions");
        jdbcTemplate.execute("DELETE FROM meeting_participants");
        jdbcTemplate.execute("DELETE FROM meetings");
        jdbcTemplate.execute("DELETE FROM inbox_items");
        jdbcTemplate.execute("DELETE FROM inbox_actions");
        jdbcTemplate.execute("DELETE FROM inbox_mutes");
        jdbcTemplate.execute("DELETE FROM inbox_follows");
        jdbcTemplate.execute("DELETE FROM inbox_preferences");
        jdbcTemplate.execute("DELETE FROM deadline_reminders");
        jdbcTemplate.execute("DELETE FROM user_pinned_projects");
        jdbcTemplate.execute("DELETE FROM workspace_role_permissions");
        jdbcTemplate.execute("DELETE FROM workspace_security_policies");
        jdbcTemplate.execute("DELETE FROM workspace_integrations");
        jdbcTemplate.execute("DELETE FROM workspace_settings");
        jdbcTemplate.execute("DELETE FROM employee_shared_documents");
        jdbcTemplate.execute("DELETE FROM employee_collaborations");
        jdbcTemplate.execute("DELETE FROM employee_responsibilities");
        jdbcTemplate.execute("DELETE FROM workspace_roles");
        jdbcTemplate.execute("DELETE FROM task_linked_documents");
        jdbcTemplate.execute("DELETE FROM project_document_collaborators");
        jdbcTemplate.execute("DELETE FROM project_documents");
        jdbcTemplate.execute("DELETE FROM project_decisions");
        jdbcTemplate.execute("DELETE FROM project_specifications");
        jdbcTemplate.execute("DELETE FROM project_members");
        jdbcTemplate.execute("DELETE FROM task_subtasks");
        jdbcTemplate.execute("DELETE FROM project_activity_comments");
        jdbcTemplate.execute("DELETE FROM project_activity_reads");
        jdbcTemplate.execute("DELETE FROM project_activity_mentions");
        jdbcTemplate.execute("DELETE FROM user_project_activity_cursors");
        jdbcTemplate.execute("DELETE FROM activity_events");
        jdbcTemplate.execute("DELETE FROM tasks");
        jdbcTemplate.execute("DELETE FROM project_milestones");
        jdbcTemplate.execute("DELETE FROM attendance_records");
        jdbcTemplate.execute("DELETE FROM calendar_commitments");
        jdbcTemplate.execute("DELETE FROM calendar_needs_scheduling");
        jdbcTemplate.execute("DELETE FROM calendar_sources");
        jdbcTemplate.execute("DELETE FROM calendar_team_availability");
        jdbcTemplate.execute("DELETE FROM calendar_events");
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
        jdbcTemplate.execute("DELETE FROM employee_transfers");
        jdbcTemplate.execute("DELETE FROM team_transfers");
        jdbcTemplate.execute("DELETE FROM invitations");
        jdbcTemplate.execute("DELETE FROM teams");
        jdbcTemplate.execute("DELETE FROM employees");
        jdbcTemplate.execute("DELETE FROM departments");
        jdbcTemplate.execute("DELETE FROM organization_memberships");
        jdbcTemplate.execute("DELETE FROM daily_updates");
        jdbcTemplate.execute("DELETE FROM notifications");
        jdbcTemplate.execute("DELETE FROM legal_acceptances");
        jdbcTemplate.execute("DELETE FROM user_profiles");
        jdbcTemplate.execute("DELETE FROM organization_addresses");
        jdbcTemplate.execute("DELETE FROM email_verifications");
        jdbcTemplate.execute("DELETE FROM users");
        jdbcTemplate.execute("DELETE FROM organizations");
    }

    private User createUser(String email, String fullName, MembershipRole role) {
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
