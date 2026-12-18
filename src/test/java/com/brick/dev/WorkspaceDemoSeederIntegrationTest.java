package com.brick.dev;

import com.brick.dev.service.WorkspaceDemoSeederService;
import com.brick.dev.service.WorkspaceDemoSeederService.SeedResult;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.meeting.repository.MeetingRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.entity.OrganizationStatus;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.profile.overview.repository.TimeEntryRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.task.repository.TaskRepository;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThan;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
public class WorkspaceDemoSeederIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private TaskRepository taskRepository;
    @Autowired private MeetingRepository meetingRepository;
    @Autowired private TimeEntryRepository timeEntryRepository;
    @Autowired private WorkspaceDemoSeederService seederService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;
    private Organization org;
    private User ownerUser;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        org = organizationRepository.findAll().stream()
                .filter(o -> "halulo".equalsIgnoreCase(o.getName()))
                .findFirst()
                .orElseGet(() -> organizationRepository.save(Organization.builder()
                        .name("halulo")
                        .status(OrganizationStatus.ACTIVE)
                        .build()));

        String email = "owner.seeder.test@brick.app";
        ownerUser = userRepository.findByEmailIgnoreCase(email).orElseGet(() -> userRepository.save(User.builder()
                .email(email)
                .fullName("Seeder Owner")
                .passwordHash(passwordEncoder.encode("OwnerPass123!"))
                .status(UserStatus.ACTIVE)
                .build()));

        if (membershipRepository.findByOrganizationIdAndUserId(org.getId(), ownerUser.getId()).isEmpty()) {
            membershipRepository.save(OrganizationMembership.builder()
                    .organization(org)
                    .user(ownerUser)
                    .role(MembershipRole.OWNER)
                    .status(MembershipStatus.ACTIVE)
                    .build());
        }

        if (employeeRepository.findByOrganizationIdAndUserId(org.getId(), ownerUser.getId()).isEmpty()) {
            employeeRepository.save(Employee.builder()
                    .organization(org)
                    .user(ownerUser)
                    .employeeIdNumber("EMP-001")
                    .fullName("Seeder Owner")
                    .initials("SO")
                    .email(email)
                    .jobTitle("Organization Owner")
                    .departmentName("Unassigned")
                    .status("ACTIVE")
                    .sortOrder(1)
                    .build());
        }
    }

    @AfterEach
    void tearDown() {
        if (org == null) return;
        java.util.UUID orgId = org.getId();
        jdbcTemplate.update("UPDATE inbox_actions SET inbox_item_id = NULL WHERE organization_id = ?", orgId);
        jdbcTemplate.update("UPDATE inbox_items SET inbox_action_id = NULL WHERE organization_id = ?", orgId);
        jdbcTemplate.update("UPDATE meetings SET calendar_event_id = NULL WHERE organization_id = ?", orgId);
        jdbcTemplate.update("UPDATE calendar_events SET meeting_id = NULL WHERE organization_id = ?", orgId);
        jdbcTemplate.update("UPDATE calendar_commitments SET target_event_id = NULL WHERE organization_id = ?", orgId);
        jdbcTemplate.update("UPDATE departments SET parent_department_id = NULL, head_employee_id = NULL, assistant_department_head_id = NULL, reporting_manager_id = NULL, department_head_id = NULL WHERE organization_id = ?", orgId);
        jdbcTemplate.update("UPDATE employees SET department_id = NULL, reporting_manager_id = NULL WHERE organization_id = ?", orgId);
        String[] tables = {
                "personal_messages", "personal_conversation_members", "personal_conversations",
                "deadline_reminders", "inbox_items", "inbox_actions", "notifications",
                "meeting_comments", "meeting_agenda_items", "meeting_activity", "meeting_participants",
                "time_entries", "timesheets", "task_status_history", "task_assignments", "task_subtasks",
                "calendar_commitments", "calendar_needs_scheduling", "calendar_events", "meetings",
                "activity_events", "audit_logs", "daily_updates", "attendance_records",
                "tasks", "project_milestones", "project_specifications", "project_decisions",
                "project_documents", "project_members", "project_team_assignments", "user_pinned_projects", "projects",
                "employee_collaborations", "employee_responsibilities", "invitations",
                "team_activity", "team_permissions", "team_lead_assignments", "team_members",
                "department_activity", "department_head_assignments", "department_members",
                "teams", "employees", "departments", "organization_memberships"
        };
        for (String tbl : tables) {
            jdbcTemplate.update("DELETE FROM " + tbl + " WHERE organization_id = ?", orgId);
        }
        jdbcTemplate.update("DELETE FROM organizations WHERE id = ?", orgId);
        String userFilter = "SELECT id FROM users WHERE email LIKE '%@halulo.brick.app' OR email = 'owner.seeder.test@brick.app'";
        for (String userTable : new String[]{
                "user_security_events", "user_sessions", "user_skills", "user_languages", "user_preferences", "user_profiles"
        }) {
            jdbcTemplate.update("DELETE FROM " + userTable + " WHERE user_id IN (" + userFilter + ")");
        }
        jdbcTemplate.update("DELETE FROM users WHERE email LIKE '%@halulo.brick.app' OR email = 'owner.seeder.test@brick.app'");
    }

    @Test
    @DisplayName("Should idempotently seed 10 departments, 22 teams, 50 employees, projects, tasks, meetings, and time tracking while keeping Owner")
    void testEnterpriseSeedIdempotentAndLiveApis() throws Exception {
        // Run twice via HTTP endpoint & service to guarantee idempotency
        mockMvc.perform(post("/api/dev/seed-workspace")
                        .param("reset", "true")
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.departmentsCreated").value(10))
                .andExpect(jsonPath("$.data.teamsCreated").value(22))
                .andExpect(jsonPath("$.data.employeesCreated").value(50))
                .andExpect(jsonPath("$.data.projectsCreated").value(24))
                .andExpect(jsonPath("$.data.tasksCreated").value(150))
                .andExpect(jsonPath("$.data.meetingsCreated").value(36));

        SeedResult secondRun = seederService.seedEnterpriseWorkspace(true);
        assertThat(secondRun.getDepartmentsCreated()).isEqualTo(10);
        assertThat(secondRun.getTeamsCreated()).isEqualTo(22);
        assertThat(secondRun.getEmployeesCreated()).isEqualTo(50);

        assertThat(departmentRepository.countByOrganizationId(org.getId())).isEqualTo(10);
        assertThat(teamRepository.countByOrganizationIdAndStatus(org.getId(), "ACTIVE")).isEqualTo(22);
        assertThat(employeeRepository.countByOrganizationId(org.getId())).isEqualTo(50);
        assertThat(projectRepository.countByOrganizationId(org.getId())).isEqualTo(24);
        assertThat(taskRepository.findByOrganizationId(org.getId())).hasSize(150);
        assertThat(meetingRepository.findAccessibleMeetings(org.getId(), ownerUser.getId())).isNotEmpty();
        assertThat(timeEntryRepository.findAllApprovedByUser(org.getId(), ownerUser.getId())).isNotEmpty();

        // Preserved Owner login still works and Personal Overview renders populated analytics
        MvcResult ownerLogin = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"email\":\"%s\",\"password\":\"OwnerPass123!\"}", ownerUser.getEmail())))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession ownerSession = (MockHttpSession) ownerLogin.getRequest().getSession(false);

        mockMvc.perform(get("/api/me/overview/personal").session(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cards.projectsCompleted").isNumber())
                .andExpect(jsonPath("$.data.cards.tasksCompleted").isNumber())
                .andExpect(jsonPath("$.data.cards.totalTrackedMinutes").value(greaterThan(0)));

        // Generated employee login works with default Password123!
        MvcResult empLogin = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"aarav.mehta@halulo.brick.app\",\"password\":\"Password123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession empSession = (MockHttpSession) empLogin.getRequest().getSession(false);

        mockMvc.perform(get("/api/departments").session(empSession)).andExpect(status().isOk());
        mockMvc.perform(get("/api/teams").session(empSession)).andExpect(status().isOk());
        mockMvc.perform(get("/api/employees").session(empSession)).andExpect(status().isOk());
        mockMvc.perform(get("/api/projects/data").session(empSession)).andExpect(status().isOk());
        mockMvc.perform(get("/api/dashboard/data").session(empSession)).andExpect(status().isOk());
        mockMvc.perform(get("/api/tasks").session(empSession)).andExpect(status().isOk());
    }
}
