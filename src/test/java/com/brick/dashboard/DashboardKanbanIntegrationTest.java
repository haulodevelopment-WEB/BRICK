package com.brick.dashboard;

import com.brick.activity.entity.ActivityEvent;
import com.brick.activity.entity.ActivityEventType;
import com.brick.activity.repository.ActivityEventRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.entity.OrganizationStatus;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectRepository;
import com.brick.task.entity.KanbanColumn;
import com.brick.task.entity.Task;
import com.brick.task.entity.TaskPriority;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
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
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
public class DashboardKanbanIntegrationTest {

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
        private ProjectRepository projectRepository;

        @Autowired
        private TaskRepository taskRepository;

        @Autowired
        private ActivityEventRepository activityEventRepository;

        @Autowired
        private PasswordEncoder passwordEncoder;

        @Autowired
        private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

        private Organization orgAlpha;
        private Organization orgBeta;

        private User userAlpha;
        private User userBeta;

        private MockHttpSession sessionAlpha;

        private Task taskAlphaNow;
        private Task taskBetaNow;
        private Project projAlpha;

        @BeforeEach
        void setUp() throws Exception {
                mockMvc = MockMvcBuilders.webAppContextSetup(context)
                                .apply(SecurityMockMvcConfigurers.springSecurity())
                                .build();

                jdbcTemplate.execute("DELETE FROM task_linked_documents");
                jdbcTemplate.execute("DELETE FROM project_document_collaborators");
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
                jdbcTemplate.execute("DELETE FROM employee_shared_documents");
                jdbcTemplate.execute("DELETE FROM employee_collaborations");
                jdbcTemplate.execute("DELETE FROM employee_responsibilities");
                jdbcTemplate.execute("DELETE FROM workspace_role_permissions");
                jdbcTemplate.execute("DELETE FROM workspace_security_policies");
                jdbcTemplate.execute("DELETE FROM workspace_integrations");
                jdbcTemplate.execute("DELETE FROM workspace_settings");
                jdbcTemplate.execute("DELETE FROM workspace_roles");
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
                jdbcTemplate.execute("DELETE FROM daily_updates");
                jdbcTemplate.execute("DELETE FROM notifications");
                jdbcTemplate.execute("DELETE FROM legal_acceptances");
                jdbcTemplate.execute("DELETE FROM user_profiles");
                jdbcTemplate.execute("DELETE FROM users");
                jdbcTemplate.execute("DELETE FROM organizations");

                String suffixA = UUID.randomUUID().toString().substring(0, 8);
                String suffixB = UUID.randomUUID().toString().substring(0, 8);

                orgAlpha = organizationRepository.save(Organization.builder()
                                .name("Org Alpha " + suffixA)
                                .status(OrganizationStatus.ACTIVE)
                                .build());

                userAlpha = userRepository.save(User.builder()
                                .email("alpha_" + suffixA + "@testkanban.org")
                                .fullName("User Alpha " + suffixA)
                                .passwordHash(passwordEncoder.encode("Pass123!"))
                                .status(UserStatus.ACTIVE)
                                .build());

                membershipRepository.save(OrganizationMembership.builder()
                                .organization(orgAlpha)
                                .user(userAlpha)
                                .role(MembershipRole.OWNER)
                                .status(MembershipStatus.ACTIVE)
                                .build());

                orgBeta = organizationRepository.save(Organization.builder()
                                .name("Org Beta " + suffixB)
                                .status(OrganizationStatus.ACTIVE)
                                .build());

                userBeta = userRepository.save(User.builder()
                                .email("beta_" + suffixB + "@testkanban.org")
                                .fullName("User Beta " + suffixB)
                                .passwordHash(passwordEncoder.encode("Pass123!"))
                                .status(UserStatus.ACTIVE)
                                .build());

                membershipRepository.save(OrganizationMembership.builder()
                                .organization(orgBeta)
                                .user(userBeta)
                                .role(MembershipRole.OWNER)
                                .status(MembershipStatus.ACTIVE)
                                .build());

                projAlpha = projectRepository.save(Project.builder()
                                .organization(orgAlpha)
                                .name("Alpha Project")
                                .status(ProjectStatus.ACTIVE)
                                .owner(userAlpha)
                                .build());

                Project projBeta = projectRepository.save(Project.builder()
                                .organization(orgBeta)
                                .name("Beta Project")
                                .status(ProjectStatus.ACTIVE)
                                .owner(userBeta)
                                .build());

                taskRepository.save(Task.builder()
                                .organization(orgAlpha)
                                .project(projAlpha)
                                .creator(userAlpha)
                                .assignee(userAlpha)
                                .title("Finalise the website service card")
                                .priority(TaskPriority.HIGH)
                                .status(TaskStatus.TODO)
                                .kanbanColumn(KanbanColumn.NOW)
                                .columnOrder(0)
                                .dueDate(LocalDate.of(2026, 10, 25))
                                .build());

                taskAlphaNow = taskRepository.save(Task.builder()
                                .organization(orgAlpha)
                                .project(projAlpha)
                                .creator(userAlpha)
                                .assignee(userAlpha)
                                .title("Alpha Kanban Task")
                                .priority(TaskPriority.HIGH)
                                .status(TaskStatus.TODO)
                                .kanbanColumn(KanbanColumn.NOW)
                                .columnOrder(1)
                                .dueDate(LocalDate.now())
                                .build());

                taskBetaNow = taskRepository.save(Task.builder()
                                .organization(orgBeta)
                                .project(projBeta)
                                .creator(userBeta)
                                .assignee(userBeta)
                                .title("Beta Kanban Task")
                                .priority(TaskPriority.HIGH)
                                .status(TaskStatus.TODO)
                                .kanbanColumn(KanbanColumn.NOW)
                                .columnOrder(1)
                                .dueDate(LocalDate.now())
                                .build());

                sessionAlpha = loginAndGetSession("alpha_" + suffixA + "@testkanban.org", "Pass123!");
        }

        private MockHttpSession loginAndGetSession(String email, String password) throws Exception {
                String loginPayload = String.format("{\"email\":\"%s\",\"password\":\"%s\"}", email, password);
                MvcResult result = mockMvc.perform(post("/api/auth/login")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(loginPayload))
                                .andExpect(status().isOk())
                                .andReturn();
                return (MockHttpSession) result.getRequest().getSession(false);
        }

        @Test
        @DisplayName("Should retrieve categorized Kanban tasks across NOW, NEXT, and LATER")
        void testDashboardDataReturnsCategorizedTasks() throws Exception {
                mockMvc.perform(get("/api/dashboard/data").session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.nowTasks").isArray())
                                .andExpect(jsonPath("$.nextTasks").isArray())
                                .andExpect(jsonPath("$.laterTasks").isArray())
                                .andExpect(jsonPath("$.nowTasks", hasSize(2)))
                                .andExpect(jsonPath("$.nowTasks[0].title").value("Finalise the website service card"))
                                .andExpect(jsonPath("$.nowTasks[1].title").value("Alpha Kanban Task"))
                                .andExpect(jsonPath("$.nowTasks[1].column").value("NOW"))
                                .andExpect(jsonPath("$.nowTasks[1].taskStatus").value("TODO"))
                                .andExpect(jsonPath("$.nowTasks[1].projectStatus").value("ACTIVE"))
                                .andExpect(jsonPath("$.heroPriority.entityType").value("PROJECT"))
                                .andExpect(jsonPath("$.heroPriority.prefix").value("01 / ONGOING WORKING PROJECT"))
                                .andExpect(jsonPath("$.heroPriority.title").value("Alpha Project"))
                                .andExpect(jsonPath("$.heroPriority.projectId").value(projAlpha.getId().toString()))
                                .andExpect(jsonPath("$.heroPriority.projectStatus").value("ACTIVE"))
                                .andExpect(jsonPath("$.heroPriority.openTasksCount").value(greaterThanOrEqualTo(1)))
                                .andExpect(jsonPath("$.heroPriority.projectUrl").value("/pages/projects/project-tabs/project-detail/project-detail.html?id=" + projAlpha.getId()))
                                .andExpect(jsonPath("$.heroPriority.taskStatus").isNotEmpty());
        }

        @Test
        @DisplayName("Should move task from NOW to NEXT and persist in database")
        void testMoveTaskFromNowToNext() throws Exception {
                String moveRequestJson = "{\"targetColumn\":\"NEXT\",\"targetIndex\":2}";

                mockMvc.perform(patch("/api/dashboard/tasks/" + taskAlphaNow.getId() + "/move")
                                .with(csrf())
                                .session(sessionAlpha)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(moveRequestJson))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.column").value("NEXT"))
                                .andExpect(jsonPath("$.columnOrder").value(2));

                Task reloaded = taskRepository.findById(taskAlphaNow.getId()).orElseThrow();
                assertThat(reloaded.getKanbanColumn()).isEqualTo(KanbanColumn.NEXT);
                assertThat(reloaded.getColumnOrder()).isEqualTo(2);

                List<ActivityEvent> events = activityEventRepository.findRecentByOrganizationId(orgAlpha.getId(),
                                org.springframework.data.domain.PageRequest.of(0, 10));
                assertThat(events).isNotEmpty();
                assertThat(events.get(0).getEventType()).isEqualTo(ActivityEventType.TASK_MOVED);
        }

        @Test
        @DisplayName("Should move task to LATER column")
        void testMoveTaskToLater() throws Exception {
                String moveRequestJson = "{\"targetColumn\":\"LATER\"}";

                mockMvc.perform(patch("/api/dashboard/tasks/" + taskAlphaNow.getId() + "/move")
                                .with(csrf())
                                .session(sessionAlpha)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(moveRequestJson))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.column").value("LATER"));

                Task reloaded = taskRepository.findById(taskAlphaNow.getId()).orElseThrow();
                assertThat(reloaded.getKanbanColumn()).isEqualTo(KanbanColumn.LATER);
        }

        @Test
        @DisplayName("User Alpha cannot move a task belonging to Organization Beta (Multi-Tenant Isolation)")
        void testMoveTaskMultiTenantIsolation() throws Exception {
                String moveRequestJson = "{\"targetColumn\":\"LATER\"}";

                mockMvc.perform(patch("/api/dashboard/tasks/" + taskBetaNow.getId() + "/move")
                                .with(csrf())
                                .session(sessionAlpha)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(moveRequestJson))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message",
                                                containsString("Task does not belong to the active organization")));
        }

        @Test
        @DisplayName("Should toggle task completion status")
        void testToggleTaskCompletion() throws Exception {
                mockMvc.perform(patch("/api/dashboard/tasks/" + taskAlphaNow.getId() + "/toggle")
                                .with(csrf())
                                .session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.completed").value(true));

                Task reloaded = taskRepository.findById(taskAlphaNow.getId()).orElseThrow();
                assertThat(reloaded.getStatus()).isEqualTo(TaskStatus.COMPLETED);
        }

        @Test
        @DisplayName("User Alpha cannot toggle a task belonging to Organization Beta (Multi-Tenant Isolation)")
        void testToggleTaskMultiTenantIsolation() throws Exception {
                mockMvc.perform(patch("/api/dashboard/tasks/" + taskBetaNow.getId() + "/toggle")
                                .with(csrf())
                                .session(sessionAlpha))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message",
                                                containsString("Task does not belong to the active organization")));

                Task unchanged = taskRepository.findById(taskBetaNow.getId()).orElseThrow();
                assertThat(unchanged.getStatus()).isEqualTo(TaskStatus.TODO);
        }

        @Test
        @DisplayName("Toggle task with invalid ID format should return 400 Bad Request")
        void testToggleTaskInvalidId() throws Exception {
                mockMvc.perform(patch("/api/dashboard/tasks/not-a-valid-uuid/toggle")
                                .with(csrf())
                                .session(sessionAlpha))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message", containsString("Invalid task ID format")));
        }

        @Test
        @DisplayName("Toggle non-existent task should return 404 Not Found")
        void testToggleTaskNotFound() throws Exception {
                mockMvc.perform(patch("/api/dashboard/tasks/" + UUID.randomUUID() + "/toggle")
                                .with(csrf())
                                .session(sessionAlpha))
                                .andExpect(status().isNotFound())
                                .andExpect(jsonPath("$.message", containsString("Task not found")));
        }

        @Test
        @DisplayName("Should add new task to specified Kanban column")
        void testAddTaskToSpecificColumn() throws Exception {
                String addPayload = "{\"column\":\"LATER\",\"title\":\"Performance Benchmarking\",\"tag\":\"General\"}";

                mockMvc.perform(post("/api/dashboard/tasks")
                                .with(csrf())
                                .session(sessionAlpha)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(addPayload))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.column").value("LATER"))
                                .andExpect(jsonPath("$.title").value("Performance Benchmarking"));

                List<Task> orgTasks = taskRepository.findByOrganizationId(orgAlpha.getId(), null);
                Task created = orgTasks.stream()
                                .filter(t -> t.getTitle().equals("Performance Benchmarking"))
                                .findFirst()
                                .orElse(null);

                assertThat(created).isNotNull();
                assertThat(created.getKanbanColumn()).isEqualTo(KanbanColumn.LATER);
        }

        @Test
        @DisplayName("Should return Unassigned Projects in attention alert items")
        void testDashboardDataReturnsUnassignedProjectsAttentionItem() throws Exception {
                // Create an unassigned project in orgAlpha
                projectRepository.save(Project.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .name("Unassigned Brand Sprint")
                                .status(ProjectStatus.ACTIVE)
                                .owner(null)
                                .build());

                mockMvc.perform(get("/api/dashboard/data").session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.attentionItems").isArray())
                                .andExpect(jsonPath("$.attentionItems[2].id").value("att-3"))
                                .andExpect(jsonPath("$.attentionItems[2].title").value("Unassigned projects"))
                                .andExpect(jsonPath("$.attentionItems[2].subtitle").value("Require project lead"))
                                .andExpect(jsonPath("$.attentionItems[2].count").value(not("00")));
        }

        @Test
        @DisplayName("Should return live activity events strictly for today and exclude past movements")
        void testDashboardDataReturnsLiveActivities() throws Exception {
                // Event created TODAY
                activityEventRepository.save(ActivityEvent.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .actor(userAlpha)
                                .eventType(ActivityEventType.TASK_CREATED)
                                .entityType("TASK")
                                .title("created task")
                                .actionText("created task")
                                .targetTitle("Authentication Audit")
                                .subMeta("Security / Engineering")
                                .badgeType("ASSIGNED")
                                .dotColor("orange")
                                .eventTimestamp(java.time.Instant.now())
                                .build());

                // Event created YESTERDAY (must be excluded from Today dashboard)
                activityEventRepository.save(ActivityEvent.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .actor(userAlpha)
                                .eventType(ActivityEventType.PROJECT_UPDATED)
                                .entityType("PROJECT")
                                .title("updated milestone")
                                .actionText("updated milestone")
                                .targetTitle("Go Live")
                                .subMeta("Brand Identity Redesign / Milestones")
                                .badgeType("DOCUMENT")
                                .dotColor("blue")
                                .eventTimestamp(java.time.Instant.now().minus(java.time.Duration.ofDays(1)))
                                .build());

                mockMvc.perform(get("/api/dashboard/data").session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.activities").isArray())
                                .andExpect(jsonPath("$.activities.length()").value(1))
                                .andExpect(jsonPath("$.activities[0].dayLabel").value("TODAY"))
                                .andExpect(jsonPath("$.activities[0].actionText").value("created task"))
                                .andExpect(jsonPath("$.activities[0].targetTitle").value("Authentication Audit"))
                                .andExpect(jsonPath("$.activities[0].author").value(userAlpha.getFullName()));
        }

        @Test
        @DisplayName("Should update task and project status across Complete, Incomplete, Pending, and Hold")
        void testUpdateTaskAndProjectStatusOptions() throws Exception {
                mockMvc.perform(patch("/api/dashboard/tasks/" + taskAlphaNow.getId() + "/status")
                                .with(csrf())
                                .session(sessionAlpha)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"HOLD\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.taskStatus").value("BLOCKED"))
                                .andExpect(jsonPath("$.completed").value(false));

                mockMvc.perform(patch("/api/dashboard/tasks/" + taskAlphaNow.getId() + "/status")
                                .with(csrf())
                                .session(sessionAlpha)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"INCOMPLETE\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.taskStatus").value("IN_PROGRESS"));

                mockMvc.perform(patch("/api/dashboard/tasks/" + taskAlphaNow.getId() + "/status")
                                .with(csrf())
                                .session(sessionAlpha)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"PENDING\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.taskStatus").value("TODO"));

                mockMvc.perform(patch("/api/dashboard/tasks/" + taskAlphaNow.getId() + "/status")
                                .with(csrf())
                                .session(sessionAlpha)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"COMPLETE\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.taskStatus").value("COMPLETED"))
                                .andExpect(jsonPath("$.completed").value(true));

                String projId = com.jayway.jsonpath.JsonPath.read(
                                mockMvc.perform(get("/api/dashboard/data").session(sessionAlpha))
                                                .andExpect(status().isOk())
                                                .andReturn()
                                                .getResponse()
                                                .getContentAsString(),
                                "$.nowTasks[1].projectId");

                mockMvc.perform(patch("/api/dashboard/projects/" + projId + "/status")
                                .with(csrf())
                                .session(sessionAlpha)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"HOLD\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status").value("ON_HOLD"));

                mockMvc.perform(patch("/api/dashboard/projects/" + projId + "/status")
                                .with(csrf())
                                .session(sessionAlpha)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"COMPLETE\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status").value("COMPLETED"));
        }

        @Test
        @DisplayName("Should return assigned projects and filter dashboard priorities by scope")
        void testDashboardDataReturnsAssignedProjectsAndScope() throws Exception {
                String suffix = UUID.randomUUID().toString().substring(0, 6);
                User otherAlphaMember = userRepository.save(User.builder()
                                .email("other_" + suffix + "@testkanban.org")
                                .fullName("Other Colleague")
                                .passwordHash(passwordEncoder.encode("Pass123!"))
                                .status(UserStatus.ACTIVE)
                                .build());
                membershipRepository.save(OrganizationMembership.builder()
                                .organization(orgAlpha)
                                .user(otherAlphaMember)
                                .role(MembershipRole.MEMBER)
                                .status(MembershipStatus.ACTIVE)
                                .build());

                Project otherProject = projectRepository.save(Project.builder()
                                .organization(orgAlpha)
                                .name("Other Member Private Project")
                                .projectCode("PRJ-OTH")
                                .status(ProjectStatus.ACTIVE)
                                .owner(otherAlphaMember)
                                .build());

                taskRepository.save(Task.builder()
                                .organization(orgAlpha)
                                .project(otherProject)
                                .creator(otherAlphaMember)
                                .assignee(otherAlphaMember)
                                .title("Colleague Assigned Task")
                                .priority(TaskPriority.URGENT)
                                .status(TaskStatus.TODO)
                                .kanbanColumn(KanbanColumn.NOW)
                                .columnOrder(99)
                                .dueDate(LocalDate.now())
                                .build());

                // Default scope=MY returns only userAlpha's assigned project (Alpha Project)
                // and userAlpha's 2 tasks
                mockMvc.perform(get("/api/dashboard/data").session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.taskScope").value("MY"))
                                .andExpect(jsonPath("$.assignedProjects", hasSize(1)))
                                .andExpect(jsonPath("$.assignedProjects[0].name").value("Alpha Project"))
                                .andExpect(jsonPath("$.assignedProjects[0].roleLabel").value("Owner"))
                                .andExpect(jsonPath("$.assignedProjects[0].openTasksCount").value(2))
                                .andExpect(jsonPath("$.nowTasks", hasSize(2)))
                                .andExpect(jsonPath("$.heroPriority.title").value(not("Colleague Assigned Task")));

                // Even when scope=ALL is requested, Today dashboard returns only assigned projects and tasks
                mockMvc.perform(get("/api/dashboard/data").param("scope", "ALL").session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.taskScope").value("MY"))
                                .andExpect(jsonPath("$.assignedProjects", hasSize(1)))
                                .andExpect(jsonPath("$.nowTasks", hasSize(2)))
                                .andExpect(jsonPath("$.heroPriority.title").value("Alpha Project"));

                // Marking the active project COMPLETED still keeps it visible to assigned members with COMPLETED status
                projAlpha.setStatus(ProjectStatus.COMPLETED);
                projectRepository.save(projAlpha);

                mockMvc.perform(get("/api/dashboard/data").session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.heroPriority.title").value("Alpha Project"))
                                .andExpect(jsonPath("$.heroPriority.projectStatus").value("COMPLETED"));
        }
}
