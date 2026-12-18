package com.brick.calendar;

import com.brick.attendance.entity.AttendanceRecord;
import com.brick.attendance.entity.AttendanceStatus;
import com.brick.attendance.repository.AttendanceRecordRepository;
import com.brick.calendar.entity.*;
import com.brick.calendar.enums.CalendarProvider;
import com.brick.calendar.enums.IntegrationConnectionStatus;
import com.brick.calendar.repository.*;
import com.brick.calendar.security.TokenEncryptionService;
import com.brick.calendar.service.GoogleCalendarApiClient;
import com.brick.calendar.service.GoogleCalendarApiClient.*;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.entity.OrganizationStatus;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.project.entity.MilestoneStatus;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectMilestone;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectMilestoneRepository;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
                "brick.calendar.google.client-id=test-google-client-id",
                "brick.calendar.google.client-secret=test-google-client-secret",
                "brick.calendar.google.redirect-uri=http://localhost:8080/api/calendar/google/callback",
                "brick.calendar.google.encryption-secret=unit-test-encryption-secret-32chars!"
})
public class GoogleCalendarIntegrationTest {

        @Autowired
        private WebApplicationContext context;
        @Autowired
        private JdbcTemplate jdbcTemplate;
        private final ObjectMapper objectMapper = new ObjectMapper();
        @Autowired
        private PasswordEncoder passwordEncoder;
        @Autowired
        private TokenEncryptionService encryptionService;

        @Autowired
        private UserRepository userRepository;
        @Autowired
        private OrganizationRepository organizationRepository;
        @Autowired
        private OrganizationMembershipRepository membershipRepository;
        @Autowired
        private CalendarIntegrationRepository integrationRepository;
        @Autowired
        private CalendarProviderConfigRepository providerConfigRepository;
        @Autowired
        private CalendarSyncStateRepository syncStateRepository;
        @Autowired
        private CalendarEventSyncRepository eventSyncRepository;
        @Autowired
        private CalendarEventRepository calendarEventRepository;
        @Autowired
        private ProjectRepository projectRepository;
        @Autowired
        private ProjectMilestoneRepository milestoneRepository;
        @Autowired
        private TaskRepository taskRepository;
        @Autowired
        private AttendanceRecordRepository attendanceRepository;

        @MockitoBean
        private GoogleCalendarApiClient googleApiClient;

        private MockMvc mockMvc;
        private Organization orgAlpha;
        private User userAlpha;
        private MockHttpSession sessionAlpha;

        @BeforeEach
        void setUp() throws Exception {
                mockMvc = MockMvcBuilders.webAppContextSetup(context)
                                .apply(SecurityMockMvcConfigurers.springSecurity())
                                .defaultRequest(get("/").with(csrf()))
                                .build();

                jdbcTemplate.execute("DELETE FROM calendar_sync_logs");
                jdbcTemplate.execute("DELETE FROM calendar_sync_state");
                jdbcTemplate.execute("DELETE FROM calendar_event_sync");
                jdbcTemplate.execute("DELETE FROM calendar_sync_settings");
                jdbcTemplate.execute("DELETE FROM external_calendars");
                jdbcTemplate.execute("DELETE FROM calendar_oauth_states");
                jdbcTemplate.execute("DELETE FROM calendar_provider_configs");
                jdbcTemplate.execute("DELETE FROM calendar_integrations");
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
                jdbcTemplate.execute("DELETE FROM deadline_reminders");
                jdbcTemplate.execute("DELETE FROM user_pinned_projects");
                jdbcTemplate.execute("DELETE FROM audit_logs");
                jdbcTemplate.execute("DELETE FROM activity_events");
                jdbcTemplate.execute("DELETE FROM tasks");
                jdbcTemplate.execute("DELETE FROM project_milestones");
                jdbcTemplate.execute("DELETE FROM project_team_assignments");
                jdbcTemplate.execute("DELETE FROM projects");
                jdbcTemplate.execute("DELETE FROM attendance_records");
                jdbcTemplate.execute("DELETE FROM calendar_commitments");
                jdbcTemplate.execute("DELETE FROM calendar_needs_scheduling");
                jdbcTemplate.execute("DELETE FROM calendar_sources");
                jdbcTemplate.execute("DELETE FROM calendar_events");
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

                String suffix = UUID.randomUUID().toString().substring(0, 8);
                orgAlpha = organizationRepository.save(Organization.builder()
                                .name("GCal Org " + suffix)
                                .status(OrganizationStatus.ACTIVE)
                                .build());

                userAlpha = userRepository.save(User.builder()
                                .email("gcal_user_" + suffix + "@brick.app")
                                .fullName("Alex Johnson")
                                .passwordHash(passwordEncoder.encode("Secret123!"))
                                .status(UserStatus.ACTIVE)
                                .build());

                membershipRepository.save(OrganizationMembership.builder()
                                .organization(orgAlpha)
                                .user(userAlpha)
                                .role(MembershipRole.OWNER)
                                .status(MembershipStatus.ACTIVE)
                                .build());

                MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                                "{\"email\":\"%s\",\"password\":\"Secret123!\",\"organizationId\":\"%s\"}",
                                                userAlpha.getEmail(), orgAlpha.getId())))
                                .andExpect(status().isOk())
                                .andReturn();
                sessionAlpha = (MockHttpSession) loginRes.getRequest().getSession(false);

                Mockito.when(googleApiClient.exchangeAuthorizationCode(
                                ArgumentMatchers.anyString(),
                                ArgumentMatchers.anyString(),
                                ArgumentMatchers.anyString(),
                                ArgumentMatchers.anyString(),
                                ArgumentMatchers.anyString()))
                                .thenReturn(new GoogleTokenResponse("raw-access-token-123", "raw-refresh-token-456",
                                                3600L, "calendar.events", "Bearer"));
                Mockito.when(googleApiClient.fetchUserEmail(ArgumentMatchers.anyString()))
                                .thenReturn("alex.johnson@gmail.com");
                Mockito.when(googleApiClient.listCalendars(ArgumentMatchers.anyString()))
                                .thenReturn(List.of(
                                                new GoogleCalendarListItem("primary", "Primary Calendar",
                                                                "Asia/Kolkata", "#3B82F6", true),
                                                new GoogleCalendarListItem("work-cal-id", "Work Calendar",
                                                                "Asia/Kolkata", "#10B981", false)));
        }

        @Test
        @DisplayName("Should reject unauthenticated access to protected Google Calendar endpoints")
        void testUnauthenticatedEndpointsReturn401() throws Exception {
                mockMvc.perform(get("/api/calendar/integrations")).andExpect(status().isUnauthorized());
                mockMvc.perform(get("/api/calendar/google/connect")).andExpect(status().isUnauthorized());
                mockMvc.perform(get("/api/calendar/google/app-config")).andExpect(status().isUnauthorized());
                mockMvc.perform(get("/api/calendar/google/quick-links")).andExpect(status().isUnauthorized());
                mockMvc.perform(post("/api/calendar/google/sync")).andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Should complete Google OAuth PKCE flow, encrypt tokens at rest, and list integrations without exposing secrets")
        void testOAuthConnectAndCallbackEncryptsTokens() throws Exception {
                MvcResult initResult = mockMvc.perform(get("/api/calendar/google/connect")
                                .session(sessionAlpha)
                                .param("includeRead", "true")
                                .param("includeWrite", "true"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.configured", is(true)))
                                .andExpect(jsonPath("$.authorizationUrl", containsString("code_challenge_method=S256")))
                                .andExpect(jsonPath("$.state", not(blankString())))
                                .andReturn();

                JsonNode initJson = objectMapper.readTree(initResult.getResponse().getContentAsString());
                String state = initJson.get("state").asText();

                mockMvc.perform(get("/api/calendar/google/callback")
                                .param("code", "google-auth-code-999")
                                .param("state", state))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl("/pages/calendar/calendar-page/calendar.html?gcal=connected"));

                CalendarIntegration saved = integrationRepository
                                .findByOrganizationIdAndUserIdAndProvider(orgAlpha.getId(), userAlpha.getId(),
                                                CalendarProvider.GOOGLE)
                                .orElseThrow();

                assertThat(saved.getConnectionStatus()).isEqualTo(IntegrationConnectionStatus.CONNECTED);
                assertThat(saved.getAccountEmail()).isEqualTo("alex.johnson@gmail.com");
                assertThat(saved.getAccessTokenEncrypted()).isNotEqualTo("raw-access-token-123");
                assertThat(saved.getRefreshTokenEncrypted()).isNotEqualTo("raw-refresh-token-456");
                assertThat(encryptionService.decrypt(saved.getAccessTokenEncrypted()))
                                .isEqualTo("raw-access-token-123");
                assertThat(encryptionService.decrypt(saved.getRefreshTokenEncrypted()))
                                .isEqualTo("raw-refresh-token-456");

                String listJson = mockMvc.perform(get("/api/calendar/integrations").session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$", hasSize(3)))
                                .andExpect(jsonPath("$[0].provider", is("GOOGLE")))
                                .andExpect(jsonPath("$[0].connectionStatus", is("CONNECTED")))
                                .andExpect(jsonPath("$[0].accountEmail", is("alex.johnson@gmail.com")))
                                .andExpect(jsonPath("$[0].calendars", hasSize(2)))
                                .andExpect(jsonPath("$[1].connectionStatus", is("COMING_LATER")))
                                .andExpect(jsonPath("$[2].connectionStatus", is("COMING_LATER")))
                                .andReturn().getResponse().getContentAsString();

                assertThat(listJson).doesNotContain("raw-access-token-123");
                assertThat(listJson).doesNotContain("raw-refresh-token-456");
        }

        @Test
        @DisplayName("Should sync Projects, Tasks, Milestones, Meetings, Leave, import external Google events without duplicates, handle webhooks, and disconnect cleanly")
        void testBidirectionalSyncDeduplicationWebhookAndDisconnect() throws Exception {
                MvcResult initRes = mockMvc.perform(get("/api/calendar/google/connect").session(sessionAlpha))
                                .andExpect(status().isOk()).andReturn();
                String state = objectMapper.readTree(initRes.getResponse().getContentAsString()).get("state").asText();

                mockMvc.perform(get("/api/calendar/google/callback").param("code", "ok").param("state", state))
                                .andExpect(status().is3xxRedirection());

                Project project = projectRepository.save(Project.builder()
                                .organization(orgAlpha)
                                .name("Website Redesign")
                                .projectCode("PRJ-101")
                                .status(ProjectStatus.ACTIVE)
                                .owner(userAlpha)
                                .dueDate(LocalDate.of(2026, 12, 20))
                                .createdBy(userAlpha)
                                .build());

                milestoneRepository.save(ProjectMilestone.builder()
                                .organization(orgAlpha)
                                .project(project)
                                .seqNum(1)
                                .code("01")
                                .name("Final Delivery")
                                .status(MilestoneStatus.UPCOMING)
                                .dueDate(LocalDate.of(2026, 12, 18))
                                .build());

                taskRepository.save(Task.builder()
                                .organization(orgAlpha)
                                .project(project)
                                .taskCode("TSK-204")
                                .title("Complete login page design")
                                .assignee(userAlpha)
                                .creator(userAlpha)
                                .priority(TaskPriority.HIGH)
                                .status(TaskStatus.IN_PROGRESS)
                                .dueDate(LocalDate.of(2026, 12, 10))
                                .build());

                calendarEventRepository.save(CalendarEvent.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .user(userAlpha)
                                .title("Design System Review")
                                .eventDate(LocalDate.of(2026, 12, 12))
                                .startTime("10:00")
                                .endTime("11:00")
                                .startMinutes(600)
                                .endMinutes(660)
                                .dayOfWeek(5)
                                .category("meeting")
                                .build());

                attendanceRepository.save(AttendanceRecord.builder()
                                .organization(orgAlpha)
                                .employee(userAlpha)
                                .attendanceDate(LocalDate.of(2026, 12, 22))
                                .status(AttendanceStatus.ON_LEAVE)
                                .build());

                mockMvc.perform(put("/api/calendar/google/settings")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "syncDirection": "BIDIRECTIONAL",
                                                  "syncProjects": true,
                                                  "syncTasks": true,
                                                  "syncMilestones": true,
                                                  "syncMeetings": true,
                                                  "syncLeave": true,
                                                  "minimalDescriptions": false
                                                }
                                                """))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.syncDirection", is("BIDIRECTIONAL")))
                                .andExpect(jsonPath("$.syncLeave", is(true)));

                Mockito.when(googleApiClient.createEvent(ArgumentMatchers.anyString(), ArgumentMatchers.eq("primary"),
                                ArgumentMatchers.any(GoogleEventPayload.class)))
                                .thenAnswer(inv -> {
                                        GoogleEventPayload p = inv.getArgument(2);
                                        return new GoogleEventResponse(
                                                        "gcal-" + UUID.randomUUID().toString().substring(0, 8),
                                                        "etag-1", "confirmed", "https://calendar.google.com/event",
                                                        p.summary(), p.description(), p.location(), p.allDay(),
                                                        p.startDate(), p.endDate(), p.startDateTime(), p.endDateTime(),
                                                        null,
                                                        p.extendedPrivateProperties());
                                });

                Mockito.when(googleApiClient.updateEvent(ArgumentMatchers.anyString(), ArgumentMatchers.eq("primary"),
                                ArgumentMatchers.anyString(), ArgumentMatchers.any(GoogleEventPayload.class)))
                                .thenAnswer(inv -> new GoogleEventResponse(
                                                inv.getArgument(2), "etag-2", "confirmed", null,
                                                "Updated", null, null, true, null, null, null, null, null, Map.of()));

                Mockito.when(googleApiClient.listEvents(ArgumentMatchers.anyString(), ArgumentMatchers.eq("primary"),
                                ArgumentMatchers.isNull(), ArgumentMatchers.any(), ArgumentMatchers.any()))
                                .thenReturn(new GoogleEventsListResult(
                                                List.of(
                                                                new GoogleEventResponse(
                                                                                "ext-doc-1", "etag-ext-1", "confirmed",
                                                                                "https://calendar.google.com/doc",
                                                                                "Doctor Appointment", "Annual checkup",
                                                                                "Clinic", false,
                                                                                null, null, "2026-12-15T14:00:00+05:30",
                                                                                "2026-12-15T15:00:00+05:30", null,
                                                                                Map.of()),
                                                                new GoogleEventResponse(
                                                                                "ext-brick-echo", "etag-echo",
                                                                                "confirmed", null,
                                                                                "Website Redesign – Project Deadline",
                                                                                null, null, true,
                                                                                "2026-12-20", "2026-12-21", null, null,
                                                                                null,
                                                                                Map.of("brickManaged", "true"))),
                                                "sync-tok-1",
                                                null));

                // 1st Sync: pushes 5 items (Project, Milestone, Task, Meeting, Leave) and
                // imports 1 external event
                mockMvc.perform(post("/api/calendar/google/sync").session(sessionAlpha).with(csrf()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.createdCount", is(5)))
                                .andExpect(jsonPath("$.importedCount", is(1)));

                assertThat(eventSyncRepository.findAll()).hasSize(5);
                assertThat(calendarEventRepository
                                .findByOrganizationIdOrderByEventDateAscStartTimeAsc(orgAlpha.getId()))
                                .anyMatch(e -> e.isExternalEvent() && "Doctor Appointment".equals(e.getTitle())
                                                && "GOOGLE".equals(e.getExternalProvider()));

                // 2nd Sync with syncToken & unchanged hashes: zero duplicates created
                Mockito.when(googleApiClient.listEvents(ArgumentMatchers.anyString(), ArgumentMatchers.eq("primary"),
                                ArgumentMatchers.eq("sync-tok-1"), ArgumentMatchers.isNull(),
                                ArgumentMatchers.isNull()))
                                .thenReturn(new GoogleEventsListResult(List.of(), "sync-tok-2", null));

                mockMvc.perform(post("/api/calendar/google/sync").session(sessionAlpha).with(csrf()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.createdCount", is(0)))
                                .andExpect(jsonPath("$.updatedCount", is(0)));

                // Webhook channel notification triggers incremental pull cleanly
                CalendarIntegration gi = integrationRepository
                                .findByOrganizationIdAndUserIdAndProvider(orgAlpha.getId(), userAlpha.getId(),
                                                CalendarProvider.GOOGLE)
                                .orElseThrow();
                CalendarSyncState stateRow = syncStateRepository
                                .findByIntegrationIdAndExternalCalendarId(gi.getId(), "primary").orElseThrow();
                stateRow.setChannelId("chan-test-1");
                stateRow.setChannelToken("secret-chan-tok");
                syncStateRepository.save(stateRow);

                Mockito.when(googleApiClient.listEvents(ArgumentMatchers.anyString(), ArgumentMatchers.eq("primary"),
                                ArgumentMatchers.eq("sync-tok-2"), ArgumentMatchers.isNull(),
                                ArgumentMatchers.isNull()))
                                .thenReturn(new GoogleEventsListResult(
                                                List.of(new GoogleEventResponse(
                                                                "ext-doc-2", "etag-ext-2", "confirmed", null,
                                                                "External Flight", "Flight to BLR", "Airport", false,
                                                                null, null, "2026-12-16T09:00:00+05:30",
                                                                "2026-12-16T11:00:00+05:30", null, Map.of())),
                                                "sync-tok-3", null));

                mockMvc.perform(post("/api/calendar/google/webhook")
                                .header("X-Goog-Channel-ID", "chan-test-1")
                                .header("X-Goog-Channel-Token", "secret-chan-tok")
                                .header("X-Goog-Resource-State", "exists"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.accepted", is(true)));

                assertThat(calendarEventRepository
                                .findByOrganizationIdOrderByEventDateAscStartTimeAsc(orgAlpha.getId()))
                                .anyMatch(e -> e.isExternalEvent() && "External Flight".equals(e.getTitle()));

                // Verify status endpoint
                mockMvc.perform(get("/api/calendar/google/sync/status").session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.connectionStatus", is("CONNECTED")))
                                .andExpect(jsonPath("$.totalMappedEvents", is(5)))
                                .andExpect(jsonPath("$.recentLogs", not(empty())));

                // Verify auto-sync update when project changes deadline
                Mockito.when(googleApiClient.listEvents(ArgumentMatchers.anyString(), ArgumentMatchers.eq("primary"),
                                ArgumentMatchers.eq("sync-tok-3"), ArgumentMatchers.isNull(),
                                ArgumentMatchers.isNull()))
                                .thenReturn(new GoogleEventsListResult(List.of(), "sync-tok-4", null));
                project.setDueDate(LocalDate.of(2026, 12, 24));
                projectRepository.save(project);
                mockMvc.perform(post("/api/calendar/google/sync").session(sessionAlpha).with(csrf()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.updatedCount", is(1)));

                Mockito.verify(googleApiClient, Mockito.atLeastOnce()).updateEvent(ArgumentMatchers.anyString(),
                                ArgumentMatchers.eq("primary"), ArgumentMatchers.anyString(),
                                ArgumentMatchers.argThat(p -> "2026-12-24".equals(p.startDate())));

                // Verify disconnect revokes token and wipes encrypted credentials
                mockMvc.perform(delete("/api/calendar/google/disconnect").session(sessionAlpha).with(csrf()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status", is("DISCONNECTED")));

                Mockito.verify(googleApiClient).revokeToken("raw-refresh-token-456");
                CalendarIntegration disconnected = integrationRepository.findById(gi.getId()).orElseThrow();
                assertThat(disconnected.getConnectionStatus()).isEqualTo(IntegrationConnectionStatus.DISCONNECTED);
                assertThat(disconnected.getAccessTokenEncrypted()).isNull();
                assertThat(disconnected.getRefreshTokenEncrypted()).isNull();
        }

        @Test
        @DisplayName("Should enforce RBAC and allow Admins/Owners to save, encrypt, override, and clear workspace Google OAuth app credentials")
        void testWorkspaceGoogleOAuthAppConfigCrudAndRbac() throws Exception {
                // Non-admin member cannot mutate Google OAuth app config
                String suffix = UUID.randomUUID().toString().substring(0, 8);
                User memberUser = userRepository.save(User.builder()
                                .email("gcal_member_" + suffix + "@brick.app")
                                .fullName("Member User")
                                .passwordHash(passwordEncoder.encode("Secret123!"))
                                .status(UserStatus.ACTIVE)
                                .build());
                membershipRepository.save(OrganizationMembership.builder()
                                .organization(orgAlpha)
                                .user(memberUser)
                                .role(MembershipRole.MEMBER)
                                .status(MembershipStatus.ACTIVE)
                                .build());

                MvcResult memberLogin = mockMvc.perform(post("/api/auth/login")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                                "{\"email\":\"%s\",\"password\":\"Secret123!\",\"organizationId\":\"%s\"}",
                                                memberUser.getEmail(), orgAlpha.getId())))
                                .andExpect(status().isOk())
                                .andReturn();
                MockHttpSession sessionMember = (MockHttpSession) memberLogin.getRequest().getSession(false);

                mockMvc.perform(get("/api/calendar/google/app-config").session(sessionMember))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.canManage", is(false)))
                                .andExpect(jsonPath("$.source", is("SERVER_ENV")));

                mockMvc.perform(put("/api/calendar/google/app-config")
                                .session(sessionMember)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"clientId\":\"unauthorized-client\",\"clientSecret\":\"unauthorized-secret\"}"))
                                .andExpect(status().isForbidden());

                mockMvc.perform(delete("/api/calendar/google/app-config")
                                .session(sessionMember)
                                .with(csrf()))
                                .andExpect(status().isForbidden());

                // Owner saves workspace Google OAuth credentials
                String saveResponse = mockMvc.perform(put("/api/calendar/google/app-config")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"clientId\":\"db-google-client-99.apps.googleusercontent.com\",\"clientSecret\":\"GOCSPX-secret-value-7890\",\"redirectUri\":\"http://localhost:8080/api/calendar/google/callback\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.configured", is(true)))
                                .andExpect(jsonPath("$.source", is("ORGANIZATION_DB")))
                                .andExpect(jsonPath("$.canManage", is(true)))
                                .andExpect(jsonPath("$.clientId", is("db-google-client-99.apps.googleusercontent.com")))
                                .andExpect(jsonPath("$.hasClientSecret", is(true)))
                                .andExpect(jsonPath("$.maskedClientSecret", is("••••••••7890")))
                                .andReturn().getResponse().getContentAsString();

                assertThat(saveResponse).doesNotContain("GOCSPX-secret-value-7890");

                CalendarProviderConfig stored = providerConfigRepository
                                .findByOrganizationIdAndProvider(orgAlpha.getId(), CalendarProvider.GOOGLE)
                                .orElseThrow();
                assertThat(stored.getClientSecretEncrypted()).isNotEqualTo("GOCSPX-secret-value-7890");
                assertThat(encryptionService.decrypt(stored.getClientSecretEncrypted()))
                                .isEqualTo("GOCSPX-secret-value-7890");

                // Connect endpoint now uses DB clientId rather than server env fallback
                MvcResult initRes = mockMvc.perform(get("/api/calendar/google/connect").session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.configured", is(true)))
                                .andExpect(jsonPath("$.authorizationUrl", containsString(
                                                "client_id=db-google-client-99.apps.googleusercontent.com")))
                                .andReturn();
                String state = objectMapper.readTree(initRes.getResponse().getContentAsString()).get("state").asText();

                mockMvc.perform(get("/api/calendar/google/callback")
                                .param("code", "auth-code-db-cfg")
                                .param("state", state))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl("/pages/calendar/calendar-page/calendar.html?gcal=connected"));

                Mockito.verify(googleApiClient).exchangeAuthorizationCode(
                                ArgumentMatchers.eq("auth-code-db-cfg"),
                                ArgumentMatchers.anyString(),
                                ArgumentMatchers.eq("http://localhost:8080/api/calendar/google/callback"),
                                ArgumentMatchers.eq("db-google-client-99.apps.googleusercontent.com"),
                                ArgumentMatchers.eq("GOCSPX-secret-value-7890"));

                // Updating Client ID without sending a new Client Secret preserves encrypted
                // secret
                mockMvc.perform(put("/api/calendar/google/app-config")
                                .session(sessionAlpha)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"clientId\":\"db-google-client-100.apps.googleusercontent.com\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.clientId",
                                                is("db-google-client-100.apps.googleusercontent.com")))
                                .andExpect(jsonPath("$.maskedClientSecret", is("••••••••7890")));

                // Clearing DB credentials reverts to server env fallback cleanly
                mockMvc.perform(delete("/api/calendar/google/app-config")
                                .session(sessionAlpha)
                                .with(csrf()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.source", is("SERVER_ENV")))
                                .andExpect(jsonPath("$.clientId", is("test-google-client-id")));

                assertThat(providerConfigRepository.findByOrganizationIdAndProvider(orgAlpha.getId(),
                                CalendarProvider.GOOGLE)).isEmpty();
        }

        @Test
        @DisplayName("Should generate pre-filled Google Calendar web links across Projects, Milestones, Tasks, Meetings, and Leave")
        void testGoogleCalendarQuickLinksAndPrefilledUrls() throws Exception {
                Project project = projectRepository.save(Project.builder()
                                .organization(orgAlpha)
                                .name("Launch Portal")
                                .projectCode("PRJ-LAUNCH")
                                .owner(userAlpha)
                                .createdBy(userAlpha)
                                .status(ProjectStatus.ACTIVE)
                                .dueDate(LocalDate.of(2026, 12, 22))
                                .build());

                milestoneRepository.save(ProjectMilestone.builder()
                                .organization(orgAlpha)
                                .project(project)
                                .seqNum(1)
                                .code("01")
                                .name("Beta Freeze")
                                .status(MilestoneStatus.UPCOMING)
                                .dueDate(LocalDate.of(2026, 12, 18))
                                .build());

                taskRepository.save(Task.builder()
                                .organization(orgAlpha)
                                .project(project)
                                .title("Verify SSO Flow")
                                .taskCode("TSK-SSO")
                                .assignee(userAlpha)
                                .creator(userAlpha)
                                .status(TaskStatus.IN_PROGRESS)
                                .priority(TaskPriority.HIGH)
                                .dueDate(LocalDate.of(2026, 12, 16))
                                .build());

                CalendarEvent meeting = calendarEventRepository.save(CalendarEvent.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .user(userAlpha)
                                .title("Design Sync")
                                .eventDate(LocalDate.of(2026, 12, 15))
                                .startTime("10:00")
                                .endTime("11:30")
                                .startMinutes(600)
                                .endMinutes(690)
                                .dayOfWeek(1)
                                .category("meeting")
                                .location("Boardroom A")
                                .description("Review launch checklist")
                                .build());

                attendanceRepository.save(AttendanceRecord.builder()
                                .organization(orgAlpha)
                                .employee(userAlpha)
                                .attendanceDate(LocalDate.of(2026, 12, 29))
                                .status(AttendanceStatus.ON_LEAVE)
                                .build());

                mockMvc.perform(get("/api/calendar/google/quick-links")
                                .session(sessionAlpha)
                                .param("tz", "Asia/Kolkata")
                                .param("type", "ALL"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$", hasSize(5)))
                                .andExpect(jsonPath("$[*].entityType",
                                                containsInAnyOrder("MEETING", "PROJECT", "MILESTONE", "TASK", "LEAVE")))
                                .andExpect(jsonPath("$[?(@.entityType=='MEETING')].googleCalendarUrl",
                                                hasItem(allOf(
                                                                startsWith("https://calendar.google.com/calendar/render?action=TEMPLATE"),
                                                                containsString("dates=20261215T100000/20261215T113000"),
                                                                containsString("ctz=Asia%2FKolkata"),
                                                                containsString("location=Boardroom+A")))))
                                .andExpect(jsonPath("$[?(@.entityType=='PROJECT')].googleCalendarUrl",
                                                hasItem(containsString("dates=20261222/20261223"))));

                mockMvc.perform(get("/api/calendar/google/quick-links")
                                .session(sessionAlpha)
                                .param("type", "PROJECT"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$", hasSize(1)))
                                .andExpect(jsonPath("$[0].entityType", is("PROJECT")));

                mockMvc.perform(get("/api/calendar/events/" + meeting.getId()).session(sessionAlpha))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.googleCalendarUrl", startsWith(
                                                "https://calendar.google.com/calendar/render?action=TEMPLATE")))
                                .andExpect(jsonPath("$.googleCalendarUrl", containsString("text=Design+Sync")));
        }
}
