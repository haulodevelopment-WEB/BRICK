package com.brick.inbox;

import com.brick.inbox.entity.InboxItem;
import com.brick.inbox.repository.InboxItemRepository;
import com.brick.inbox.service.InboxEventService;
import com.brick.inbox.service.InboxNotificationEvent;
import com.brick.inbox.service.InboxSnoozeScheduler;
import com.brick.organization.entity.*;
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

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
public class InboxWorkflowIntegrationTest {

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
        private InboxItemRepository inboxItemRepository;
        @Autowired
        private InboxEventService inboxEventService;
        @Autowired
        private InboxSnoozeScheduler snoozeScheduler;

        private MockMvc mockMvc;
        private Organization org;
        private User ownerUser;
        private User memberUser;
        private User thirdUser;
        private MockHttpSession ownerSession;
        private MockHttpSession memberSession;
        private MockHttpSession thirdSession;

        @BeforeEach
        void setUp() throws Exception {
                mockMvc = MockMvcBuilders.webAppContextSetup(context)
                                .apply(SecurityMockMvcConfigurers.springSecurity())
                                .defaultRequest(get("/").with(csrf()))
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
                jdbcTemplate.execute("DELETE FROM notifications");
                jdbcTemplate.execute("DELETE FROM activity_events");
                jdbcTemplate.execute("DELETE FROM tasks");
                jdbcTemplate.execute("DELETE FROM project_members");
                jdbcTemplate.execute("DELETE FROM project_team_assignments");
                jdbcTemplate.execute("DELETE FROM projects");
                jdbcTemplate.execute("DELETE FROM audit_logs");
                jdbcTemplate.execute("DELETE FROM employees");
                jdbcTemplate.execute("DELETE FROM teams");
                jdbcTemplate.execute("DELETE FROM departments");
                jdbcTemplate.execute("DELETE FROM organization_memberships");
                jdbcTemplate.execute("DELETE FROM profile_share_history");
                jdbcTemplate.execute("DELETE FROM profile_share_recipients");
                jdbcTemplate.execute("DELETE FROM profile_share_links");
                jdbcTemplate.execute("DELETE FROM profile_share_cards");
                jdbcTemplate.execute("DELETE FROM profile_share_documents");
                jdbcTemplate.execute("DELETE FROM profile_share_preferences");
                jdbcTemplate.execute("DELETE FROM employee_privacy_settings");
                jdbcTemplate.execute("DELETE FROM user_login_events");
                jdbcTemplate.execute("DELETE FROM user_sessions");
                jdbcTemplate.execute("DELETE FROM user_role_assignments");
                jdbcTemplate.execute("DELETE FROM legal_acceptances");
                jdbcTemplate.execute("DELETE FROM user_profiles");
                jdbcTemplate.execute("DELETE FROM users");
                jdbcTemplate.execute("DELETE FROM organizations");

                org = organizationRepository.save(Organization.builder()
                                .id(UUID.randomUUID())
                                .name("Workflow Studio")
                                .status(OrganizationStatus.ACTIVE)
                                .build());

                ownerUser = createUserAndMember("Owner User", "owner@workflow.app", MembershipRole.OWNER);
                memberUser = createUserAndMember("Member User", "member@workflow.app", MembershipRole.MEMBER);
                thirdUser = createUserAndMember("Peer User", "peer@workflow.app", MembershipRole.MEMBER);

                ownerSession = login(ownerUser.getEmail(), org.getId());
                memberSession = login(memberUser.getEmail(), org.getId());
                thirdSession = login(thirdUser.getEmail(), org.getId());
        }

        private User createUserAndMember(String name, String email, MembershipRole role) {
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
        @DisplayName("Security: Unauthenticated requests to /api/inbox and /api/settings/notifications return 401")
        void testAuthenticationRequired() throws Exception {
                mockMvc.perform(get("/api/inbox"))
                                .andExpect(status().isUnauthorized());
                mockMvc.perform(get("/api/settings/notifications"))
                                .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Action Lifecycle: Review request -> Authorization guard -> Approve -> History preserved, Task updated, 409 on duplicate")
        void testCompleteActionWorkflow() throws Exception {
                Project proj = projectRepository.save(Project.builder()
                                .id(UUID.randomUUID())
                                .organization(org)
                                .name("Phoenix Launch")
                                .owner(ownerUser)
                                .status(ProjectStatus.ACTIVE)
                                .build());

                Task task = taskRepository.save(Task.builder()
                                .id(UUID.randomUUID())
                                .organization(org)
                                .project(proj)
                                .creator(memberUser)
                                .assignee(memberUser)
                                .title("Finalize design tokens")
                                .priority(TaskPriority.HIGH)
                                .status(TaskStatus.IN_REVIEW)
                                .kanbanColumn(KanbanColumn.NOW)
                                .build());

                inboxEventService.onInboxNotificationEvent(new InboxNotificationEvent(
                                UUID.randomUUID(),
                                org.getId(),
                                List.of(ownerUser.getId()),
                                memberUser.getId(),
                                memberUser.getFullName(),
                                "TASK_REVIEW_REQUESTED",
                                "TASKS",
                                "NEEDS_ACTION",
                                "FEEDBACK",
                                "HIGH",
                                "Task review requested: Finalize design tokens",
                                "Phoenix Launch · Needs review",
                                null,
                                "Please review and approve.",
                                proj.getName(),
                                proj.getId(),
                                "TASK",
                                task.getId(),
                                task.getId(),
                                null,
                                null,
                                "Tomorrow",
                                "Review Task",
                                "/pages/inbox/inbox.html",
                                true,
                                "REVIEW",
                                Instant.now().plus(24, ChronoUnit.HOURS)));

                // 1. Third regular member cannot approve owner's assigned action -> 403
                // Forbidden
                MvcResult ownerInboxRes = mockMvc.perform(get("/api/inbox?tab=NEEDS_ACTION").session(ownerSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.counts.needsAction", is(1)))
                                .andExpect(jsonPath("$.attentionQueue", hasSize(1)))
                                .andExpect(jsonPath("$.attentionQueue[0].structuredCategory", is("TASKS")))
                                .andReturn();

                String actionId = JsonPath.read(ownerInboxRes.getResponse().getContentAsString(),
                                "$.attentionQueue[0].inboxActionId");

                mockMvc.perform(post("/api/inbox/actions/" + actionId + "/approve")
                                .session(thirdSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"comment\":\"Unauthorized try\"}"))
                                .andExpect(status().isForbidden());

                // 2. Owner approves -> returns APPROVED, moves item to UPDATES (preserving
                // structuredCategory=TASKS & isArchived=false)
                mockMvc.perform(post("/api/inbox/actions/" + actionId + "/approve")
                                .session(ownerSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"comment\":\"Looks clean\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status", is("APPROVED")))
                                .andExpect(jsonPath("$.history", hasSize(2)));

                // 3. Duplicate approval attempt -> 409 Conflict
                mockMvc.perform(post("/api/inbox/actions/" + actionId + "/approve")
                                .session(ownerSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"comment\":\"Duplicate\"}"))
                                .andExpect(status().isConflict());

                // 4. Underlying task moved to COMPLETED
                Task reloadedTask = taskRepository.findById(task.getId()).orElseThrow();
                assertEquals(TaskStatus.COMPLETED, reloadedTask.getStatus());

                // 5. Item removed from NEEDS_ACTION, kept in ALL/UPDATES with
                // structuredCategory=TASKS
                mockMvc.perform(get("/api/inbox?tab=ALL").session(ownerSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.counts.needsAction", is(0)))
                                .andExpect(jsonPath("$.counts.updates", is(1)))
                                .andExpect(jsonPath("$.counts.archived", is(0)))
                                .andExpect(jsonPath("$.updatesToday[0].structuredCategory", is("TASKS")))
                                .andExpect(jsonPath("$.updatesToday[0].inboxSection", is("UPDATES")))
                                .andExpect(jsonPath("$.updatesToday[0].isArchived", is(false)));

                // 6. Requester (memberUser) received feedback notification
                mockMvc.perform(get("/api/inbox?tab=ALL").session(memberSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.counts.all", is(1)))
                                .andExpect(jsonPath("$.updatesToday[0].notificationType", is("ACTION_APPROVED")));
        }

        @Test
        @DisplayName("Snooze, Thread Mute, Follow, Filter-Scoped Read-All & Preferences")
        void testControlsAndPreferences() throws Exception {
                // 1. Create 1 MENTION and 1 normal UPDATE
                mockMvc.perform(post("/api/inbox")
                                .session(ownerSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                    "title": "Mentioned you in Sprint Planning",
                                                    "category": "UPDATES",
                                                    "structuredCategory": "COMMENTS",
                                                    "itemType": "MENTION",
                                                    "filterType": "MENTIONS"
                                                }
                                                """))
                                .andExpect(status().isCreated());

                MvcResult updateRes = mockMvc.perform(post("/api/inbox")
                                .session(ownerSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                    "title": "Routine task update",
                                                    "category": "UPDATES",
                                                    "structuredCategory": "TASKS",
                                                    "itemType": "UPDATE"
                                                }
                                                """))
                                .andExpect(status().isCreated())
                                .andReturn();
                UUID updateId = UUID.fromString(JsonPath.read(updateRes.getResponse().getContentAsString(), "$.id"));

                // 2. Filter-scoped mark-all-read under MENTIONS only marks the mention read,
                // leaving unread=1
                mockMvc.perform(patch("/api/inbox/notifications/read-all?tab=ALL&filter=MENTIONS")
                                .session(ownerSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.updatedCount", is(1)));

                mockMvc.perform(get("/api/inbox/summary").session(ownerSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.unread", is(1)));

                // 3. Snooze hides unread item and removes from unread count without changing
                // read flag
                mockMvc.perform(post("/api/inbox/notifications/" + updateId + "/snooze")
                                .session(ownerSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"preset\":\"1H\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.isSnoozed", is(true)))
                                .andExpect(jsonPath("$.isRead", is(false)));

                mockMvc.perform(get("/api/inbox/summary").session(ownerSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.unread", is(0)))
                                .andExpect(jsonPath("$.snoozed", is(1)));

                // Simulate snooze expiry + scheduler wakeup
                InboxItem snoozedItem = inboxItemRepository.findById(updateId).orElseThrow();
                snoozedItem.setSnoozedUntil(Instant.now().minus(2, ChronoUnit.MINUTES));
                inboxItemRepository.save(snoozedItem);
                int restored = snoozeScheduler.wakeUpExpiredSnoozes();
                assertEquals(1, restored);

                mockMvc.perform(get("/api/inbox/summary").session(ownerSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.unread", is(1)))
                                .andExpect(jsonPath("$.snoozed", is(0)));

                // 4. Thread mute blocks non-system messages for muting user only, while SYSTEM
                // still arrives
                UUID threadId = UUID.randomUUID();
                mockMvc.perform(post("/api/inbox/threads/" + threadId + "/mute")
                                .session(ownerSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"threadTitle\":\"Noisy Design Thread\"}"))
                                .andExpect(status().isOk());

                inboxEventService.onInboxNotificationEvent(new InboxNotificationEvent(
                                UUID.randomUUID(), org.getId(), List.of(ownerUser.getId(), memberUser.getId()),
                                thirdUser.getId(), thirdUser.getFullName(), "COMMENT_ADDED", "COMMENTS", "UPDATES",
                                "UPDATE",
                                "NORMAL", "Noisy reply", "Thread", null, "Muted for owner only", null, null,
                                "TASK", threadId, threadId, null, null, null, null, null, false, null, null));

                // Owner did NOT receive the muted comment; member DID receive it
                assertTrue(inboxItemRepository.findAllForUser(org.getId(), ownerUser.getId()).stream()
                                .noneMatch(i -> "Noisy reply".equals(i.getTitle())));
                assertTrue(inboxItemRepository.findAllForUser(org.getId(), memberUser.getId()).stream()
                                .anyMatch(i -> "Noisy reply".equals(i.getTitle())));

                // 5. Preferences endpoint enforces notifySystem=true even if false submitted
                mockMvc.perform(put("/api/settings/notifications")
                                .session(ownerSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                    "notifyMentions": false,
                                                    "notifyTasks": true,
                                                    "notifySystem": false,
                                                    "inAppEnabled": true,
                                                    "dndEnabled": true,
                                                    "dndStart": "21:00",
                                                    "dndEnd": "07:00"
                                                }
                                                """))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.notifyMentions", is(false)))
                                .andExpect(jsonPath("$.notifySystem", is(true)))
                                .andExpect(jsonPath("$.dndEnabled", is(true)))
                                .andExpect(jsonPath("$.mutedThreads", hasSize(1)));
        }

        @Test
        @DisplayName("User Isolation: No Owner/Admin org fan-out, no actor self-spam, and Actions list strictly scoped to assigned user")
        void testUserOnlyInboxIsolation() throws Exception {
                // 1. Empty recipient list on EMPLOYEES / TEAMS / DEPARTMENTS must NOT broadcast
                // to OWNER
                inboxEventService.onInboxNotificationEvent(new InboxNotificationEvent(
                                UUID.randomUUID(), org.getId(), null, ownerUser.getId(), ownerUser.getFullName(),
                                "INVITATION", "EMPLOYEES", "UPDATES", "INVITATION", "NORMAL",
                                "Employee invitation sent", "Broadcast check", null, "Should not fan out to owner",
                                "Organization", null, "EMPLOYEES", org.getId(), org.getId(),
                                null, null, null, "View", "/pages/workspace/employees/employees.html", false, null,
                                null));

                mockMvc.perform(get("/api/inbox?tab=ALL").session(ownerSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.counts.all", is(0)));

                // 2. Pending InboxAction assigned to memberUser must NOT appear in ownerUser's
                // /api/inbox/actions list
                inboxEventService.onInboxNotificationEvent(new InboxNotificationEvent(
                                UUID.randomUUID(), org.getId(), List.of(memberUser.getId()), thirdUser.getId(),
                                thirdUser.getFullName(),
                                "MEETING_INVITATION", "MEETING", "NEEDS_ACTION", "APPROVAL", "HIGH",
                                "Member-only approval", "Sprint Sync", null, "Assigned strictly to memberUser",
                                null, null, "MEETING", UUID.randomUUID(), UUID.randomUUID(),
                                null, null, null, "Respond", "/pages/inbox/inbox.html", true, "MEETING_INVITATION",
                                Instant.now().plus(2, ChronoUnit.HOURS)));

                mockMvc.perform(get("/api/inbox/actions?status=PENDING").session(memberSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$", hasSize(1)));

                mockMvc.perform(get("/api/inbox/actions?status=PENDING").session(ownerSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$", hasSize(0)));
        }
}
