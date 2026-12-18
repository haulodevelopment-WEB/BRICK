package com.brick.profile.overview;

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
import com.brick.profile.entity.UserPreference;
import com.brick.profile.overview.entity.TaskStatusHistory;
import com.brick.profile.overview.repository.TaskAssignmentRepository;
import com.brick.profile.overview.repository.TaskStatusHistoryRepository;
import com.brick.profile.overview.repository.TimeEntryRepository;
import com.brick.profile.overview.repository.TimesheetRepository;
import com.brick.profile.repository.UserPreferenceRepository;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectRepository;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskPriority;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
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

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
public class PersonalOverviewIntegrationTest {

    @Autowired private WebApplicationContext context;
    private final ObjectMapper objectMapper = new ObjectMapper();
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private UserPreferenceRepository preferenceRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private TaskRepository taskRepository;
    @Autowired private TaskAssignmentRepository taskAssignmentRepository;
    @Autowired private TaskStatusHistoryRepository taskStatusHistoryRepository;
    @Autowired private TimeEntryRepository timeEntryRepository;
    @Autowired private TimesheetRepository timesheetRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;
    private Organization org;
    private User adminUser;
    private User memberUser;
    private User otherUser;
    private User deactivatedUser;
    private MockHttpSession adminSession;
    private MockHttpSession memberSession;
    private MockHttpSession deactivatedSession;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        org = organizationRepository.save(Organization.builder()
                .name("Overview Test Org " + suffix)
                .status(OrganizationStatus.ACTIVE)
                .build());

        adminUser = createOrgUser("ov_admin_" + suffix + "@brick.app", "Owner One", MembershipRole.OWNER, "ACTIVE");
        memberUser = createOrgUser("ov_member_" + suffix + "@brick.app", "Member One", MembershipRole.MEMBER, "ACTIVE");
        otherUser = createOrgUser("ov_other_" + suffix + "@brick.app", "Other Two", MembershipRole.MEMBER, "ACTIVE");
        deactivatedUser = createOrgUser("ov_deact_" + suffix + "@brick.app", "Former Member", MembershipRole.MEMBER, "DEACTIVATED");

        preferenceRepository.save(UserPreference.builder()
                .user(memberUser)
                .timezone("UTC")
                .build());

        adminSession = loginAs(adminUser.getEmail(), "Secret123!");
        memberSession = loginAs(memberUser.getEmail(), "Secret123!");
        deactivatedSession = loginAs(deactivatedUser.getEmail(), "Secret123!");
    }

    @AfterEach
    void tearDown() {
        timeEntryRepository.deleteAll();
        timesheetRepository.deleteAll();
        taskStatusHistoryRepository.deleteAll();
        taskAssignmentRepository.deleteAll();
        auditLogRepository.deleteAll();
    }

    private User createOrgUser(String email, String fullName, MembershipRole role, String empStatus) {
        User u = userRepository.save(User.builder()
                .email(email)
                .fullName(fullName)
                .passwordHash(passwordEncoder.encode("Secret123!"))
                .status(UserStatus.ACTIVE)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(org)
                .user(u)
                .role(role)
                .status(MembershipStatus.ACTIVE)
                .build());
        employeeRepository.save(Employee.builder()
                .organization(org)
                .user(u)
                .fullName(fullName)
                .initials(fullName.substring(0, 2).toUpperCase())
                .email(email)
                .jobTitle("Engineer")
                .departmentName("Engineering")
                .status(empStatus)
                .build());
        return u;
    }

    private MockHttpSession loginAs(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"email\":\"%s\",\"password\":\"%s\"}", email, password)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    @Test
    @DisplayName("Should enforce authentication, block deactivated employees, and return N/A nulls when zero data exists")
    void testAuthDeactivatedAndEmptyStateNa() throws Exception {
        mockMvc.perform(get("/api/me/overview/personal")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/overview/projects")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/overview/tasks")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/overview/time")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/overview/trends")).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/me/overview/personal").session(deactivatedSession))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/me/overview/personal").session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reportingPeriod.timezone").value("UTC"))
                .andExpect(jsonPath("$.data.cards.projectsCompleted").value(0))
                .andExpect(jsonPath("$.data.cards.tasksCompleted").value(0))
                .andExpect(jsonPath("$.data.cards.totalTrackedMinutes").value(0))
                .andExpect(jsonPath("$.data.cards.averageProjectCompletionDays").value(nullValue()))
                .andExpect(jsonPath("$.data.cards.averageTaskCompletionHours").value(nullValue()))
                .andExpect(jsonPath("$.data.cards.onTimeCompletionRate").value(nullValue()))
                .andExpect(jsonPath("$.data.projectStats.completionRate").value(nullValue()))
                .andExpect(jsonPath("$.data.taskStats.taskCompletionRate").value(nullValue()))
                .andExpect(jsonPath("$.data.trends.meetingParticipationRate").value(nullValue()));

        // Invalid custom range (to before from) -> 400 Bad Request
        mockMvc.perform(get("/api/me/overview/personal")
                        .session(memberSession)
                        .param("period", "CUSTOM")
                        .param("from", "2026-12-10")
                        .param("to", "2026-12-01"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Should compute distinct user-scoped project/task metrics, period filtering, rework exclusion, and N/A denominators")
    void testProjectTaskMetricsPeriodFilteringAndIsolation() throws Exception {
        Instant now = Instant.now();
        LocalDate todayUtc = LocalDate.now(java.time.ZoneOffset.UTC);

        // Assigned completed project (10 days duration, on time)
        projectRepository.save(Project.builder()
                .organization(org)
                .name("Portal Launch")
                .owner(memberUser)
                .status(ProjectStatus.COMPLETED)
                .startDate(todayUtc.minusDays(10))
                .dueDate(todayUtc.plusDays(1))
                .completedAt(now.minus(1, ChronoUnit.HOURS))
                .progress(100)
                .build());

        // Assigned cancelled project (must be excluded from eligible completion denominator)
        projectRepository.save(Project.builder()
                .organization(org)
                .name("Cancelled Initiative")
                .owner(memberUser)
                .status(ProjectStatus.CANCELLED)
                .startDate(todayUtc.minusDays(15))
                .build());

        // Other employee's project (must NEVER leak into memberUser's stats)
        projectRepository.save(Project.builder()
                .organization(org)
                .name("Secret Other Project")
                .owner(otherUser)
                .status(ProjectStatus.COMPLETED)
                .startDate(todayUtc.minusDays(5))
                .completedAt(now.minus(2, ChronoUnit.HOURS))
                .build());

        // Task 1: Completed in last 30d, on time, elapsed ~2.0d
        Task recentCompleted = taskRepository.save(Task.builder()
                .organization(org)
                .title("Ship profile analytics")
                .assignee(memberUser)
                .creator(adminUser)
                .priority(TaskPriority.HIGH)
                .status(TaskStatus.COMPLETED)
                .startedAt(now.minus(48, ChronoUnit.HOURS))
                .completedAt(now.minus(1, ChronoUnit.HOURS))
                .dueDate(todayUtc.plusDays(1))
                .build());

        // Task 2: Completed 60 days ago (only visible in 90d/All Time, delayed)
        taskRepository.save(Task.builder()
                .organization(org)
                .title("Legacy cleanup")
                .assignee(memberUser)
                .creator(adminUser)
                .priority(TaskPriority.MEDIUM)
                .status(TaskStatus.COMPLETED)
                .startedAt(now.minus(65, ChronoUnit.DAYS))
                .completedAt(now.minus(60, ChronoUnit.DAYS))
                .dueDate(todayUtc.minusDays(62))
                .build());

        // Task 3: Reopened task (currently IN_PROGRESS, must count in reopenedTasks, NOT completed)
        Task reopened = taskRepository.save(Task.builder()
                .organization(org)
                .title("Reopened QA bug")
                .assignee(memberUser)
                .creator(adminUser)
                .priority(TaskPriority.URGENT)
                .status(TaskStatus.IN_PROGRESS)
                .dueDate(todayUtc.plusDays(4))
                .build());
        taskStatusHistoryRepository.save(TaskStatusHistory.builder()
                .organization(org)
                .task(reopened)
                .changedByUser(memberUser)
                .fromStatus("COMPLETED")
                .toStatus("IN_PROGRESS")
                .isReopen(true)
                .changedAt(now.minus(2, ChronoUnit.HOURS))
                .build());

        // Task 4: Cancelled task
        taskRepository.save(Task.builder()
                .organization(org)
                .title("Cancelled spike")
                .assignee(memberUser)
                .creator(adminUser)
                .status(TaskStatus.CANCELLED)
                .build());

        // Task 5: Other user's task (must not appear)
        taskRepository.save(Task.builder()
                .organization(org)
                .title("Other user confidential task")
                .assignee(otherUser)
                .creator(adminUser)
                .status(TaskStatus.COMPLETED)
                .completedAt(now.minus(1, ChronoUnit.HOURS))
                .build());

        // Last 30 days view
        mockMvc.perform(get("/api/me/overview/personal")
                        .session(memberSession)
                        .param("period", "LAST_30_DAYS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cards.projectsCompleted").value(1))
                .andExpect(jsonPath("$.data.cards.tasksCompleted").value(1))
                .andExpect(jsonPath("$.data.cards.onTimeCompletionRate").value(100.0))
                .andExpect(jsonPath("$.data.projectStats.totalProjectsAssigned").value(2))
                .andExpect(jsonPath("$.data.projectStats.projectsCancelled").value(1))
                .andExpect(jsonPath("$.data.projectStats.completionRate").value(100.0))
                .andExpect(jsonPath("$.data.taskStats.totalAssignedTasks").value(4))
                .andExpect(jsonPath("$.data.taskStats.reopenedTasks").value(1))
                .andExpect(jsonPath("$.data.taskStats.cancelledTasks").value(1))
                .andExpect(jsonPath("$.data.taskStats.completedTasks.length()").value(1))
                .andExpect(jsonPath("$.data.taskStats.completedTasks[0].id").value(recentCompleted.getId().toString()))
                .andExpect(jsonPath("$.data.upcomingWorkload.tasksDueNext7Days").value(1));

        // Last 90 days view includes delayed Task 2 -> 50% task on-time rate
        mockMvc.perform(get("/api/me/overview/personal")
                        .session(memberSession)
                        .param("period", "LAST_90_DAYS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cards.tasksCompleted").value(2))
                .andExpect(jsonPath("$.data.taskStats.onTimeTasks").value(1))
                .andExpect(jsonPath("$.data.taskStats.delayedTasks").value(1))
                .andExpect(jsonPath("$.data.taskStats.onTimeTaskRate").value(50.0));
    }

    @Test
    @DisplayName("Should track pending vs approved time entries accurately and enforce timesheet approval permissions")
    void testTimeLoggingTimesheetApprovalAndSplitEndpoints() throws Exception {
        LocalDate todayUtc = LocalDate.now(java.time.ZoneOffset.UTC);

        Project project = projectRepository.save(Project.builder()
                .organization(org)
                .name("Analytics Engine")
                .owner(memberUser)
                .status(ProjectStatus.ACTIVE)
                .startDate(todayUtc.minusDays(5))
                .dueDate(todayUtc.plusDays(10))
                .build());

        Task completedTask = taskRepository.save(Task.builder()
                .organization(org)
                .project(project)
                .title("Implement time calculation")
                .assignee(memberUser)
                .creator(adminUser)
                .priority(TaskPriority.HIGH)
                .status(TaskStatus.COMPLETED)
                .startedAt(Instant.now().minus(12, ChronoUnit.HOURS))
                .completedAt(Instant.now().minus(1, ChronoUnit.HOURS))
                .dueDate(todayUtc)
                .build());

        // Member logs 90 minutes -> starts as PENDING
        String logPayload = String.format("""
                {
                  "projectId": "%s",
                  "taskId": "%s",
                  "activityCategory": "TASK",
                  "entryDate": "%s",
                  "durationMinutes": 90,
                  "billable": true,
                  "description": "Implemented core time aggregator"
                }
                """, project.getId(), completedTask.getId(), todayUtc);

        MvcResult logRes = mockMvc.perform(post("/api/me/overview/time-entries")
                        .session(memberSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(logPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.approvalStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.durationMinutes").value(90))
                .andReturn();

        JsonNode logJson = objectMapper.readTree(logRes.getResponse().getContentAsString());
        String timesheetId = logJson.path("data").path("timesheetId").asText();

        // Pending entries are excluded from official totalTrackedMinutes until approved
        mockMvc.perform(get("/api/me/overview/time").session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalTrackedMinutes").value(0))
                .andExpect(jsonPath("$.data.pendingMinutes").value(90))
                .andExpect(jsonPath("$.data.pendingTimesheetsCount").value(1));

        // Regular member cannot approve own timesheet (403)
        mockMvc.perform(post("/api/me/overview/timesheets/" + timesheetId + "/approve")
                        .session(memberSession)
                        .with(csrf()))
                .andExpect(status().isForbidden());

        // Owner/Admin approves timesheet (200)
        mockMvc.perform(post("/api/me/overview/timesheets/" + timesheetId + "/approve")
                        .session(adminSession)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        // Now official totals reflect 90 approved minutes (1.5h avg task completion)
        mockMvc.perform(get("/api/me/overview/personal").session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cards.totalTrackedMinutes").value(90))
                .andExpect(jsonPath("$.data.cards.averageTaskCompletionHours").value(1.5))
                .andExpect(jsonPath("$.data.timeStats.taskMinutes").value(90))
                .andExpect(jsonPath("$.data.timeStats.billableMinutes").value(90))
                .andExpect(jsonPath("$.data.timeStats.pendingMinutes").value(0))
                .andExpect(jsonPath("$.data.timeStats.approvedTimesheetsCount").value(1));

        // Verify all split endpoints respond 200 OK
        mockMvc.perform(get("/api/me/overview/projects").session(memberSession)).andExpect(status().isOk());
        mockMvc.perform(get("/api/me/overview/tasks").session(memberSession)).andExpect(status().isOk());
        mockMvc.perform(get("/api/me/overview/trends").session(memberSession)).andExpect(status().isOk());
        mockMvc.perform(get("/api/me/overview/completed-projects").session(memberSession)).andExpect(status().isOk());
        mockMvc.perform(get("/api/me/overview/completed-tasks").session(memberSession)).andExpect(status().isOk());
        mockMvc.perform(get("/api/me/overview/workload").session(memberSession)).andExpect(status().isOk());
    }
}
