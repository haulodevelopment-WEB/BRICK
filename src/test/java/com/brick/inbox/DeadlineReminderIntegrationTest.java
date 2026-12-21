package com.brick.inbox;

import com.brick.inbox.entity.DeadlineReminder;
import com.brick.inbox.repository.DeadlineReminderRepository;
import com.brick.inbox.repository.InboxItemRepository;
import com.brick.inbox.service.DeadlineReminderService;
import com.brick.organization.entity.*;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.project.entity.MilestoneStatus;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectMilestone;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectMilestoneRepository;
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
import org.springframework.jdbc.core.JdbcTemplate;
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
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
public class DeadlineReminderIntegrationTest {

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
        private PasswordEncoder passwordEncoder;
        @Autowired
        private ProjectRepository projectRepository;
        @Autowired
        private TaskRepository taskRepository;
        @Autowired
        private ProjectMilestoneRepository milestoneRepository;
        @Autowired
        private DeadlineReminderRepository reminderRepository;
        @Autowired
        private InboxItemRepository inboxItemRepository;
        @Autowired
        private DeadlineReminderService deadlineReminderService;

        private MockMvc mockMvc;
        private Organization orgAlpha;
        private Organization orgBeta;
        private User userAlpha;
        private User userBeta;
        private MockHttpSession sessionAlpha;
        private MockHttpSession sessionBeta;

        @BeforeEach
        void setUp() throws Exception {
                mockMvc = MockMvcBuilders.webAppContextSetup(context)
                                .apply(SecurityMockMvcConfigurers.springSecurity())
                                .defaultRequest(get("/").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                                .build();

                jdbcTemplate.execute("DELETE FROM deadline_reminders");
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
                jdbcTemplate.execute("DELETE FROM user_pinned_projects");
                jdbcTemplate.execute("DELETE FROM workspace_role_permissions");
                jdbcTemplate.execute("DELETE FROM workspace_security_policies");
                jdbcTemplate.execute("DELETE FROM workspace_integrations");
                jdbcTemplate.execute("DELETE FROM workspace_settings");
                jdbcTemplate.execute("DELETE FROM employee_shared_documents");
                jdbcTemplate.execute("DELETE FROM employee_collaborations");
                jdbcTemplate.execute("DELETE FROM employee_responsibilities");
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
                jdbcTemplate.execute("DELETE FROM teams");
                jdbcTemplate.execute("DELETE FROM employees");
                jdbcTemplate.execute("DELETE FROM departments");
                jdbcTemplate.execute("DELETE FROM organization_memberships");
                jdbcTemplate.execute("DELETE FROM legal_acceptances");
                jdbcTemplate.execute("DELETE FROM user_profiles");
                jdbcTemplate.execute("DELETE FROM users");
                jdbcTemplate.execute("DELETE FROM organizations");

                String runTag = UUID.randomUUID().toString().substring(0, 8);
                orgAlpha = organizationRepository.save(Organization.builder()
                                .id(UUID.randomUUID()).name("Deadline Alpha " + runTag).status(OrganizationStatus.ACTIVE)
                                .build());
                orgBeta = organizationRepository.save(Organization.builder()
                                .id(UUID.randomUUID()).name("Deadline Beta " + runTag).status(OrganizationStatus.ACTIVE).build());

                userAlpha = createUser("Alpha Owner", "alpha_" + runTag + "@deadlines.app", orgAlpha, MembershipRole.OWNER);
                userBeta = createUser("Beta Owner", "beta_" + runTag + "@deadlines.app", orgBeta, MembershipRole.OWNER);

                sessionAlpha = login(userAlpha.getEmail(), orgAlpha.getId());
                sessionBeta = login(userBeta.getEmail(), orgBeta.getId());
        }

        private User createUser(String name, String email, Organization org, MembershipRole role) {
                User u = userRepository.save(User.builder()
                                .id(UUID.randomUUID())
                                .fullName(name)
                                .email(email)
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
                return u;
        }

        private MockHttpSession login(String email, UUID orgId) throws Exception {
                MvcResult res = mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                                "{\"email\":\"%s\",\"password\":\"Password123!\",\"organizationId\":\"%s\"}",
                                                email, orgId)))
                                .andExpect(status().isOk())
                                .andReturn();
                return (MockHttpSession) res.getRequest().getSession(false);
        }

        @Test
        @DisplayName("Deadlines Schedule, Overdue Dedup, Reschedule & Completion Cancellation")
        void testDeadlineScheduleAndOverview() throws Exception {
                LocalDate today = LocalDate.now();

                // 1. Overdue task -> should schedule single OVERDUE reminder and NOT repeat on
                // duplicate sweeps
                Task overdueTask = taskRepository.save(Task.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .creator(userAlpha)
                                .assignee(userAlpha)
                                .title("Overdue API Spec")
                                .priority(TaskPriority.URGENT)
                                .status(TaskStatus.IN_PROGRESS)
                                .kanbanColumn(KanbanColumn.NOW)
                                .dueDate(today.minusDays(2))
                                .build());
                deadlineReminderService.syncTaskSchedule(overdueTask, null);

                // 2. Project due today -> generates DUE_TODAY immediately due
                Project todayProject = projectRepository.save(Project.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .name("Website Launch")
                                .owner(userAlpha)
                                .status(ProjectStatus.ACTIVE)
                                .priority("HIGH")
                                .dueDate(today)
                                .build());
                deadlineReminderService.syncProjectSchedule(todayProject, null);

                // Make scheduledAt <= now for both due items and run sweep TWICE -> still max 1
                // overdue + 1 today notification
                int firstSweep = deadlineReminderService.processDueReminders();
                assertTrue(firstSweep >= 1);
                int secondSweep = deadlineReminderService.processDueReminders();
                assertEquals(0, secondSweep);

                long overdueInboxCount = inboxItemRepository.findAllForUser(orgAlpha.getId(), userAlpha.getId())
                                .stream()
                                .filter(i -> "TASK_OVERDUE".equalsIgnoreCase(i.getNotificationType()))
                                .count();
                assertEquals(1L, overdueInboxCount);

                // 3. Milestone rescheduled -> cancels old PENDING, tracks rescheduledFromDate
                ProjectMilestone milestone = milestoneRepository.save(ProjectMilestone.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .project(todayProject)
                                .seqNum(1)
                                .code("01")
                                .name("Beta Signoff")
                                .status(MilestoneStatus.UPCOMING)
                                .dueDate(today.plusDays(3))
                                .build());
                deadlineReminderService.syncMilestoneSchedule(milestone, null);

                milestone.setDueDate(today.plusDays(10));
                milestoneRepository.save(milestone);
                deadlineReminderService.syncMilestoneSchedule(milestone, today.plusDays(3));

                // 4. Deadlines Overview API groups overdue, dueToday, next30Days, and
                // rescheduled accurately + isolates Org Beta
                mockMvc.perform(get("/api/inbox/deadlines").session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.counts.overdue", is(1)))
                                .andExpect(jsonPath("$.counts.dueToday", is(1)))
                                .andExpect(jsonPath("$.counts.next30Days", is(1)))
                                .andExpect(jsonPath("$.counts.rescheduled", is(1)))
                                .andExpect(jsonPath("$.overdue[0].title", is("Overdue API Spec")))
                                .andExpect(jsonPath("$.dueToday[0].title", is("Website Launch")));

                mockMvc.perform(get("/api/inbox/deadlines").session(sessionBeta))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.counts.overdue", is(0)))
                                .andExpect(jsonPath("$.counts.dueToday", is(0)));

                // 5. Completing project cancels remaining future reminders
                todayProject.setStatus(ProjectStatus.COMPLETED);
                todayProject.setCompletedAt(Instant.now());
                projectRepository.save(todayProject);
                deadlineReminderService.syncProjectSchedule(todayProject, todayProject.getDueDate());

                List<DeadlineReminder> pendingAfterComplete = reminderRepository
                                .findByOrganizationIdAndEntityTypeAndEntityIdAndStatus(orgAlpha.getId(), "PROJECT",
                                                todayProject.getId(), "PENDING");
                assertTrue(pendingAfterComplete.isEmpty());
        }

        @Test
        @DisplayName("Admin Deadline Intervals Persist via Settings Notifications API")
        void testAdminDeadlineIntervalSettings() throws Exception {
                mockMvc.perform(put("/api/settings/notifications")
                                .session(sessionAlpha)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                    "notifyDeadlines": true,
                                                    "notifyMilestones": false,
                                                    "projectReminderDays": "14,7,2,0",
                                                    "taskReminderDays": "5,1,0",
                                                    "overdueRemindersEnabled": false,
                                                    "deadlineRecipientPolicy": "ASSIGNED_ONLY"
                                                }
                                                """))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.notifyDeadlines", is(true)))
                                .andExpect(jsonPath("$.notifyMilestones", is(false)))
                                .andExpect(jsonPath("$.projectReminderDays", is("14,7,2,0")))
                                .andExpect(jsonPath("$.taskReminderDays", is("5,1,0")))
                                .andExpect(jsonPath("$.overdueRemindersEnabled", is(false)))
                                .andExpect(jsonPath("$.deadlineRecipientPolicy", is("ASSIGNED_ONLY")));
        }

        @Test
        @DisplayName("Default ASSIGNED_ONLY policy delivers task deadline notifications strictly to task assignee, never creator/Owner")
        void testTaskDeadlineRemindersDeliveredOnlyToAssignee() throws Exception {
                User assignee = createUser("Worker Assignee", "worker_" + UUID.randomUUID().toString().substring(0, 8) + "@deadlines.app", orgAlpha, MembershipRole.MEMBER);
                MockHttpSession assigneeSession = login(assignee.getEmail(), orgAlpha.getId());

                Project proj = projectRepository.save(Project.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .name("Core Backend")
                                .owner(userAlpha)
                                .status(ProjectStatus.ACTIVE)
                                .priority("HIGH")
                                .build());

                Task assignedTask = taskRepository.save(Task.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .project(proj)
                                .creator(userAlpha)
                                .assignee(assignee)
                                .title("Fix OAuth token expiry")
                                .priority(TaskPriority.HIGH)
                                .status(TaskStatus.IN_PROGRESS)
                                .kanbanColumn(KanbanColumn.NOW)
                                .dueDate(LocalDate.now().minusDays(2))
                                .build());

                deadlineReminderService.syncTaskSchedule(assignedTask, null);
                Instant pastDue = Instant.now().minusSeconds(5);
                List<DeadlineReminder> pending = reminderRepository.findAll().stream()
                                .filter(r -> r.getOrganization() != null && orgAlpha.getId().equals(r.getOrganization().getId()))
                                .toList();
                pending.forEach(r -> r.setScheduledAt(pastDue));
                reminderRepository.saveAll(pending);
                int dispatched = deadlineReminderService.processDueReminders(orgAlpha.getId());
                assertEquals(1, dispatched);

                // Assignee receives the task overdue reminder; creator/Owner does not
                mockMvc.perform(get("/api/inbox?tab=ALL").session(assigneeSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.counts.all", is(1)))
                                .andExpect(jsonPath("$.updatesToday[0].notificationType", is("TASK_OVERDUE")));

                mockMvc.perform(get("/api/inbox?tab=ALL").session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.counts.all", is(0)));
        }
}
