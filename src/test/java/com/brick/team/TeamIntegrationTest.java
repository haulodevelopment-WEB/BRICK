package com.brick.team;

import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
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

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
public class TeamIntegrationTest {

  @Autowired
  private WebApplicationContext context;

  private MockMvc mockMvc;

  @Autowired
  private UserRepository userRepository;

  @Autowired
  private OrganizationRepository organizationRepository;

  @Autowired
  private OrganizationMembershipRepository membershipRepository;

  @Autowired
  private DepartmentRepository departmentRepository;

  @Autowired
  private EmployeeRepository employeeRepository;

  @Autowired
  private PasswordEncoder passwordEncoder;

  @Autowired
  private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

  private Organization orgAlpha;
  private Organization orgBeta;
  private User userAlpha;
  private User userBeta;
  private Employee empAlphaLead;
  private Employee empAlphaMember;
  private Department deptAlpha;
  private Department deptBeta;
  private Employee empBetaLead;
  private MockHttpSession sessionAlpha;
  private MockHttpSession sessionBeta;

  @BeforeEach
  public void setUp() throws Exception {
    mockMvc = MockMvcBuilders.webAppContextSetup(context)
        .apply(SecurityMockMvcConfigurers.springSecurity())
        .defaultRequest(get("/").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
        .build();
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
    jdbcTemplate.execute(
        "UPDATE departments SET head_employee_id = NULL, assistant_department_head_id = NULL, reporting_manager_id = NULL, parent_department_id = NULL");
    jdbcTemplate.execute("UPDATE employees SET department_id = NULL");
    jdbcTemplate.execute("DELETE FROM employee_transfers");
    jdbcTemplate.execute("DELETE FROM team_transfers");
    jdbcTemplate.execute("DELETE FROM teams");
    jdbcTemplate.execute("DELETE FROM employees");
    jdbcTemplate.execute("DELETE FROM departments");
    jdbcTemplate.execute("DELETE FROM organization_memberships");
    jdbcTemplate.execute("DELETE FROM daily_updates");
    jdbcTemplate.execute("DELETE FROM notifications");
    jdbcTemplate.execute("DELETE FROM legal_acceptances");
    jdbcTemplate.execute("DELETE FROM user_profiles");
    jdbcTemplate.execute("DELETE FROM users");
    jdbcTemplate.execute("DELETE FROM organizations");

    // Create Org Alpha
    orgAlpha = organizationRepository.save(Organization.builder()
        .id(UUID.randomUUID())
        .name("Acme Co")
        .status(OrganizationStatus.ACTIVE)
        .build());

    // Create Org Beta
    orgBeta = organizationRepository.save(Organization.builder()
        .id(UUID.randomUUID())
        .name("Beta Global")
        .status(OrganizationStatus.ACTIVE)
        .build());

    // Create User Alpha
    userAlpha = userRepository.save(User.builder()
        .id(UUID.randomUUID())
        .email("alpha_lead@acme.co")
        .passwordHash(passwordEncoder.encode("Password123!"))
        .fullName("Alex Lead")
        .status(UserStatus.ACTIVE)
        .build());

    membershipRepository.save(OrganizationMembership.builder()
        .id(UUID.randomUUID())
        .organization(orgAlpha)
        .user(userAlpha)
        .role(MembershipRole.OWNER)
        .status(MembershipStatus.ACTIVE)
        .build());

    // Create User Beta
    userBeta = userRepository.save(User.builder()
        .id(UUID.randomUUID())
        .email("beta_lead@betaglobal.com")
        .passwordHash(passwordEncoder.encode("Password123!"))
        .fullName("Brenda Beta")
        .status(UserStatus.ACTIVE)
        .build());

    membershipRepository.save(OrganizationMembership.builder()
        .id(UUID.randomUUID())
        .organization(orgBeta)
        .user(userBeta)
        .role(MembershipRole.OWNER)
        .status(MembershipStatus.ACTIVE)
        .build());

    // Department Alpha
    deptAlpha = departmentRepository.save(Department.builder()
        .id(UUID.randomUUID())
        .organization(orgAlpha)
        .name("Engineering")
        .subtitle("Core Software & Infrastructure")
        .build());

    // Department Beta
    deptBeta = departmentRepository.save(Department.builder()
        .id(UUID.randomUUID())
        .organization(orgBeta)
        .name("Engineering")
        .subtitle("Beta Technology")
        .build());

    // Employees Alpha
    empAlphaLead = employeeRepository.save(Employee.builder()
        .id(UUID.randomUUID())
        .organization(orgAlpha)
        .user(userAlpha)
        .fullName("Alex Lead")
        .email("alex.lead@acme.co")
        .jobTitle("Engineering Director")
        .department(deptAlpha)
        .departmentName("Engineering")
        .initials("AL")
        .cardTheme("blue")
        .status("ACTIVE")
        .build());

    empAlphaMember = employeeRepository.save(Employee.builder()
        .id(UUID.randomUUID())
        .organization(orgAlpha)
        .fullName("Dev Sarah")
        .email("sarah@acme.co")
        .jobTitle("Senior Engineer")
        .department(deptAlpha)
        .departmentName("Engineering")
        .initials("DS")
        .cardTheme("green")
        .status("ACTIVE")
        .build());

    // Employee Beta
    empBetaLead = employeeRepository.save(Employee.builder()
        .id(UUID.randomUUID())
        .organization(orgBeta)
        .user(userBeta)
        .fullName("Brenda Beta")
        .email("brenda@betaglobal.com")
        .jobTitle("VP Engineering")
        .department(deptBeta)
        .departmentName("Engineering")
        .initials("BB")
        .cardTheme("lavender")
        .status("ACTIVE")
        .build());

    // Authenticate Sessions
    MvcResult authAlpha = mockMvc.perform(post("/api/auth/login")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"email\":\"alpha_lead@acme.co\",\"password\":\"Password123!\"}"))
        .andExpect(status().isOk())
        .andReturn();
    sessionAlpha = (MockHttpSession) authAlpha.getRequest().getSession();

    MvcResult authBeta = mockMvc.perform(post("/api/auth/login")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"email\":\"beta_lead@betaglobal.com\",\"password\":\"Password123!\"}"))
        .andExpect(status().isOk())
        .andReturn();
    sessionBeta = (MockHttpSession) authBeta.getRequest().getSession();
  }

  @Test
  @DisplayName("Should retrieve team creation options with departments, employees, and categories")
  void testGetTeamOptions() throws Exception {
    mockMvc.perform(get("/api/teams/options")
        .session(sessionAlpha))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.departments", hasSize(greaterThanOrEqualTo(1))))
        .andExpect(jsonPath("$.departments[0].name", is("Engineering")))
        .andExpect(jsonPath("$.employees", hasSize(greaterThanOrEqualTo(2))))
        .andExpect(jsonPath("$.categories", hasItem("Development")))
        .andExpect(jsonPath("$.visibilityOptions", hasItem("Organization-wide")))
        .andExpect(jsonPath("$.defaultPermissions", hasItem("View Projects")))
        .andExpect(jsonPath("$.memberRoles", hasItem("Team Lead")));
  }

  @Test
  @DisplayName("Should successfully create team with 4 sections, auto-lead membership, and default permissions")
  void testCreateTeamSuccess() throws Exception {
    String payload = """
        {
          "name": "Mobile Squad",
          "code": "TEAM-MOBL-01",
          "description": "Cross-functional team building the iOS & Android apps.",
          "departmentId": "%s",
          "category": "Development",
          "teamLeadId": "%s",
          "visibility": "Organization-wide",
          "members": [
            { "employeeId": "%s", "memberRole": "Core Contributor" }
          ]
        }
        """.formatted(deptAlpha.getId(), empAlphaLead.getId(), empAlphaMember.getId());

    mockMvc.perform(post("/api/teams")
        .session(sessionAlpha)
        .contentType(MediaType.APPLICATION_JSON)
        .content(payload))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.name", is("Mobile Squad")))
        .andExpect(jsonPath("$.code", is("TEAM-MOBL-01")))
        .andExpect(jsonPath("$.teamLeadName", is("Alex Lead")))
        .andExpect(jsonPath("$.memberCount", is(2))) // Team Lead automatically included + 1
                                                     // member
        .andExpect(jsonPath("$.members[*].fullName",
            containsInAnyOrder("Alex Lead", "Dev Sarah")))
        .andExpect(jsonPath("$.permissions", hasItem("VIEW_PROJECTS")));

    // Verify retrieval via GET /api/teams
    mockMvc.perform(get("/api/teams")
        .session(sessionAlpha))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0].name", is("Mobile Squad")));
  }

  @Test
  @DisplayName("Teams require a name but allow creation without team lead or members")
  void testCreateTeamWithoutLeadOrMembersAllowed() throws Exception {
    // Missing name
    String missingName = """
        {
          "name": "",
          "description": "Some description",
          "departmentId": "%s",
          "teamLeadId": "%s",
          "members": [{ "employeeId": "%s" }]
        }
        """.formatted(deptAlpha.getId(), empAlphaLead.getId(), empAlphaMember.getId());

    mockMvc.perform(post("/api/teams")
        .session(sessionAlpha)
        .contentType(MediaType.APPLICATION_JSON)
        .content(missingName))
        .andExpect(status().isBadRequest());

    // Missing team lead
    String missingLead = """
        {
          "name": "Platform Team",
          "description": "Core platform",
          "departmentId": "%s",
          "members": []
        }
        """.formatted(deptAlpha.getId());

    mockMvc.perform(post("/api/teams")
        .session(sessionAlpha)
        .contentType(MediaType.APPLICATION_JSON)
        .content(missingLead))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.name", is("Platform Team")));
  }

  @Test
  @DisplayName("Teams and members should be strictly isolated by organization")
  void testTeamMultiTenantIsolation() throws Exception {
    // Alpha creates "Design Systems Squad"
    String payload = """
        {
          "name": "Design Systems Squad",
          "description": "Figma tokens and web components.",
          "departmentId": "%s",
          "teamLeadId": "%s",
          "visibility": "Organization-wide",
          "members": [
            { "employeeId": "%s", "memberRole": "Specialist" }
          ]
        }
        """.formatted(deptAlpha.getId(), empAlphaLead.getId(), empAlphaMember.getId());

    MvcResult createRes = mockMvc.perform(post("/api/teams")
        .session(sessionAlpha)
        .contentType(MediaType.APPLICATION_JSON)
        .content(payload))
        .andExpect(status().isCreated())
        .andReturn();

    String teamIdStr = com.jayway.jsonpath.JsonPath.read(createRes.getResponse().getContentAsString(),
        "$.id");

    // Beta cannot see Alpha's team in GET /api/teams
    mockMvc.perform(get("/api/teams")
        .session(sessionBeta))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[*].name", not(hasItem("Design Systems Squad"))));

    // Beta cannot retrieve Alpha's team by ID
    mockMvc.perform(get("/api/teams/" + teamIdStr)
        .session(sessionBeta))
        .andExpect(status().isNotFound());

    // Beta can create a team with the exact same name without conflict
    String betaPayload = """
        {
          "name": "Design Systems Squad",
          "description": "Beta's brand guidelines.",
          "departmentId": "%s",
          "teamLeadId": "%s",
          "visibility": "Organization-wide",
          "members": [
            { "employeeId": "%s", "memberRole": "Lead" }
          ]
        }
        """.formatted(deptBeta.getId(), empBetaLead.getId(), empBetaLead.getId());

    mockMvc.perform(post("/api/teams")
        .session(sessionBeta)
        .contentType(MediaType.APPLICATION_JSON)
        .content(betaPayload))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.name", is("Design Systems Squad")));
  }

  @Test
  @DisplayName("Team Lead eligibility, cross-functional members, lead reassignment history, and lead removal guard")
  void testTeamLeadEligibilityAndLifecycle() throws Exception {
    // Create second department & unassigned employee & wrong-dept employee
    MvcResult designDeptRes = mockMvc.perform(post("/api/departments")
        .session(sessionAlpha)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"name\":\"Design\",\"description\":\"Product design\",\"visibility\":\"Organization-wide\"}"))
        .andExpect(status().isCreated())
        .andReturn();
    String designDeptId = JsonPath.read(designDeptRes.getResponse().getContentAsString(), "$.id");

    Employee wrongDeptLead = employeeRepository.save(Employee.builder()
        .id(UUID.randomUUID())
        .organization(orgAlpha)
        .employeeIdNumber("EMP-WRONG")
        .fullName("David Designer")
        .initials("DD")
        .email("david_design@acme.co")
        .jobTitle("Lead Designer")
        .department(departmentRepository.findById(UUID.fromString(designDeptId)).orElseThrow())
        .departmentName("Design")
        .companyName(orgAlpha.getName())
        .roleTitle("Employee")
        .employmentType("Full-time")
        .workLocation("Remote")
        .joiningDate(LocalDate.now())
        .status("ACTIVE")
        .sortOrder(3)
        .build());

    // Cannot assign Team Lead belonging to another department (400)
    String invalidLeadPayload = """
        {
          "name": "Mobile Squad",
          "description": "iOS and Android engineering.",
          "departmentId": "%s",
          "teamLeadId": "%s",
          "visibility": "Organization-wide"
        }
        """.formatted(deptAlpha.getId(), wrongDeptLead.getId());

    // Any active employee in the organization can now be assigned as Team Lead
    mockMvc.perform(post("/api/teams")
        .session(sessionAlpha)
        .contentType(MediaType.APPLICATION_JSON)
        .content(invalidLeadPayload))
        .andExpect(status().isCreated());

    // Valid team under Engineering with empAlphaLead
    String validPayload = """
        {
          "name": "Platform API Squad",
          "description": "Core APIs and backend.",
          "departmentId": "%s",
          "teamLeadId": "%s",
          "visibility": "Organization-wide"
        }
        """.formatted(deptAlpha.getId(), empAlphaLead.getId());

    MvcResult teamRes = mockMvc.perform(post("/api/teams")
        .session(sessionAlpha)
        .contentType(MediaType.APPLICATION_JSON)
        .content(validPayload))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.teamLeadName", is("Alex Lead")))
        .andReturn();
    String teamId = JsonPath.read(teamRes.getResponse().getContentAsString(), "$.id");

    // Cross-functional member addition works (wrongDeptLead added as Designer
    // contributor)
    mockMvc.perform(post("/api/teams/" + teamId + "/members")
        .session(sessionAlpha)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {
              "members": [
                { "employeeId": "%s", "memberRole": "Contributor" },
                { "employeeId": "%s", "memberRole": "Backend Engineer" }
              ]
            }
            """.formatted(wrongDeptLead.getId(), empAlphaMember.getId())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(3)));

    // Cannot remove active Team Lead directly (409 Conflict)
    mockMvc.perform(delete("/api/teams/" + teamId + "/members/" + empAlphaLead.getId())
        .session(sessionAlpha))
        .andExpect(status().isConflict());

    // Reassign Team Lead to empAlphaMember (belongs to deptAlpha)
    mockMvc.perform(put("/api/teams/" + teamId + "/lead")
        .session(sessionAlpha)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {
              "newLeadEmployeeId": "%s",
              "reason": "Scheduled lead rotation"
            }
            """.formatted(empAlphaMember.getId())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.teamLeadId", is(empAlphaMember.getId().toString())));

    // Verify lead history recorded both assignments and activity log recorded
    // TEAM_LEAD_CHANGED
    mockMvc.perform(get("/api/teams/" + teamId).session(sessionAlpha))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.leadHistory", hasSize(2)));

    mockMvc.perform(get("/api/teams/" + teamId + "/activity").session(sessionAlpha))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[*].actionType", hasItem("TEAM_LEAD_CHANGED")));
  }

  @Test
  @DisplayName("Assigning projects to teams surfaces under Department/Team views and blocks archiving team until reassigned")
  void testProjectAssignmentAndArchiveGuard() throws Exception {
    MvcResult teamRes = mockMvc.perform(post("/api/teams")
        .session(sessionAlpha)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {
              "name": "Delivery Squad",
              "description": "Ships client work",
              "departmentId": "%s",
              "teamLeadId": "%s",
              "visibility": "Organization-wide"
            }
            """.formatted(deptAlpha.getId(), empAlphaLead.getId())))
        .andExpect(status().isCreated())
        .andReturn();
    String teamId = JsonPath.read(teamRes.getResponse().getContentAsString(), "$.id");

    MvcResult projectRes = mockMvc.perform(post("/api/projects")
        .session(sessionAlpha)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {
              "name": "Zero-Downtime Portal",
              "description": "Rebuilt client portal",
              "teamId": "%s",
              "priority": "HIGH",
              "status": "ACTIVE",
              "dueDate": "%s"
            }
            """.formatted(teamId, LocalDate.now().plusDays(20).toString())))
        .andExpect(status().isCreated())
        .andReturn();
    String projectId = JsonPath.read(projectRes.getResponse().getContentAsString(), "$.id");

    // Project appears in both Team Projects and Department Projects
    mockMvc.perform(get("/api/teams/" + teamId + "/projects").session(sessionAlpha))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[*].name", hasItem("Zero-Downtime Portal")));

    mockMvc.perform(get("/api/departments/" + deptAlpha.getId() + "/projects").session(sessionAlpha))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[*].name", hasItem("Zero-Downtime Portal")));

    // Archiving team with active project is blocked (409)
    mockMvc.perform(patch("/api/teams/" + teamId + "/status")
        .session(sessionAlpha)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"status\":\"ARCHIVED\"}"))
        .andExpect(status().isConflict());

    // Clear project team assignment cleanly
    mockMvc.perform(put("/api/projects/" + projectId + "/teams")
        .session(sessionAlpha)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"teamIds\":[]}"))
        .andExpect(status().isOk());

    // Now archiving team succeeds
    mockMvc.perform(patch("/api/teams/" + teamId + "/status")
        .session(sessionAlpha)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"status\":\"ARCHIVED\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status", is("ARCHIVED")));
  }

  @Test
  @DisplayName("Team options strictly filter departmentEmployees and Team Department Transfer handles cross-dept lead & history")
  void testTeamDepartmentTransferAndFilteredOptions() throws Exception {
    MvcResult designRes = mockMvc.perform(post("/api/departments")
        .session(sessionAlpha)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"name\":\"Design\",\"description\":\"Product design\",\"visibility\":\"Organization-wide\"}"))
        .andExpect(status().isCreated())
        .andReturn();
    String designDeptId = JsonPath.read(designRes.getResponse().getContentAsString(), "$.id");

    // Verify /api/teams/options?departmentId=deptAlpha returns deptAlpha's active
    // members in departmentEmployees
    mockMvc.perform(get("/api/teams/options")
        .param("departmentId", deptAlpha.getId().toString())
        .session(sessionAlpha))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.departmentEmployees[*].id",
            hasItem(empAlphaLead.getId().toString())));

    // Empty Design department returns 0 departmentEmployees
    mockMvc.perform(get("/api/teams/options")
        .param("departmentId", designDeptId)
        .session(sessionAlpha))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.departmentEmployees", hasSize(0)));

    // Create team in deptAlpha with empAlphaLead
    MvcResult teamRes = mockMvc.perform(post("/api/teams")
        .session(sessionAlpha)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {
              "name": "UI Foundation",
              "description": "Shared UI kit",
              "departmentId": "%s",
              "teamLeadId": "%s",
              "visibility": "Organization-wide"
            }
            """.formatted(deptAlpha.getId(), empAlphaLead.getId())))
        .andExpect(status().isCreated())
        .andReturn();
    String teamId = JsonPath.read(teamRes.getResponse().getContentAsString(), "$.id");

    // Preview transferring UI Foundation to Design -> requires lead decision
    // because empAlphaLead is in deptAlpha
    mockMvc.perform(get("/api/teams/" + teamId + "/department-transfer-preview")
        .param("targetDepartmentId", designDeptId)
        .session(sessionAlpha))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.leadEligibleInTarget", is(false)))
        .andExpect(jsonPath("$.requiresLeadDecision", is(true)));

    // Transferring without lead replacement or cross-dept approval fails (409
    // Conflict)
    mockMvc.perform(post("/api/teams/" + teamId + "/department-transfers")
        .session(sessionAlpha)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {
              "targetDepartmentId": "%s",
              "reason": "Realigning design systems"
            }
            """.formatted(designDeptId)))
        .andExpect(status().isConflict());

    // Transferring with explicit approveCrossDepartmentLead = true succeeds
    mockMvc.perform(post("/api/teams/" + teamId + "/department-transfers")
        .session(sessionAlpha)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {
              "targetDepartmentId": "%s",
              "approveCrossDepartmentLead": true,
              "reason": "Realigning design systems under Design"
            }
            """.formatted(designDeptId)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.departmentId", is(designDeptId)))
        .andExpect(jsonPath("$.departmentName", is("Design")));
  }
}
