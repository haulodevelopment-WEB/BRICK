package com.brick.workspace;

import com.brick.department.entity.DepartmentHeadAssignment;
import com.brick.department.repository.DepartmentHeadAssignmentRepository;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.*;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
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

import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
public class WorkspaceHierarchicalScopeIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private DepartmentHeadAssignmentRepository departmentHeadAssignmentRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private TeamMemberRepository teamMemberRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;

    private Organization org;
    private Department deptA;
    private Department deptB;
    private Team teamA1;
    private Team teamB1;
    private Team archivedTeam;

    private String ownerEmail;
    private String deptAHeadEmail;
    private String teamA1LeadEmail;
    private String empB1Email;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String pwHash = passwordEncoder.encode("Secret123!");

        org = organizationRepository.save(Organization.builder()
                .name("Scope Org " + suffix)
                .status(OrganizationStatus.ACTIVE)
                .build());

        ownerEmail = "owner_" + suffix + "@brick.app";
        deptAHeadEmail = "heada_" + suffix + "@brick.app";
        teamA1LeadEmail = "leada1_" + suffix + "@brick.app";
        empB1Email = "empb1_" + suffix + "@brick.app";

        User ownerUser = createUser("Owner " + suffix, ownerEmail, pwHash, MembershipRole.OWNER);
        User deptAHeadUser = createUser("Head A " + suffix, deptAHeadEmail, pwHash, MembershipRole.MEMBER);
        User teamA1LeadUser = createUser("Lead A1 " + suffix, teamA1LeadEmail, pwHash, MembershipRole.MEMBER);
        User empB1User = createUser("Emp B1 " + suffix, empB1Email, pwHash, MembershipRole.MEMBER);

        deptA = departmentRepository.save(Department.builder()
                .organization(org).name("Department A " + suffix).status("ACTIVE").build());
        deptB = departmentRepository.save(Department.builder()
                .organization(org).name("Department B " + suffix).status("ACTIVE").build());

        Employee headAEmp = createEmployee(deptAHeadUser, "EMP-HA-" + suffix, deptA);
        Employee leadA1Emp = createEmployee(teamA1LeadUser, "EMP-LA1-" + suffix, deptA);
        Employee empB1Emp = createEmployee(empB1User, "EMP-B1-" + suffix, deptB);
        createEmployee(ownerUser, "EMP-OWN-" + suffix, deptA);

        departmentHeadAssignmentRepository.save(DepartmentHeadAssignment.builder()
                .organization(org).department(deptA).employee(headAEmp).roleType("PRIMARY").active(true).build());

        teamA1 = teamRepository.save(Team.builder()
                .organization(org).department(deptA).name("Team A1 " + suffix).code("TA1-" + suffix)
                .description("Team A1").status("ACTIVE").teamLead(leadA1Emp).build());
        teamB1 = teamRepository.save(Team.builder()
                .organization(org).department(deptB).name("Team B1 " + suffix).code("TB1-" + suffix)
                .description("Team B1").status("ACTIVE").teamLead(empB1Emp).build());
        archivedTeam = teamRepository.save(Team.builder()
                .organization(org).department(deptA).name("Archived Team " + suffix).code("ARC-" + suffix)
                .description("Archived").status("ARCHIVED").teamLead(leadA1Emp).build());

        teamMemberRepository.save(TeamMember.builder()
                .organization(org).team(teamA1).employee(leadA1Emp).memberRole("LEAD").status("ACTIVE").build());
        teamMemberRepository.save(TeamMember.builder()
                .organization(org).team(teamB1).employee(empB1Emp).memberRole("LEAD").status("ACTIVE").build());
    }

    private User createUser(String name, String email, String pwHash, MembershipRole role) {
        User u = userRepository.save(User.builder()
                .fullName(name).email(email).passwordHash(pwHash).status(UserStatus.ACTIVE).build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(org).user(u).role(role).status(MembershipStatus.ACTIVE).build());
        return u;
    }

    private Employee createEmployee(User u, String empNum, Department dept) {
        return employeeRepository.save(Employee.builder()
                .organization(org).user(u).employeeIdNumber(empNum)
                .fullName(u.getFullName()).initials("BR").email(u.getEmail())
                .jobTitle("Engineer").department(dept).departmentName(dept.getName())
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
    @DisplayName("Hierarchical Workspace filter enforces Owner, Department Head, Team Lead, and Employee scope boundaries")
    void testHierarchicalWorkspaceScopesAndIsolation() throws Exception {
        MockHttpSession ownerSession = loginAs(ownerEmail);
        MockHttpSession headASession = loginAs(deptAHeadEmail);
        MockHttpSession leadA1Session = loginAs(teamA1LeadEmail);

        // 1. Owner sees ORGANIZATION scope, both departments, active teams (not archivedTeam)
        mockMvc.perform(get("/api/workspace/scopes").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessLevel").value("ORGANIZATION"))
                .andExpect(jsonPath("$.canSelectDepartment").value(true))
                .andExpect(jsonPath("$.canSelectTeam").value(true))
                .andExpect(jsonPath("$.defaultScope.scopeType").value("ORGANIZATION"))
                .andExpect(jsonPath("$.departments", hasSize(2)))
                .andExpect(jsonPath("$.availableScopes[*].teamId", not(hasItem(archivedTeam.getId().toString()))));

        // Owner filtering by Department B returns only Department B
        mockMvc.perform(get("/api/workspace/overview")
                        .param("scopeType", "DEPARTMENT")
                        .param("departmentId", deptB.getId().toString())
                        .session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.departments", hasSize(1)))
                .andExpect(jsonPath("$.departments[0].id").value(deptB.getId().toString()));

        // Owner filtering /api/employees by Team A1 returns only Team A1 members
        mockMvc.perform(get("/api/employees")
                        .param("scopeType", "TEAM")
                        .param("teamId", teamA1.getId().toString())
                        .session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employees", hasSize(1)))
                .andExpect(jsonPath("$.employees[0].email").value(teamA1LeadEmail));

        // 2. Department Head A sees only Department A and Team A1
        mockMvc.perform(get("/api/workspace/scopes").session(headASession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessLevel").value("DEPARTMENT"))
                .andExpect(jsonPath("$.defaultScope.scopeType").value("DEPARTMENT"))
                .andExpect(jsonPath("$.defaultScope.departmentId").value(deptA.getId().toString()))
                .andExpect(jsonPath("$.departments", hasSize(1)))
                .andExpect(jsonPath("$.departments[0].id").value(deptA.getId().toString()));

        // Department Head A can filter to Team A1
        mockMvc.perform(get("/api/workspace/overview")
                        .param("scopeType", "TEAM")
                        .param("teamId", teamA1.getId().toString())
                        .session(headASession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teams", hasSize(1)));

        // Department Head A CANNOT access Department B, Team B1, or ORGANIZATION scope
        mockMvc.perform(get("/api/workspace/overview")
                        .param("scopeType", "DEPARTMENT")
                        .param("departmentId", deptB.getId().toString())
                        .session(headASession))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/employees")
                        .param("scopeType", "TEAM")
                        .param("teamId", teamB1.getId().toString())
                        .session(headASession))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/workspace/overview")
                        .param("scopeType", "ORGANIZATION")
                        .session(headASession))
                .andExpect(status().isForbidden());

        // 3. Team Lead A1 sees only TEAM scope for Team A1, and cannot see Departments/Roles/Invitations tabs
        mockMvc.perform(get("/api/workspace/scopes").session(leadA1Session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessLevel").value("TEAM"))
                .andExpect(jsonPath("$.canSelectDepartment").value(false))
                .andExpect(jsonPath("$.canViewDepartments").value(false))
                .andExpect(jsonPath("$.canManageRoles").value(false))
                .andExpect(jsonPath("$.canManageInvitations").value(false))
                .andExpect(jsonPath("$.canViewEmployees").value(true))
                .andExpect(jsonPath("$.canViewTeams").value(true))
                .andExpect(jsonPath("$.defaultScope.scopeType").value("TEAM"))
                .andExpect(jsonPath("$.defaultScope.teamId").value(teamA1.getId().toString()));

        // Team Lead A1 CANNOT escalate to DEPARTMENT or ORGANIZATION or Team B1
        mockMvc.perform(get("/api/employees")
                        .param("scopeType", "DEPARTMENT")
                        .param("departmentId", deptA.getId().toString())
                        .session(leadA1Session))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/teams/visible")
                        .param("scopeType", "TEAM")
                        .param("teamId", teamB1.getId().toString())
                        .session(leadA1Session))
                .andExpect(status().isForbidden());
    }

    @Test
    void employeeSelfScopeSeesOwnTeamAndTeammatesBasicData() throws Exception {
        MockHttpSession empB1Session = loginAs(empB1Email);

        mockMvc.perform(get("/api/teams/visible")
                        .param("scope", "MY")
                        .param("scopeType", "SELF")
                        .session(empB1Session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id").value(teamB1.getId().toString()))
                .andExpect(jsonPath("$.items[0].name").value(teamB1.getName()));

        mockMvc.perform(get("/api/teams/{id}/members", teamB1.getId())
                        .param("status", "ACTIVE")
                        .session(empB1Session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$[0].fullName").isNotEmpty())
                .andExpect(jsonPath("$[0].email").isNotEmpty());
    }

    @Test
    void roleChangeUpdatesWorkspaceScopesEvenWithoutTeamOrDepartmentAssignment() throws Exception {
        MockHttpSession ownerSession = loginAs(ownerEmail);
        MockHttpSession empSession = loginAs(empB1Email);

        String rolesJson = mockMvc.perform(get("/api/org-roles").session(ownerSession))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        com.fasterxml.jackson.databind.JsonNode rolesNode =
                new com.fasterxml.jackson.databind.ObjectMapper().readTree(rolesJson).path("roles");

        String teamLeadRoleId = null;
        String orgAdminRoleId = null;
        for (com.fasterxml.jackson.databind.JsonNode r : rolesNode) {
            if ("TEAM_LEAD".equals(r.path("code").asText())) {
                teamLeadRoleId = r.path("id").asText();
            } else if ("ORG_ADMIN".equals(r.path("code").asText())) {
                orgAdminRoleId = r.path("id").asText();
            }
        }
        assert teamLeadRoleId != null && orgAdminRoleId != null;

        Employee empB1 = employeeRepository.findByOrganizationIdAndEmailIgnoreCase(org.getId(), empB1Email).orElseThrow();

        // Promote to Team Lead (no led teams yet) -> effectiveRoleLabel = Team Lead, canViewStructure = true
        mockMvc.perform(put("/api/employees/" + empB1.getId() + "/role")
                        .with(csrf())
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleId\":\"" + teamLeadRoleId + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/workspace/scopes").session(empSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.effectiveRoleLabel").value("Team Lead"))
                .andExpect(jsonPath("$.canViewStructure").value(true));

        // Promote to Organization Admin -> effectiveRoleLabel = Organization Admin, ORGANIZATION scope, full tabs
        mockMvc.perform(put("/api/employees/" + empB1.getId() + "/role")
                        .with(csrf())
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleId\":\"" + orgAdminRoleId + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/workspace/scopes").session(empSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.effectiveRoleLabel").value("Organization Admin"))
                .andExpect(jsonPath("$.accessLevel").value("ORGANIZATION"))
                .andExpect(jsonPath("$.canViewDepartments").value(true))
                .andExpect(jsonPath("$.canManageRoles").value(true))
                .andExpect(jsonPath("$.canManageInvitations").value(true));
    }
}
