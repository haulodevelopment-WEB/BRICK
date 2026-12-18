package com.brick.notification;

import com.brick.notification.entity.Notification;
import com.brick.notification.repository.NotificationRepository;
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
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
public class NotificationIntegrationTest {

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
        private NotificationRepository notificationRepository;

        @Autowired
        private PasswordEncoder passwordEncoder;

        @Autowired
        private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

        private Organization orgAlpha;
        private Organization orgBeta;
        private User userAlpha;
        private User userBeta;
        private MockHttpSession sessionAlpha;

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
                jdbcTemplate.execute("DELETE FROM workspace_roles");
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
                                .name("Alpha Corp")
                                .status(OrganizationStatus.ACTIVE)
                                .build());

                orgBeta = organizationRepository.save(Organization.builder()
                                .name("Beta Corp")
                                .status(OrganizationStatus.ACTIVE)
                                .build());

                userAlpha = userRepository.save(User.builder()
                                .id(UUID.randomUUID())
                                .email("alpha@brick.com")
                                .passwordHash(passwordEncoder.encode("Password123!"))
                                .fullName("Alex Alpha")
                                .status(UserStatus.ACTIVE)
                                .build());

                userBeta = userRepository.save(User.builder()
                                .id(UUID.randomUUID())
                                .email("beta@brick.com")
                                .passwordHash(passwordEncoder.encode("Password123!"))
                                .fullName("Bob Beta")
                                .status(UserStatus.ACTIVE)
                                .build());

                membershipRepository.save(OrganizationMembership.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .user(userAlpha)
                                .role(MembershipRole.OWNER)
                                .status(MembershipStatus.ACTIVE)
                                .build());

                membershipRepository.save(OrganizationMembership.builder()
                                .id(UUID.randomUUID())
                                .organization(orgBeta)
                                .user(userBeta)
                                .role(MembershipRole.OWNER)
                                .status(MembershipStatus.ACTIVE)
                                .build());

                // Authenticate Alpha
                MvcResult authResultAlpha = mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"email\":\"alpha@brick.com\",\"password\":\"Password123!\"}"))
                                .andExpect(status().isOk())
                                .andReturn();
                sessionAlpha = (MockHttpSession) authResultAlpha.getRequest().getSession();
        }

        @Test
        @DisplayName("Fetch notifications returns zero counts and empty lists when no notifications exist without auto-seeding")
        void testFetchNotificationsReturnsZeroWhenEmptyWithoutAutoSeeding() throws Exception {
                mockMvc.perform(get("/api/notifications")
                                .session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.counts.all", is(0)))
                                .andExpect(jsonPath("$.counts.needsAction", is(0)))
                                .andExpect(jsonPath("$.counts.updates", is(0)))
                                .andExpect(jsonPath("$.counts.unread", is(0)))
                                .andExpect(jsonPath("$.attentionQueue", hasSize(0)))
                                .andExpect(jsonPath("$.updatesToday", hasSize(0)))
                                .andExpect(jsonPath("$.updatesEarlier", hasSize(0)))
                                .andExpect(jsonPath("$.activeItem").doesNotExist());
        }

        @Test
        @DisplayName("Create notification dynamically via POST API")
        void testCreateNotificationViaApi() throws Exception {
                String payload = """
                                {
                                    "title": "New Design Review Required",
                                    "subtitle": "Website Redesign Â· 10 minutes ago",
                                    "description": "Please review the updated homepage design specifications.",
                                    "category": "NEEDS_ACTION",
                                    "section": "ATTENTION_QUEUE",
                                    "filterType": "ALL",
                                    "itemType": "APPROVAL",
                                    "projectTitle": "Website Redesign",
                                    "requesterName": "Sarah K.",
                                    "requesterInitials": "SK",
                                    "dueDateStr": "Due Today",
                                    "actionLabel": "Review design"
                                }
                                """;

                mockMvc.perform(post("/api/notifications")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload)
                                .session(sessionAlpha))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.title", is("New Design Review Required")))
                                .andExpect(jsonPath("$.category", is("NEEDS_ACTION")));

                mockMvc.perform(get("/api/notifications")
                                .session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.counts.all", is(1)))
                                .andExpect(jsonPath("$.counts.needsAction", is(1)))
                                .andExpect(jsonPath("$.attentionQueue", hasSize(1)))
                                .andExpect(jsonPath("$.activeItem.title", is("New Design Review Required")));
        }

        @Test
        @DisplayName("Filter notifications by tab and secondary filters")
        void testFilterByTabAndSecondaryFilter() throws Exception {
                insertTestNotifications(orgAlpha, userAlpha);

                // Tab: NEEDS_ACTION
                mockMvc.perform(get("/api/notifications")
                                .param("tab", "NEEDS_ACTION")
                                .session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.attentionQueue", hasSize(3)))
                                .andExpect(jsonPath("$.updatesToday", hasSize(0)));

                // Tab: UPDATES
                mockMvc.perform(get("/api/notifications")
                                .param("tab", "UPDATES")
                                .session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.attentionQueue", hasSize(0)))
                                .andExpect(jsonPath("$.updatesToday", hasSize(3)))
                                .andExpect(jsonPath("$.updatesEarlier", hasSize(1)));

                // Filter: MENTIONS
                mockMvc.perform(get("/api/notifications")
                                .param("filter", "MENTIONS")
                                .session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.updatesToday", hasSize(1)))
                                .andExpect(jsonPath("$.updatesToday[0].title", containsString("mentioned you")));
        }

        @Test
        @DisplayName("Mark single notification and all notifications as read")
        void testMarkAsReadAndMarkAllAsRead() throws Exception {
                insertTestNotifications(orgAlpha, userAlpha);

                List<Notification> notifs = notificationRepository
                                .findByOrganizationIdOrderBySortOrderAscCreatedAtDesc(orgAlpha.getId());
                assertThat(notifs).isNotEmpty();
                UUID firstId = notifs.get(0).getId();

                // Mark single as read
                mockMvc.perform(put("/api/notifications/" + firstId + "/read")
                                .session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.read", is(true)));

                // Mark all as read
                mockMvc.perform(post("/api/notifications/mark-all-read")
                                .session(sessionAlpha))
                                .andExpect(status().isOk());

                // Verify unread count is 0
                mockMvc.perform(get("/api/notifications").session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.counts.unread", is(0)));
        }

        @Test
        @DisplayName("Archive, snooze and action execution")
        void testArchiveSnoozeAndAction() throws Exception {
                insertTestNotifications(orgAlpha, userAlpha);

                List<Notification> notifs = notificationRepository
                                .findByOrganizationIdOrderBySortOrderAscCreatedAtDesc(orgAlpha.getId());
                UUID id = notifs.get(0).getId();

                // Archive
                mockMvc.perform(put("/api/notifications/" + id + "/archive")
                                .session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.archived", is(true)));

                // Check archived tab has 1
                mockMvc.perform(get("/api/notifications")
                                .param("tab", "ARCHIVED")
                                .session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.counts.archived", is(1)));

                // Snooze
                UUID id2 = notifs.get(1).getId();
                mockMvc.perform(put("/api/notifications/" + id2 + "/snooze")
                                .session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.snoozed", is(true)));

                // Execute Action
                UUID id3 = notifs.get(2).getId();
                mockMvc.perform(post("/api/notifications/" + id3 + "/action")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"action\":\"APPROVE\"}")
                                .session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.read", is(true)))
                                .andExpect(jsonPath("$.archived", is(true)));
        }

        @Test
        @DisplayName("Multi-tenant isolation for notifications across organizations")
        void testMultiTenantIsolation() throws Exception {
                insertTestNotifications(orgAlpha, userAlpha);
                insertTestNotifications(orgBeta, userBeta);

                List<Notification> alphaNotifs = notificationRepository
                                .findByOrganizationIdOrderBySortOrderAscCreatedAtDesc(orgAlpha.getId());
                List<Notification> betaNotifs = notificationRepository
                                .findByOrganizationIdOrderBySortOrderAscCreatedAtDesc(orgBeta.getId());

                assertThat(alphaNotifs).hasSize(7);
                assertThat(betaNotifs).hasSize(7);
                assertThat(alphaNotifs.get(0).getOrganization().getId()).isEqualTo(orgAlpha.getId());
                assertThat(betaNotifs.get(0).getOrganization().getId()).isEqualTo(orgBeta.getId());

                // Alpha cannot mutate Beta's notification
                UUID betaId = betaNotifs.get(0).getId();
                mockMvc.perform(put("/api/notifications/" + betaId + "/read")
                                .session(sessionAlpha))
                                .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Null-recipient notifications and other users' notifications are never visible to current user")
        void testNullRecipientAndCrossUserIsolation() throws Exception {
                User colleagueAlpha = userRepository.save(User.builder()
                                .id(UUID.randomUUID())
                                .email("colleague@brick.com")
                                .passwordHash(passwordEncoder.encode("Password123!"))
                                .fullName("Colleague Alpha")
                                .status(UserStatus.ACTIVE)
                                .build());
                membershipRepository.save(OrganizationMembership.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .user(colleagueAlpha)
                                .role(MembershipRole.MEMBER)
                                .status(MembershipStatus.ACTIVE)
                                .build());

                // Legacy org-wide null recipient notification
                notificationRepository.save(Notification.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .recipient(null)
                                .section("REGISTER_TODAY")
                                .category("UPDATES")
                                .filterType("ALL")
                                .itemType("UPDATE")
                                .title("Org-wide broadcast")
                                .subtitle("Noise")
                                .isRead(false)
                                .isArchived(false)
                                .sortOrder(0)
                                .build());

                // Notification addressed only to colleagueAlpha
                notificationRepository.save(Notification.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .recipient(colleagueAlpha)
                                .section("REGISTER_TODAY")
                                .category("UPDATES")
                                .filterType("ALL")
                                .itemType("ASSIGNMENT")
                                .title("Colleague-only task")
                                .subtitle("Private to colleague")
                                .isRead(false)
                                .isArchived(false)
                                .sortOrder(0)
                                .build());

                mockMvc.perform(get("/api/notifications").session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.counts.all", is(0)))
                                .andExpect(jsonPath("$.updatesToday", hasSize(0)));
        }

        private void insertTestNotifications(Organization organization, User user) {
                Instant now = Instant.now();
                List<Notification> testList = List.of(
                                Notification.builder()
                                                .id(UUID.randomUUID())
                                                .organization(organization)
                                                .recipient(user)
                                                .section("ATTENTION_QUEUE")
                                                .category("NEEDS_ACTION")
                                                .filterType("ALL")
                                                .itemType("APPROVAL")
                                                .title("Brand identity approval")
                                                .subtitle("Brand Development Â· Your decision required")
                                                .description("Your approval is required before the client presentation.")
                                                .projectTitle("Brand Development")
                                                .requesterName("Peter K.")
                                                .requesterInitials("PK")
                                                .supportingDocTitle("Brand Identity Guidelines")
                                                .dueDateStr("Due 30 Oct")
                                                .actionLabel("Review decision")
                                                .actionUrl("/pages/projects/projects.html")
                                                .isRead(false)
                                                .isArchived(false)
                                                .sortOrder(1)
                                                .createdAt(now.minusSeconds(2700))
                                                .updatedAt(now.minusSeconds(2700))
                                                .build(),

                                Notification.builder()
                                                .id(UUID.randomUUID())
                                                .organization(organization)
                                                .recipient(user)
                                                .section("ATTENTION_QUEUE")
                                                .category("NEEDS_ACTION")
                                                .filterType("ALL")
                                                .itemType("FEEDBACK")
                                                .title("Review mobile navigation")
                                                .subtitle("Website Redesign Â· Feedback requested")
                                                .description("Please review the proposed mobile navigation transitions.")
                                                .projectTitle("Website Redesign")
                                                .requesterName("Alex R.")
                                                .requesterInitials("AR")
                                                .supportingDocTitle("Design Review Notes")
                                                .dueDateStr("Due 31 Oct")
                                                .actionLabel("Submit feedback")
                                                .actionUrl("/pages/discovery/discovery.html")
                                                .isRead(false)
                                                .isArchived(false)
                                                .sortOrder(2)
                                                .createdAt(now.minusSeconds(7200))
                                                .updatedAt(now.minusSeconds(7200))
                                                .build(),

                                Notification.builder()
                                                .id(UUID.randomUUID())
                                                .organization(organization)
                                                .recipient(user)
                                                .section("ATTENTION_QUEUE")
                                                .category("NEEDS_ACTION")
                                                .filterType("ALL")
                                                .itemType("HANDOFF")
                                                .title("Design handoff acknowledgement")
                                                .subtitle("Design â†’ Engineering Â· Response required")
                                                .description("Sprint 44 design deliverables exported to Zeplin.")
                                                .projectTitle("Client Application")
                                                .requesterName("Marcus V.")
                                                .requesterInitials("MV")
                                                .supportingDocTitle("Engineering Handoff V2")
                                                .dueDateStr("Due 02 Nov")
                                                .actionLabel("Acknowledge handoff")
                                                .actionUrl("/pages/projects/projects.html")
                                                .isRead(false)
                                                .isArchived(false)
                                                .sortOrder(3)
                                                .createdAt(now.minusSeconds(14400))
                                                .updatedAt(now.minusSeconds(14400))
                                                .build(),

                                Notification.builder()
                                                .id(UUID.randomUUID())
                                                .organization(organization)
                                                .recipient(user)
                                                .section("REGISTER_TODAY")
                                                .category("UPDATES")
                                                .filterType("MENTIONS")
                                                .itemType("MENTION")
                                                .title("Alex R. mentioned you")
                                                .subtitle("Design Review Notes Â· 12 minutes ago")
                                                .quote("\"Can we finalise the navigation direction?\"")
                                                .description("Alex R. commented on Design Review Notes.")
                                                .projectTitle("Website Redesign")
                                                .requesterName("Alex R.")
                                                .requesterInitials("AR")
                                                .supportingDocTitle("Design Review Notes")
                                                .dueDateStr("Today")
                                                .actionLabel("Reply in thread")
                                                .actionUrl("/pages/discovery/discovery.html")
                                                .isRead(false)
                                                .isArchived(false)
                                                .sortOrder(4)
                                                .createdAt(now.minusSeconds(720))
                                                .updatedAt(now.minusSeconds(720))
                                                .build(),

                                Notification.builder()
                                                .id(UUID.randomUUID())
                                                .organization(organization)
                                                .recipient(user)
                                                .section("REGISTER_TODAY")
                                                .category("UPDATES")
                                                .filterType("FOLLOWING")
                                                .itemType("ASSIGNMENT")
                                                .title("You were assigned a new task")
                                                .subtitle("Update design components Â· Client Application")
                                                .description("You have been assigned to task T-018.")
                                                .projectTitle("Client Application")
                                                .requesterName("Marcus V.")
                                                .requesterInitials("MV")
                                                .supportingDocTitle("Design System Tokens")
                                                .dueDateStr("Due 04 Nov")
                                                .actionLabel("Open task")
                                                .actionUrl("/pages/dashboard/dashboard.html")
                                                .isRead(false)
                                                .isArchived(false)
                                                .sortOrder(5)
                                                .createdAt(now.minusSeconds(3600))
                                                .updatedAt(now.minusSeconds(3600))
                                                .build(),

                                Notification.builder()
                                                .id(UUID.randomUUID())
                                                .organization(organization)
                                                .recipient(user)
                                                .section("REGISTER_TODAY")
                                                .category("UPDATES")
                                                .filterType("ALL")
                                                .itemType("DECISION")
                                                .title("Design specifications approved")
                                                .subtitle("Website Redesign Â· Engineering handoff")
                                                .description("Elena T. has approved the design specifications.")
                                                .projectTitle("Website Redesign")
                                                .requesterName("Elena T.")
                                                .requesterInitials("ET")
                                                .supportingDocTitle("Specifications V1.4")
                                                .dueDateStr("3 hours ago")
                                                .actionLabel("View milestone")
                                                .actionUrl("/pages/projects/projects.html")
                                                .isRead(false)
                                                .isArchived(false)
                                                .sortOrder(6)
                                                .createdAt(now.minusSeconds(10800))
                                                .updatedAt(now.minusSeconds(10800))
                                                .build(),

                                Notification.builder()
                                                .id(UUID.randomUUID())
                                                .organization(organization)
                                                .recipient(user)
                                                .section("REGISTER_EARLIER")
                                                .category("UPDATES")
                                                .filterType("ALL")
                                                .itemType("CALENDAR")
                                                .title("Client review rescheduled")
                                                .subtitle("Brand Development Â· Calendar update")
                                                .description("The quarterly client review has been moved.")
                                                .projectTitle("Brand Development")
                                                .requesterName("Peter K.")
                                                .requesterInitials("PK")
                                                .supportingDocTitle("Client Presentation Deck")
                                                .dueDateStr("Yesterday")
                                                .actionLabel("Open calendar")
                                                .actionUrl("/pages/calendar/calendar-page/calendar.html")
                                                .isRead(true)
                                                .isArchived(false)
                                                .sortOrder(7)
                                                .createdAt(now.minusSeconds(86400))
                                                .updatedAt(now.minusSeconds(86400))
                                                .build());
                notificationRepository.saveAll(testList);
        }
}
