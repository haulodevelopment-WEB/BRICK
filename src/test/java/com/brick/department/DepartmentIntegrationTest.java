package com.brick.department;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
public class DepartmentIntegrationTest {

  @Autowired
  private WebApplicationContext context;

  private MockMvc mockMvc;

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
  private DepartmentRepository departmentRepository;

  @Autowired
  private PasswordEncoder passwordEncoder;

  private Organization orgAlpha;
  private User headUser;
  private User outsiderUser;
  private Employee empHead;
  private Employee empWorker;
  private MockHttpSession ownerSession;
  private MockHttpSession headSession;
  private MockHttpSession outsiderSession;

  @BeforeEach
  void setUp() throws Exception {
    mockMvc = MockMvcBuilders.webAppContextSetup(context)
        .apply(SecurityMockMvcConfigurers.springSecurity())
        .defaultRequest(get("/").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
        .build();

    jdbcTemplate.execute("DELETE FROM workspace_role_permissions");
    jdbcTemplate.execute("DELETE FROM workspace_security_policies");
    jdbcTemplate.execute("DELETE FROM workspace_integrations");
    jdbcTemplate.execute("DELETE FROM workspace_settings");
    jdbcTemplate.execute("DELETE FROM employee_shared_documents");
    jdbcTemplate.execute("DELETE FROM employee_collaborations");
    jdbcTemplate.execute("DELETE FROM employee_responsibilities");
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
    jdbcTemplate.execute("DELETE FROM workspace_roles");
    jdbcTemplate.execute("DELETE FROM notifications");
    jdbcTemplate.execute("DELETE FROM daily_updates");
    jdbcTemplate.execute("DELETE FROM task_linked_documents");
    jdbcTemplate.execute("DELETE FROM project_document_collaborators");
    jdbcTemplate.execute("DELETE FROM project_documents");
    jdbcTemplate.execute("DELETE FROM project_decisions");
    jdbcTemplate.execute("DELETE FROM project_specifications");
    jdbcTemplate.execute("DELETE FROM project_members");
    jdbcTemplate.execute("DELETE FROM task_subtasks");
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
    jdbcTemplate.execute("DELETE FROM invitations");
    jdbcTemplate.execute("DELETE FROM teams");
    jdbcTemplate.execute("DELETE FROM employees");
    jdbcTemplate.execute("DELETE FROM departments");
    jdbcTemplate.execute("DELETE FROM organization_memberships");
    jdbcTemplate.execute("DELETE FROM legal_acceptances");
    jdbcTemplate.execute("DELETE FROM user_profiles");
    jdbcTemplate.execute("DELETE FROM users");
    jdbcTemplate.execute("DELETE FROM organizations");

    orgAlpha = organizationRepository.save(Organization.builder()
        .id(UUID.randomUUID())
        .name("Brick Dept Org")
        .status(OrganizationStatus.ACTIVE)
        .build());

    createUser("owner@brickdept.test", "Olivia Owner", MembershipRole.OWNER);
    headUser = createUser("head@brickdept.test", "Henry Head", MembershipRole.MEMBER);
    outsiderUser = createUser("outsider@brickdept.test", "Oscar Outsider", MembershipRole.MEMBER);

    empHead = employeeRepository.save(Employee.builder()
        .id(UUID.randomUUID())
        .organization(orgAlpha)
        .user(headUser)
        .employeeIdNumber("EMP-01")
        .fullName("Henry Head")
        .initials("HH")
        .email("head@brickdept.test")
        .jobTitle("VP Engineering")
        .departmentName("Unassigned")
        .companyName(orgAlpha.getName())
        .roleTitle("Manager")
        .employmentType("Full-time")
        .workLocation("Remote")
        .joiningDate(LocalDate.now())
        .status("ACTIVE")
        .sortOrder(1)
        .build());

    employeeRepository.save(Employee.builder()
        .id(UUID.randomUUID())
        .organization(orgAlpha)
        .user(outsiderUser)
        .employeeIdNumber("EMP-02")
        .fullName("Oscar Outsider")
        .initials("OO")
        .email("outsider@brickdept.test")
        .jobTitle("Account Executive")
        .departmentName("Unassigned")
        .companyName(orgAlpha.getName())
        .roleTitle("Employee")
        .employmentType("Full-time")
        .workLocation("Remote")
        .joiningDate(LocalDate.now())
        .status("ACTIVE")
        .sortOrder(2)
        .build());

    empWorker = employeeRepository.save(Employee.builder()
        .id(UUID.randomUUID())
        .organization(orgAlpha)
        .employeeIdNumber("EMP-03")
        .fullName("Wendy Worker")
        .initials("WW")
        .email("wendy@brickdept.test")
        .jobTitle("Staff Engineer")
        .departmentName("Unassigned")
        .companyName(orgAlpha.getName())
        .roleTitle("Employee")
        .employmentType("Full-time")
        .workLocation("London")
        .joiningDate(LocalDate.now())
        .status("ACTIVE")
        .sortOrder(3)
        .build());

    ownerSession = login("owner@brickdept.test");
    headSession = login("head@brickdept.test");
    outsiderSession = login("outsider@brickdept.test");
  }

  private User createUser(String email, String fullName, MembershipRole role) {
    User user = userRepository.save(User.builder()
        .id(UUID.randomUUID())
        .email(email)
        .passwordHash(passwordEncoder.encode("Password123!"))
        .fullName(fullName)
        .status(UserStatus.ACTIVE)
        .build());
    membershipRepository.save(OrganizationMembership.builder()
        .organization(orgAlpha)
        .user(user)
        .role(role)
        .status(MembershipStatus.ACTIVE)
        .build());
    return user;
  }

  private MockHttpSession login(String email) throws Exception {
    MvcResult res = mockMvc.perform(post("/api/auth/login")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"email\":\"" + email + "\",\"password\":\"Password123!\"}"))
        .andExpect(status().isOk())
        .andReturn();
    return (MockHttpSession) res.getRequest().getSession(false);
  }

  @Test
  @DisplayName("RBAC: Unauthenticated returns 401, Member cannot create/archive, Department Head edits own dept only without org privilege escalation")
  void testDepartmentRbacAndLeadershipSeparation() throws Exception {
    mockMvc.perform(get("/api/departments/directory"))
        .andExpect(status().isUnauthorized());

    String createBody = """
        {
          "name": "Engineering",
          "description": "Core platform architecture and product delivery.",
          "category": "Technical",
          "departmentHeadId": "%s",
          "visibility": "Organization-wide"
        }
        """.formatted(empHead.getId());

    // Plain member cannot create department
    mockMvc.perform(post("/api/departments")
        .session(outsiderSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content(createBody))
        .andExpect(status().isForbidden());

    // Owner creates Engineering with empHead as head
    MvcResult createdRes = mockMvc.perform(post("/api/departments")
        .session(ownerSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content(createBody))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.name", is("Engineering")))
        .andExpect(jsonPath("$.code", is("DEPT-ENGI-01")))
        .andExpect(jsonPath("$.headEmployeeId", is(empHead.getId().toString())))
        .andReturn();

    String deptId = JsonPath.read(createdRes.getResponse().getContentAsString(), "$.id");

    // Department head is auto-enrolled in department_members, but org role stays
    // MEMBER
    mockMvc.perform(get("/api/departments/" + deptId + "/members").session(ownerSession))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[*].employeeId", hasItem(empHead.getId().toString())));

    OrganizationMembership headMembership = membershipRepository
        .findByOrganizationIdAndUserId(orgAlpha.getId(), headUser.getId())
        .orElseThrow();
    assertThat(headMembership.getRole()).isEqualTo(MembershipRole.MEMBER);

    // Department head can edit their own department
    mockMvc.perform(get("/api/departments/" + deptId).session(headSession))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.capabilities.canEdit", is(true)))
        .andExpect(jsonPath("$.capabilities.canArchive", is(false)));

    mockMvc.perform(put("/api/departments/" + deptId)
        .session(headSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"description\":\"Updated by department head\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.description", is("Updated by department head")));

    // Department head CANNOT archive the department or create a brand-new org
    // department
    mockMvc.perform(patch("/api/departments/" + deptId + "/status")
        .session(headSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"status\":\"ARCHIVED\"}"))
        .andExpect(status().isForbidden());

    mockMvc.perform(post("/api/departments")
        .session(headSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"name\":\"Shadow Dept\",\"description\":\"Denied\",\"visibility\":\"Organization-wide\"}"))
        .andExpect(status().isForbidden());
  }

  @Test
  @DisplayName("Restricted visibility hides department from non-members and distinct employee count avoids double-counting across multiple teams")
  void testRestrictedVisibilityAndDistinctCounts() throws Exception {
    // Public dept + Restricted dept (Head = empHead, member = empWorker)
    MvcResult publicRes = mockMvc.perform(post("/api/departments")
        .session(ownerSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {
              "name": "Engineering",
              "description": "Engineering division",
              "category": "Technical",
              "departmentHeadId": "%s",
              "visibility": "Organization-wide",
              "memberIds": ["%s"]
            }
            """.formatted(empHead.getId(), empWorker.getId())))
        .andExpect(status().isCreated())
        .andReturn();
    String engId = JsonPath.read(publicRes.getResponse().getContentAsString(), "$.id");

    MvcResult restrictedRes = mockMvc.perform(post("/api/departments")
        .session(ownerSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {
              "name": "Executive Security",
              "description": "Restricted security team",
              "category": "Administrative",
              "departmentHeadId": "%s",
              "visibility": "Restricted"
            }
            """.formatted(empHead.getId())))
        .andExpect(status().isCreated())
        .andReturn();
    String restrictedId = JsonPath.read(restrictedRes.getResponse().getContentAsString(), "$.id");

    // Unassigned outsider sees neither department under strict hierarchy scoping
    mockMvc.perform(get("/api/departments/directory").session(outsiderSession))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items", hasSize(0)));

    mockMvc.perform(get("/api/departments/" + restrictedId).session(outsiderSession))
        .andExpect(status().isForbidden());

    // Head sees Restricted department
    mockMvc.perform(get("/api/departments/" + restrictedId).session(headSession))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.department.name", is("Executive Security")));

    // Add empWorker as lead to TWO teams inside Engineering -> distinct employee
    // count must still count empHead & empWorker ONCE each (2 total)
    mockMvc.perform(post("/api/teams")
        .session(ownerSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {
              "name": "Frontend Team",
              "description": "UI squad",
              "departmentId": "%s",
              "teamLeadId": "%s",
              "visibility": "Organization-wide"
            }
            """.formatted(engId, empWorker.getId())))
        .andExpect(status().isCreated());

    mockMvc.perform(post("/api/teams")
        .session(ownerSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {
              "name": "Platform Team",
              "description": "Infra squad",
              "departmentId": "%s",
              "teamLeadId": "%s",
              "visibility": "Organization-wide"
            }
            """.formatted(engId, empWorker.getId())))
        .andExpect(status().isCreated());

    mockMvc.perform(get("/api/departments/directory").session(ownerSession))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.summary.totalDepartments", is(2)))
        .andExpect(jsonPath("$.summary.totalTeams", is(2)))
        .andExpect(jsonPath("$.summary.totalEmployees", is(2)));
  }

  @Test
  @DisplayName("Parent department cycle validation, active-team archive block, and controlled employee department transfer")
  void testCycleValidationArchiveGuardAndTransfer() throws Exception {
    MvcResult engRes = mockMvc.perform(post("/api/departments")
        .session(ownerSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {
              "name": "Engineering",
              "description": "Core eng",
              "category": "Technical",
              "visibility": "Organization-wide",
              "memberIds": ["%s", "%s"]
            }
            """.formatted(empHead.getId(), empWorker.getId())))
        .andExpect(status().isCreated())
        .andReturn();
    String engId = JsonPath.read(engRes.getResponse().getContentAsString(), "$.id");

    MvcResult opsRes = mockMvc.perform(post("/api/departments")
        .session(ownerSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {
              "name": "Operations",
              "description": "Ops division",
              "category": "Operations",
              "parentDepartmentId": "%s",
              "visibility": "Organization-wide"
            }
            """.formatted(engId)))
        .andExpect(status().isCreated())
        .andReturn();
    String opsId = JsonPath.read(opsRes.getResponse().getContentAsString(), "$.id");

    // Parent cycle rejected (Engineering -> Operations -> Engineering)
    mockMvc.perform(put("/api/departments/" + engId)
        .session(ownerSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"parentDepartmentId\":\"" + opsId + "\"}"))
        .andExpect(status().isBadRequest());

    // Create active team inside Engineering
    MvcResult teamRes = mockMvc.perform(post("/api/teams")
        .session(ownerSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {
              "name": "Backend Squad",
              "description": "APIs",
              "departmentId": "%s",
              "teamLeadId": "%s",
              "visibility": "Organization-wide",
              "members": [{ "employeeId": "%s", "memberRole": "Engineer" }]
            }
            """.formatted(engId, empHead.getId(), empWorker.getId())))
        .andExpect(status().isCreated())
        .andReturn();
    String teamId = JsonPath.read(teamRes.getResponse().getContentAsString(), "$.id");

    // Archiving department with active team is blocked (409)
    mockMvc.perform(patch("/api/departments/" + engId + "/status")
        .session(ownerSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"status\":\"ARCHIVED\"}"))
        .andExpect(status().isConflict());

    // Preview employee department transfer shows empWorker's active team membership
    mockMvc.perform(get("/api/employees/" + empWorker.getId() + "/department-transfer-preview")
        .param("targetDepartmentId", opsId)
        .session(ownerSession))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.canTransfer", is(true)))
        .andExpect(jsonPath("$.activeTeamMemberships", hasSize(1)))
        .andExpect(jsonPath("$.activeTeamMemberships[0].name",
            is("Backend Squad (Engineering)")));

    // Execute controlled transfer & remove from Backend Squad
    mockMvc.perform(post("/api/employees/" + empWorker.getId() + "/change-department")
        .session(ownerSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {
              "targetDepartmentId": "%s",
              "departmentRole": "Specialist",
              "removeTeamIds": ["%s"],
              "reason": "Cross-org rotation"
            }
            """.formatted(opsId, teamId)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.targetDepartmentId", is(opsId)))
        .andExpect(jsonPath("$.activeTeamMemberships", hasSize(0)));

    // Transferring active Team Lead (empHead) is blocked until reassigned
    mockMvc.perform(get("/api/employees/" + empHead.getId() + "/department-transfer-preview")
        .param("targetDepartmentId", opsId)
        .session(ownerSession))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.canTransfer", is(false)))
        .andExpect(jsonPath("$.ledTeams", hasSize(1)));

    // Archive Backend Squad & detach child sub-department Operations first, then
    // Engineering can be archived
    mockMvc.perform(patch("/api/teams/" + teamId + "/status")
        .session(ownerSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"status\":\"ARCHIVED\"}"))
        .andExpect(status().isOk());

    mockMvc.perform(put("/api/departments/" + opsId)
        .session(ownerSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"clearParentDepartment\":true}"))
        .andExpect(status().isOk());

    mockMvc.perform(patch("/api/departments/" + engId + "/status")
        .session(ownerSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"status\":\"ARCHIVED\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status", is("ARCHIVED")));

    assertThat(departmentRepository.findById(UUID.fromString(engId)).orElseThrow().getStatus())
        .isEqualTo("ARCHIVED");
  }

  @Test
  @DisplayName("Employee department transfer persists history & safe removal preserves BRICK employee account")
  void testEmployeeTransferHistoryAndSafeDepartmentRemoval() throws Exception {
    MvcResult engRes = mockMvc.perform(post("/api/departments")
        .session(ownerSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {
              "name": "Engineering",
              "description": "Core eng",
              "visibility": "Organization-wide",
              "memberIds": ["%s", "%s"]
            }
            """.formatted(empHead.getId(), empWorker.getId())))
        .andExpect(status().isCreated())
        .andReturn();
    String engId = JsonPath.read(engRes.getResponse().getContentAsString(), "$.id");

    MvcResult opsRes = mockMvc.perform(post("/api/departments")
        .session(ownerSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {
              "name": "Operations",
              "description": "Ops division",
              "visibility": "Organization-wide"
            }
            """))
        .andExpect(status().isCreated())
        .andReturn();
    String opsId = JsonPath.read(opsRes.getResponse().getContentAsString(), "$.id");

    // Create a target team inside Operations with empOutsider/empHead -> move
    // empHead first or create team after transfer
    MvcResult engTeamRes = mockMvc.perform(post("/api/teams")
        .session(ownerSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {
              "name": "API Squad",
              "description": "Services",
              "departmentId": "%s",
              "teamLeadId": "%s",
              "visibility": "Organization-wide",
              "members": [{ "employeeId": "%s", "memberRole": "Developer" }]
            }
            """.formatted(engId, empHead.getId(), empWorker.getId())))
        .andExpect(status().isCreated())
        .andReturn();
    String engTeamId = JsonPath.read(engTeamRes.getResponse().getContentAsString(), "$.id");

    // Transfer empWorker via /api/employees/{id}/department-transfers with
    // newJobTitle & LEAVE_UNASSIGNED
    mockMvc.perform(post("/api/employees/" + empWorker.getId() + "/department-transfers")
        .session(ownerSession)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {
              "targetDepartmentId": "%s",
              "effectiveDate": "%s",
              "reason": "Promotion / Role Change",
              "newJobTitle": "Operations Lead Engineer",
              "departmentRole": "Lead",
              "teamAction": "LEAVE_UNASSIGNED"
            }
            """.formatted(opsId, LocalDate.now().toString())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.targetDepartmentId", is(opsId)))
        .andExpect(jsonPath("$.activeTeamMemberships", hasSize(0)));

    // Profile exposes updated title, dept, transfer history, and REMOVED old team
    mockMvc.perform(get("/api/employees/" + empWorker.getId() + "/profile").session(ownerSession))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.profile.jobTitle", is("Operations Lead Engineer")))
        .andExpect(jsonPath("$.organizationInfo.primaryDepartmentName", is("Operations")))
        .andExpect(jsonPath("$.transferHistory", hasSize(1)))
        .andExpect(jsonPath("$.transferHistory[0].reason", is("Promotion / Role Change")))
        .andExpect(jsonPath("$.transferHistory[0].newJobTitle",
            is("Operations Lead Engineer")));

    // Removal preview on Operations shows canRemoveDirectly = true
    mockMvc.perform(get("/api/departments/" + opsId + "/members/" + empWorker.getId() + "/removal-preview")
        .session(ownerSession))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.canRemoveDirectly", is(true)))
        .andExpect(jsonPath("$.departmentName", is("Operations")));

    // Removing employee from Operations keeps BRICK employee ACTIVE & Unassigned
    mockMvc.perform(delete("/api/departments/" + opsId + "/members/" + empWorker.getId())
        .session(ownerSession))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.success", is(true)));

    Employee reloaded = employeeRepository.findById(empWorker.getId()).orElseThrow();
    assertThat(reloaded.getStatus()).isEqualTo("ACTIVE");
    assertThat(reloaded.getDepartment()).isNull();
    assertThat(reloaded.getDepartmentName()).isEqualTo("Unassigned");
    assertThat(engTeamId).isNotBlank();
  }
}
