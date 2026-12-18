package com.brick.project;

import com.brick.department.entity.DepartmentHeadAssignment;
import com.brick.department.repository.DepartmentHeadAssignmentRepository;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.*;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.entity.ProjectStatusHistory;
import com.brick.project.repository.ProjectMemberRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.project.repository.ProjectStatusHistoryRepository;
import com.brick.security.entity.OrgRole;
import com.brick.security.entity.OrgRolePermission;
import com.brick.security.entity.UserRoleAssignment;
import com.brick.security.repository.OrgRolePermissionRepository;
import com.brick.security.repository.OrgRoleRepository;
import com.brick.security.repository.UserRoleAssignmentRepository;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamMember;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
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

@SpringBootTest
@ActiveProfiles("test")
public class ProjectStatusLifecycleIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private DepartmentHeadAssignmentRepository departmentHeadAssignmentRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private TeamMemberRepository teamMemberRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private ProjectMemberRepository projectMemberRepository;
    @Autowired private ProjectStatusHistoryRepository projectStatusHistoryRepository;
    @Autowired private OrgRoleRepository orgRoleRepository;
    @Autowired private OrgRolePermissionRepository orgRolePermissionRepository;
    @Autowired private UserRoleAssignmentRepository userRoleAssignmentRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;

    private Organization org;
    private Department engDept;
    private Department designDept;
    private Team backendTeam;
    private Team uiTeam;

    private User ownerUser;
    private User engHeadUser;
    private User designHeadUser;
    private User teamLeadUser;
    private User teamMemberUser;
    private User unrelatedMemberUser;
    private User inactiveUser;

    private String ownerEmail;
    private String engHeadEmail;
    private String designHeadEmail;
    private String teamLeadEmail;
    private String teamMemberEmail;
    private String unrelatedMemberEmail;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String pwHash = passwordEncoder.encode("Secret123!");

        org = organizationRepository.save(Organization.builder()
                .name("Lifecycle Org " + suffix)
                .status(OrganizationStatus.ACTIVE)
                .build());

        ownerEmail = "owner_" + suffix + "@brick.app";
        engHeadEmail = "enghead_" + suffix + "@brick.app";
        designHeadEmail = "deshead_" + suffix + "@brick.app";
        teamLeadEmail = "lead_" + suffix + "@brick.app";
        teamMemberEmail = "member_" + suffix + "@brick.app";
        unrelatedMemberEmail = "other_" + suffix + "@brick.app";

        ownerUser = createUserAndMember("Owner " + suffix, ownerEmail, pwHash, MembershipRole.OWNER, UserStatus.ACTIVE);
        engHeadUser = createUserAndMember("Eng Head " + suffix, engHeadEmail, pwHash, MembershipRole.MEMBER, UserStatus.ACTIVE);
        designHeadUser = createUserAndMember("Design Head " + suffix, designHeadEmail, pwHash, MembershipRole.MEMBER, UserStatus.ACTIVE);
        teamLeadUser = createUserAndMember("Backend Lead " + suffix, teamLeadEmail, pwHash, MembershipRole.MEMBER, UserStatus.ACTIVE);
        teamMemberUser = createUserAndMember("Backend Dev " + suffix, teamMemberEmail, pwHash, MembershipRole.MEMBER, UserStatus.ACTIVE);
        unrelatedMemberUser = createUserAndMember("UI Dev " + suffix, unrelatedMemberEmail, pwHash, MembershipRole.MEMBER, UserStatus.ACTIVE);
        inactiveUser = createUserAndMember("Inactive Lead " + suffix, "inactive_" + suffix + "@brick.app", pwHash, MembershipRole.MEMBER, UserStatus.INACTIVE);

        engDept = departmentRepository.save(Department.builder()
                .organization(org).name("Engineering " + suffix).status("ACTIVE").build());
        designDept = departmentRepository.save(Department.builder()
                .organization(org).name("Design " + suffix).status("ACTIVE").build());

        Employee engHeadEmp = createEmployee(engHeadUser, "EMP-EH-" + suffix, engDept, "Department Head");
        Employee designHeadEmp = createEmployee(designHeadUser, "EMP-DH-" + suffix, designDept, "Department Head");
        Employee leadEmp = createEmployee(teamLeadUser, "EMP-TL-" + suffix, engDept, "Team Lead");
        Employee memberEmp = createEmployee(teamMemberUser, "EMP-TM-" + suffix, engDept, "Engineer");
        Employee otherEmp = createEmployee(unrelatedMemberUser, "EMP-OT-" + suffix, designDept, "Designer");

        departmentHeadAssignmentRepository.save(DepartmentHeadAssignment.builder()
                .organization(org).department(engDept).employee(engHeadEmp).roleType("PRIMARY").active(true).build());
        departmentHeadAssignmentRepository.save(DepartmentHeadAssignment.builder()
                .organization(org).department(designDept).employee(designHeadEmp).roleType("PRIMARY").active(true).build());

        backendTeam = teamRepository.save(Team.builder()
                .organization(org).department(engDept).name("Backend " + suffix).code("BE-" + suffix)
                .description("Backend Engineering Team").status("ACTIVE").teamLead(leadEmp).build());
        uiTeam = teamRepository.save(Team.builder()
                .organization(org).department(designDept).name("UI " + suffix).code("UI-" + suffix)
                .description("UI Design Team").status("ACTIVE").teamLead(otherEmp).build());

        teamMemberRepository.save(TeamMember.builder()
                .organization(org).team(backendTeam).employee(leadEmp).memberRole("LEAD").status("ACTIVE").build());
        teamMemberRepository.save(TeamMember.builder()
                .organization(org).team(backendTeam).employee(memberEmp).memberRole("MEMBER").status("ACTIVE").build());
        teamMemberRepository.save(TeamMember.builder()
                .organization(org).team(uiTeam).employee(otherEmp).memberRole("LEAD").status("ACTIVE").build());
    }

    private User createUserAndMember(String name, String email, String pwHash, MembershipRole role, UserStatus status) {
        User u = userRepository.save(User.builder()
                .fullName(name).email(email).passwordHash(pwHash).status(status).build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(org).user(u).role(role).status(MembershipStatus.ACTIVE).build());
        return u;
    }

    private Employee createEmployee(User u, String empNum, Department dept, String jobTitle) {
        return employeeRepository.save(Employee.builder()
                .organization(org).user(u).employeeIdNumber(empNum)
                .fullName(u.getFullName()).initials("BR").email(u.getEmail())
                .jobTitle(jobTitle).department(dept).departmentName(dept.getName())
                .companyName(org.getName()).status("ACTIVE").build());
    }

    private MockHttpSession loginAs(String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Secret123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    @Test
    @DisplayName("Creation forces ACTIVE, grants team/lead/dept-head access, blocks unrelated teams, and enforces status lifecycle")
    void testProjectCreationStatusAndAccessLifecycle() throws Exception {
        MockHttpSession ownerSession = loginAs(ownerEmail);
        MockHttpSession leadSession = loginAs(teamLeadEmail);
        MockHttpSession memberSession = loginAs(teamMemberEmail);
        MockHttpSession engHeadSession = loginAs(engHeadEmail);
        MockHttpSession designHeadSession = loginAs(designHeadEmail);
        MockHttpSession otherSession = loginAs(unrelatedMemberEmail);

        // 1. Validation: team/department mismatch rejected
        mockMvc.perform(post("/api/projects").session(ownerSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Mismatch Proj\",\"description\":\"Desc\",\"departmentId\":\"" + designDept.getId()
                                + "\",\"teamId\":\"" + backendTeam.getId() + "\",\"teamLeadId\":\"" + teamLeadUser.getId()
                                + "\",\"startDate\":\"" + LocalDate.now() + "\",\"dueDate\":\"" + LocalDate.now().plusDays(10) + "\"}"))
                .andExpect(status().isBadRequest());

        // 2. Validation: inactive Team Lead rejected
        mockMvc.perform(post("/api/projects").session(ownerSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Inactive Lead Proj\",\"description\":\"Desc\",\"departmentId\":\"" + engDept.getId()
                                + "\",\"teamId\":\"" + backendTeam.getId() + "\",\"teamLeadId\":\"" + inactiveUser.getId()
                                + "\",\"startDate\":\"" + LocalDate.now() + "\",\"dueDate\":\"" + LocalDate.now().plusDays(10) + "\"}"))
                .andExpect(status().isBadRequest());

        // 3. Create project: frontend sends status=ON_HOLD, backend must force ACTIVE
        String createPayload = "{"
                + "\"name\":\"Core Lifecycle Project\","
                + "\"description\":\"End-to-end lifecycle test\","
                + "\"departmentId\":\"" + engDept.getId() + "\","
                + "\"teamId\":\"" + backendTeam.getId() + "\","
                + "\"teamLeadId\":\"" + teamLeadUser.getId() + "\","
                + "\"status\":\"ON_HOLD\","
                + "\"startDate\":\"" + LocalDate.now() + "\","
                + "\"dueDate\":\"" + LocalDate.now().plusDays(14) + "\""
                + "}";

        MvcResult createRes = mockMvc.perform(post("/api/projects").session(ownerSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.statusLabel").value("Active"))
                .andReturn();

        String body = createRes.getResponse().getContentAsString();
        String projectId = body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");
        UUID projUuid = UUID.fromString(projectId);

        assertThat(projectRepository.findById(projUuid)).get()
                .extracting(p -> p.getStatus())
                .isEqualTo(ProjectStatus.ACTIVE);
        assertThat(projectMemberRepository.existsByProjectIdAndUserId(projUuid, teamLeadUser.getId())).isTrue();

        // 4. Automatic visibility: team member, team lead, dept head see it; unrelated team & unrelated dept head get 403
        mockMvc.perform(get("/api/projects/" + projectId).session(memberSession)).andExpect(status().isOk());
        mockMvc.perform(get("/api/projects/" + projectId).session(leadSession)).andExpect(status().isOk());
        mockMvc.perform(get("/api/projects/" + projectId).session(engHeadSession)).andExpect(status().isOk());
        mockMvc.perform(get("/api/projects/" + projectId).session(otherSession)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/projects/" + projectId).session(designHeadSession)).andExpect(status().isForbidden());

        // 5. Ordinary team member cannot change status
        mockMvc.perform(patch("/api/projects/" + projectId + "/status").session(memberSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ON_HOLD\",\"reason\":\"Attempting unauthorized pause\"}"))
                .andExpect(status().isForbidden());

        // 6. ON_HOLD requires a reason
        mockMvc.perform(patch("/api/projects/" + projectId + "/status").session(leadSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ON_HOLD\",\"reason\":\"\"}"))
                .andExpect(status().isBadRequest());

        // 7. Team Lead transitions ACTIVE -> ON_HOLD with reason
        mockMvc.perform(patch("/api/projects/" + projectId + "/status").session(leadSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ON_HOLD\",\"reason\":\"Waiting on API contract\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ON_HOLD"))
                .andExpect(jsonPath("$.statusLabel").value("On Hold"));

        // Task creation blocked while ON_HOLD
        mockMvc.perform(post("/api/tasks").session(leadSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Blocked Task\",\"projectId\":\"" + projectId + "\",\"column\":\"NOW\"}"))
                .andExpect(status().isBadRequest());

        // 8. Department Head transitions ON_HOLD -> COMPLETED (reason optional)
        mockMvc.perform(patch("/api/projects/" + projectId + "/status").session(engHeadSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.statusLabel").value("Complete"));

        // Invalid transition COMPLETED -> ON_HOLD rejected
        mockMvc.perform(patch("/api/projects/" + projectId + "/status").session(engHeadSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ON_HOLD\",\"reason\":\"Cannot pause completed\"}"))
                .andExpect(status().isBadRequest());

        // Reopen COMPLETED -> ACTIVE requires a reason
        mockMvc.perform(patch("/api/projects/" + projectId + "/status").session(engHeadSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isBadRequest());

        // Reopen COMPLETED -> ACTIVE with reason succeeds
        mockMvc.perform(patch("/api/projects/" + projectId + "/status").session(engHeadSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\",\"reason\":\"Follow-up sprint approved\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        // 9. Status history recorded (3 transitions)
        mockMvc.perform(get("/api/projects/" + projectId + "/status-history").session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));

        assertThat(projectStatusHistoryRepository.findByOrganizationIdAndProjectIdWithActor(org.getId(), projUuid))
                .hasSize(3)
                .extracting(ProjectStatusHistory::getNewStatus)
                .containsExactly("ACTIVE", "COMPLETED", "ON_HOLD");
    }

    @Test
    @DisplayName("Team Lead and Team Members with V38 EMPLOYEE (PERSONAL scope) role automatically see assigned team project")
    void testEmployeeAndTeamLeadWithPersonalV38ScopeSeeAssignedProject() throws Exception {
        OrgRole employeeRole = orgRoleRepository.save(OrgRole.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .code("EMPLOYEE")
                .name("Employee")
                .description("Standard employee role")
                .roleType("SYSTEM")
                .accessLevel(1)
                .accessScope("PERSONAL")
                .status("ACTIVE")
                .build());
        orgRolePermissionRepository.save(OrgRolePermission.builder()
                .id(UUID.randomUUID())
                .role(employeeRole)
                .permissionCode("PROJECT_VIEW")
                .build());

        for (User u : new User[]{teamLeadUser, teamMemberUser, unrelatedMemberUser}) {
            userRoleAssignmentRepository.save(UserRoleAssignment.builder()
                    .id(UUID.randomUUID())
                    .organization(org)
                    .user(u)
                    .role(employeeRole)
                    .assignedBy(ownerUser)
                    .status("ACTIVE")
                    .build());
        }

        MockHttpSession ownerSession = loginAs(ownerEmail);
        MockHttpSession leadSession = loginAs(teamLeadEmail);
        MockHttpSession memberSession = loginAs(teamMemberEmail);
        MockHttpSession otherSession = loginAs(unrelatedMemberEmail);

        String createPayload = "{"
                + "\"name\":\"Team Visible Project\","
                + "\"description\":\"Should be visible to assigned team lead and members\","
                + "\"departmentId\":\"" + engDept.getId() + "\","
                + "\"teamId\":\"" + backendTeam.getId() + "\","
                + "\"teamLeadId\":\"" + teamLeadUser.getId() + "\","
                + "\"startDate\":\"" + LocalDate.now() + "\","
                + "\"dueDate\":\"" + LocalDate.now().plusDays(14) + "\""
                + "}";

        MvcResult createRes = mockMvc.perform(post("/api/projects").session(ownerSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isCreated())
                .andReturn();
        String projectId = createRes.getResponse().getContentAsString().replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        // Assigned Team Lead sees project in list, detail, and Today hero
        mockMvc.perform(get("/api/projects").session(leadSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(projectId)));
        mockMvc.perform(get("/api/projects/" + projectId).session(leadSession))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/dashboard/data").session(leadSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.heroPriority.projectId").value(projectId));

        // Assigned Team Member sees project in list, detail, and Today hero
        mockMvc.perform(get("/api/projects").session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(projectId)));
        mockMvc.perform(get("/api/projects/" + projectId).session(memberSession))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/dashboard/data").session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.heroPriority.projectId").value(projectId));

        // Unrelated team member (also EMPLOYEE) cannot see the project
        mockMvc.perform(get("/api/projects").session(otherSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", not(hasItem(projectId))));
        mockMvc.perform(get("/api/projects/" + projectId).session(otherSession))
                .andExpect(status().isForbidden());

        // Transition project to ON_HOLD: Team Lead and Team Member still see it in Projects and Today dashboard
        mockMvc.perform(patch("/api/projects/" + projectId + "/status").session(leadSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ON_HOLD\",\"reason\":\"Paused for dependency\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/projects").session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(projectId)));
        mockMvc.perform(get("/api/dashboard/data").session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.heroPriority.projectId").value(projectId))
                .andExpect(jsonPath("$.heroPriority.projectStatus").value("ON_HOLD"));
        mockMvc.perform(get("/api/dashboard/data").session(leadSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.heroPriority.projectId").value(projectId))
                .andExpect(jsonPath("$.heroPriority.projectStatus").value("ON_HOLD"));
    }
}
