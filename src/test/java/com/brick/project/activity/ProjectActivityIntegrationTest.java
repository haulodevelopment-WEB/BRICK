package com.brick.project.activity;

import com.brick.activity.entity.ActivityEvent;
import com.brick.activity.repository.ActivityEventRepository;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.*;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectMember;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectMemberRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.task.entity.KanbanColumn;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskPriority;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.team.entity.Team;
import com.brick.team.repository.TeamRepository;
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

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
public class ProjectActivityIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private ProjectMemberRepository projectMemberRepository;
    @Autowired private TaskRepository taskRepository;
    @Autowired private ActivityEventRepository activityEventRepository;
    @Autowired private TeamRepository teamRepository;

    private MockMvc mockMvc;
    private Organization org;
    private User ownerUser;
    private User memberUser;
    private Employee ownerEmp;
    private MockHttpSession ownerSession;
    private MockHttpSession memberSession;
    private MockHttpSession outsiderSession;
    private Department engDept;
    private Team engTeam;
    private Project privateProject;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        cleanDatabase();

        org = organizationRepository.save(Organization.builder()
                .id(UUID.randomUUID())
                .name("Activity Org " + UUID.randomUUID().toString().substring(0, 6))
                .status(OrganizationStatus.ACTIVE)
                .build());

        ownerUser = createMember("olivia.act@brick.test", "Olivia Owner", MembershipRole.OWNER, "Engineering", "Owner");
        memberUser = createMember("peter.act@brick.test", "Peter Kim", MembershipRole.MEMBER, "Engineering", "Employee");
        createMember("sarah.act@brick.test", "Sarah Lee", MembershipRole.MEMBER, "Design", "Employee");

        engDept = departmentRepository.save(Department.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .name("Engineering")
                .status("ACTIVE")
                .build());

        ownerEmp = employeeRepository.findByOrganizationIdAndUserId(org.getId(), ownerUser.getId()).orElseThrow();
        engTeam = teamRepository.save(Team.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .department(engDept)
                .code("ENG-A")
                .name("Core Engineering")
                .description("Core Engineering team")
                .teamLead(ownerEmp)
                .status("ACTIVE")
                .build());

        privateProject = projectRepository.save(Project.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .name("Restricted Ops Project")
                .projectCode("PRJ-SEC")
                .departmentId(engDept.getId())
                .teamId(engTeam.getId())
                .teamName(engTeam.getName())
                .owner(ownerUser)
                .teamLead(ownerUser)
                .status(ProjectStatus.ACTIVE)
                .dueDate(LocalDate.now().plusDays(14))
                .build());

        ownerSession = login("olivia.act@brick.test");
        memberSession = login("peter.act@brick.test");
        outsiderSession = login("sarah.act@brick.test");
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    @Test
    @DisplayName("Records important/routine/mention events cleanly and supports search, combinable filters & cursor pagination")
    void shouldRecordImportantRoutineAndMentionsAndFilterFeed() throws Exception {
        // 1. Owner creates a project -> PROJECT_CREATED (Important)
        MvcResult createRes = mockMvc.perform(post("/api/projects")
                        .with(csrf())
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Multi-Tenant Gateway",
                                  "description": "Multi-tenant gateway and activity journal test project",
                                  "projectCode": "PRJ-MTG",
                                  "projectType": "Platform",
                                  "departmentId": "%s",
                                  "teamId": "%s",
                                  "teamLeadId": "%s",
                                  "startDate": "%s",
                                  "dueDate": "%s",
                                  "priority": "HIGH",
                                  "status": "ACTIVE"
                                }
                                """.formatted(engDept.getId(), engTeam.getId(), ownerUser.getId(), LocalDate.now(), LocalDate.now().plusDays(9))))
                .andExpect(status().isCreated())
                .andReturn();

        UUID projectId = UUID.fromString(JsonPath.read(createRes.getResponse().getContentAsString(), "$.id"));
        Project project = projectRepository.findById(projectId).orElseThrow();
        projectMemberRepository.save(ProjectMember.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .project(project)
                .user(memberUser)
                .role("DEVELOPER")
                .build());

        // 2. Owner updates deadline -> PROJECT_DEADLINE_CHANGED (Important with old/new values)
        LocalDate nextDeadline = LocalDate.now().plusDays(16);
        mockMvc.perform(patch("/api/projects/" + projectId + "/deadline")
                        .with(csrf())
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {
                                  "dueDate": "%s",
                                  "reason": "Security audit sign-off"
                                }
                                """, nextDeadline)))
                .andExpect(status().isOk());

        // 3. Routine task creation (Important=false)
        Task routineTask = taskRepository.save(Task.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .project(project)
                .creator(ownerUser)
                .assignee(memberUser)
                .title("Routine API docs cleanup")
                .priority(TaskPriority.LOW)
                .status(TaskStatus.TODO)
                .kanbanColumn(KanbanColumn.NOW)
                .columnOrder(1)
                .build());
        mockMvc.perform(patch("/api/dashboard/tasks/" + routineTask.getId() + "/status")
                        .with(csrf())
                        .session(memberSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETE\"}"))
                .andExpect(status().isOk());

        // 4. Document uploaded mentioning Peter Kim via @Peter -> appears only in Peter's Mentions
        mockMvc.perform(post("/api/projects/documents")
                        .with(csrf())
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {
                                  "projectId": "%s",
                                  "title": "Architecture Review Notes",
                                  "category": "Specification",
                                  "content": "Please verify gateway limits @Peter before launch."
                                }
                                """, projectId)))
                .andExpect(status().isCreated());

        // Important tab excludes routine completion; All includes all 4; Mentions shows Peter's mention
        mockMvc.perform(get("/api/projects/" + projectId + "/activities/important").session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activities[*].activityType", hasItems("PROJECT_CREATED", "PROJECT_DEADLINE_CHANGED")))
                .andExpect(jsonPath("$.activities[*].activityType", not(hasItem("TASK_COMPLETED"))));

        mockMvc.perform(get("/api/projects/" + projectId + "/activities").param("tab", "ALL").session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allCount", is(4)))
                .andExpect(jsonPath("$.header.dueDate", is(nextDeadline.toString())))
                .andExpect(jsonPath("$.activities[*].activityType", hasItem("TASK_COMPLETED")));

        mockMvc.perform(get("/api/projects/" + projectId + "/activities/mentions").session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mentionsCount", is(1)))
                .andExpect(jsonPath("$.activities[0].mentionUnread", is(true)));

        // Search + category + actor combinable filter
        mockMvc.perform(get("/api/projects/" + projectId + "/activities")
                        .param("tab", "ALL")
                        .param("category", "DEADLINE")
                        .param("q", "Security audit")
                        .param("actorUserId", ownerUser.getId().toString())
                        .param("dateRange", "TODAY")
                        .session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(1)))
                .andExpect(jsonPath("$.activities[0].fieldChanges[0].field", is("Deadline")));

        // Cursor-based pagination (page size 2 -> nextCursor -> remaining 2)
        MvcResult p1 = mockMvc.perform(get("/api/projects/" + projectId + "/activities")
                        .param("tab", "ALL")
                        .param("size", "2")
                        .session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activities", hasSize(2)))
                .andExpect(jsonPath("$.hasMore", is(true)))
                .andReturn();
        String cursor = JsonPath.read(p1.getResponse().getContentAsString(), "$.nextCursor");
        mockMvc.perform(get("/api/projects/" + projectId + "/activities")
                        .param("tab", "ALL")
                        .param("size", "2")
                        .param("cursor", cursor)
                        .session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activities", hasSize(2)))
                .andExpect(jsonPath("$.hasMore", is(false)));
    }

    @Test
    @DisplayName("Enforces RBAC, per-user last-visit cursor isolation, importance toggle, detail replies & PDF/CSV export")
    void shouldEnforcePerUserCursorsRbacDetailCommentsAndExport() throws Exception {
        // Assign Peter Kim to Restricted Ops Project; Sarah Lee has no access
        projectMemberRepository.save(ProjectMember.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .project(privateProject)
                .user(memberUser)
                .role("CONTRIBUTOR")
                .build());

        mockMvc.perform(patch("/api/projects/" + privateProject.getId() + "/deadline")
                        .with(csrf())
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"dueDate\":\"%s\",\"reason\":\"Scope expansion\"}", LocalDate.now().plusDays(20))))
                .andExpect(status().isOk());

        // Outsider (not assigned to project) gets 403 Forbidden
        mockMvc.perform(get("/api/projects/" + privateProject.getId() + "/activities").session(outsiderSession))
                .andExpect(status().isForbidden());

        // L1 member cannot edit deadline or toggle importance (403)
        List<ActivityEvent> events = activityEventRepository
                .findByOrganizationIdAndProjectIdOrderByEventTimestampDesc(org.getId(), privateProject.getId());
        UUID eventId = events.get(0).getId();

        mockMvc.perform(patch("/api/projects/" + privateProject.getId() + "/deadline")
                        .with(csrf())
                        .session(memberSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dueDate\":\"2027-01-15\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/projects/" + privateProject.getId() + "/activities/" + eventId + "/importance")
                        .with(csrf())
                        .session(memberSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"important\":false}"))
                .andExpect(status().isForbidden());

        // Per-user cursor isolation: member marks cursor read -> member newSinceLastVisit becomes 0, owner keeps 1
        mockMvc.perform(put("/api/projects/" + privateProject.getId() + "/activities/read-cursor")
                        .with(csrf())
                        .session(memberSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"markMentionsRead\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count", is(0)));

        mockMvc.perform(get("/api/projects/" + privateProject.getId() + "/activities/summary").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count", is(1)))
                .andExpect(jsonPath("$.deadlinesUpdated", is(1)));

        // Owner toggles importance, opens immutable detail, and posts reply comment
        mockMvc.perform(put("/api/projects/" + privateProject.getId() + "/activities/" + eventId + "/importance")
                        .with(csrf())
                        .session(ownerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"important\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.important", is(false)));

        mockMvc.perform(post("/api/projects/" + privateProject.getId() + "/activities/" + eventId + "/comments")
                        .with(csrf())
                        .session(memberSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Acknowledged the new security deadline.\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.authorName", is("Peter Kim")));

        mockMvc.perform(get("/api/projects/" + privateProject.getId() + "/activities/" + eventId).session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comments", hasSize(1)))
                .andExpect(jsonPath("$.fieldChanges[0].field", is("Deadline")))
                .andExpect(jsonPath("$.auditNotice", containsString("immutable")));

        // CSV & PDF export
        MvcResult csvRes = mockMvc.perform(get("/api/projects/" + privateProject.getId() + "/activities/export")
                        .param("format", "csv")
                        .session(ownerSession))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(csvRes.getResponse().getContentAsString()).contains("Project deadline updated");

        MvcResult pdfRes = mockMvc.perform(get("/api/projects/" + privateProject.getId() + "/activities/export")
                        .param("format", "pdf")
                        .session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andReturn();
        assertThat(new String(pdfRes.getResponse().getContentAsByteArray(), 0, 8, StandardCharsets.US_ASCII))
                .startsWith("%PDF-1.4");
    }

    private User createMember(String email, String name, MembershipRole role, String dept, String roleTitle) {
        User u = userRepository.save(User.builder()
                .id(UUID.randomUUID())
                .email(email)
                .fullName(name)
                .passwordHash(passwordEncoder.encode("Password123!"))
                .status(UserStatus.ACTIVE)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .user(u)
                .role(role)
                .status(MembershipStatus.ACTIVE)
                .build());
        employeeRepository.save(Employee.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .user(u)
                .employeeIdNumber("EMP-" + UUID.randomUUID().toString().substring(0, 4))
                .fullName(name)
                .initials(OrganizationAccessService.computeInitials(name))
                .email(email)
                .jobTitle(roleTitle)
                .departmentName(dept)
                .roleTitle(roleTitle)
                .status("ACTIVE")
                .build());
        return u;
    }

    private MockHttpSession login(String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Password123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    private void cleanDatabase() {
        jdbcTemplate.execute("DELETE FROM project_activity_comments");
        jdbcTemplate.execute("DELETE FROM project_activity_reads");
        jdbcTemplate.execute("DELETE FROM project_activity_mentions");
        jdbcTemplate.execute("DELETE FROM user_project_activity_cursors");
        jdbcTemplate.execute("DELETE FROM activity_events");
        jdbcTemplate.execute("DELETE FROM deadline_reminders");
        jdbcTemplate.execute("DELETE FROM inbox_action_history");
        jdbcTemplate.execute("DELETE FROM inbox_items");
        jdbcTemplate.execute("DELETE FROM inbox_actions");
        jdbcTemplate.execute("DELETE FROM tasks");
        jdbcTemplate.execute("DELETE FROM project_document_history");
        jdbcTemplate.execute("DELETE FROM project_documents");
        jdbcTemplate.execute("DELETE FROM project_decisions");
        jdbcTemplate.execute("DELETE FROM project_specifications");
        jdbcTemplate.execute("DELETE FROM project_milestones");
        jdbcTemplate.execute("DELETE FROM project_members");
        jdbcTemplate.execute("DELETE FROM project_team_assignments");
        jdbcTemplate.execute("DELETE FROM projects");
        jdbcTemplate.execute("DELETE FROM audit_logs");
        jdbcTemplate.execute("UPDATE departments SET head_employee_id = NULL, assistant_department_head_id = NULL, reporting_manager_id = NULL, parent_department_id = NULL");
        jdbcTemplate.execute("UPDATE employees SET reporting_manager_id = NULL, department_id = NULL");
        jdbcTemplate.execute("DELETE FROM team_activity");
        jdbcTemplate.execute("DELETE FROM department_activity");
        jdbcTemplate.execute("DELETE FROM team_lead_assignments");
        jdbcTemplate.execute("DELETE FROM team_members");
        jdbcTemplate.execute("DELETE FROM teams");
        jdbcTemplate.execute("DELETE FROM employees");
        jdbcTemplate.execute("DELETE FROM departments");
        jdbcTemplate.execute("DELETE FROM organization_memberships");
        jdbcTemplate.execute("DELETE FROM user_login_events");
        jdbcTemplate.execute("DELETE FROM user_sessions");
        jdbcTemplate.execute("DELETE FROM user_profiles");
        jdbcTemplate.execute("DELETE FROM users");
        jdbcTemplate.execute("DELETE FROM organizations");
    }
}
