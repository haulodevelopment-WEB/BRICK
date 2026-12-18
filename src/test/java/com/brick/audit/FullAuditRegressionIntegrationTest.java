package com.brick.audit;

import com.brick.calendar.entity.CalendarEvent;
import com.brick.calendar.enums.SyncEntityType;
import com.brick.calendar.service.CalendarEventMapper;
import com.brick.calendar.service.GoogleCalendarApiClient.GoogleEventPayload;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
public class FullAuditRegressionIntegrationTest {

        @Autowired
        private WebApplicationContext context;
        @Autowired
        private JdbcTemplate jdbcTemplate;
        @Autowired
        private UserRepository userRepository;
        @Autowired
        private OrganizationRepository organizationRepository;
        @Autowired
        private OrganizationMembershipRepository membershipRepository;
        @Autowired
        private PasswordEncoder passwordEncoder;
        @Autowired
        private CalendarEventMapper calendarEventMapper;

        private MockMvc mockMvc;
        private Organization orgAlpha;
        private Organization orgBeta;
        private User ownerAlpha;
        private User memberAlpha;
        private User existingUserBeta;
        private MockHttpSession ownerAlphaSession;
        private MockHttpSession memberAlphaSession;

        @BeforeEach
        void setUp() throws Exception {
                mockMvc = MockMvcBuilders.webAppContextSetup(context)
                                .apply(SecurityMockMvcConfigurers.springSecurity())
                                .defaultRequest(get("/").with(
                                                org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                                                .csrf()))
                                .build();

                jdbcTemplate.execute("DELETE FROM personal_message_request_history");
                jdbcTemplate.execute("DELETE FROM personal_message_requests");
                jdbcTemplate.execute("DELETE FROM personal_message_attachments");
                jdbcTemplate.execute("DELETE FROM personal_messages");
                jdbcTemplate.execute("DELETE FROM personal_conversation_members");
                jdbcTemplate.execute("DELETE FROM personal_conversations");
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
                jdbcTemplate.execute("DELETE FROM daily_updates");
                jdbcTemplate.execute("DELETE FROM calendar_sync_logs");
                jdbcTemplate.execute("DELETE FROM calendar_sync_state");
                jdbcTemplate.execute("DELETE FROM calendar_event_sync");
                jdbcTemplate.execute("DELETE FROM calendar_sync_settings");
                jdbcTemplate.execute("DELETE FROM external_calendars");
                jdbcTemplate.execute("DELETE FROM calendar_oauth_states");
                jdbcTemplate.execute("DELETE FROM calendar_provider_configs");
                jdbcTemplate.execute("DELETE FROM calendar_integrations");
                jdbcTemplate.execute("DELETE FROM calendar_commitments");
                jdbcTemplate.execute("DELETE FROM calendar_needs_scheduling");
                jdbcTemplate.execute("DELETE FROM calendar_sources");
                jdbcTemplate.execute("DELETE FROM calendar_team_availability");
                jdbcTemplate.execute("DELETE FROM calendar_events");
                jdbcTemplate.execute("DELETE FROM task_linked_documents");
                jdbcTemplate.execute("DELETE FROM task_subtasks");
                jdbcTemplate.execute("DELETE FROM activity_events");
                jdbcTemplate.execute("DELETE FROM tasks");
                jdbcTemplate.execute("DELETE FROM project_milestones");
                jdbcTemplate.execute("DELETE FROM project_document_collaborators");
                jdbcTemplate.execute("DELETE FROM project_documents");
                jdbcTemplate.execute("DELETE FROM project_decisions");
                jdbcTemplate.execute("DELETE FROM project_specifications");
                jdbcTemplate.execute("DELETE FROM project_members");
                jdbcTemplate.execute("DELETE FROM project_team_assignments");
                jdbcTemplate.execute("DELETE FROM user_pinned_projects");
                jdbcTemplate.execute("DELETE FROM projects");
                jdbcTemplate.execute("DELETE FROM workspace_role_permissions");
                jdbcTemplate.execute("DELETE FROM workspace_security_policies");
                jdbcTemplate.execute("DELETE FROM workspace_integrations");
                jdbcTemplate.execute("DELETE FROM workspace_settings");
                jdbcTemplate.execute("DELETE FROM employee_shared_documents");
                jdbcTemplate.execute("DELETE FROM employee_collaborations");
                jdbcTemplate.execute("DELETE FROM employee_responsibilities");
                jdbcTemplate.execute("DELETE FROM workspace_roles");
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
                                .name("Alpha Org")
                                .status(OrganizationStatus.ACTIVE)
                                .build());
                orgBeta = organizationRepository.save(Organization.builder()
                                .id(UUID.randomUUID())
                                .name("Beta Org")
                                .status(OrganizationStatus.ACTIVE)
                                .build());

                ownerAlpha = createUser(orgAlpha, "Alpha Owner", "owner@alpha.app", "OwnerPass123!",
                                MembershipRole.OWNER);
                memberAlpha = createUser(orgAlpha, "Alpha Member", "member@alpha.app", "MemberPass123!",
                                MembershipRole.MEMBER);
                existingUserBeta = createUser(orgBeta, "Beta Existing", "existing@beta.app", "ExistingPass123!",
                                MembershipRole.OWNER);

                ownerAlphaSession = login(ownerAlpha.getEmail(), "OwnerPass123!");
                memberAlphaSession = login(memberAlpha.getEmail(), "MemberPass123!");
        }

        private User createUser(Organization org, String fullName, String email, String rawPassword,
                        MembershipRole role) {
                User u = userRepository.save(User.builder()
                                .id(UUID.randomUUID())
                                .fullName(fullName)
                                .email(email)
                                .passwordHash(passwordEncoder.encode(rawPassword))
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

        private MockHttpSession login(String email, String password) throws Exception {
                MvcResult res = mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
                                .andExpect(status().isOk())
                                .andReturn();
                return (MockHttpSession) res.getRequest().getSession();
        }

        @Test
        @DisplayName("Locked API endpoints return 401 when unauthenticated")
        void testUnauthenticatedApiEndpointsReturn401() throws Exception {
                mockMvc.perform(get("/api/workspace/data")).andExpect(status().isUnauthorized());
                mockMvc.perform(get("/api/settings/data")).andExpect(status().isUnauthorized());
                mockMvc.perform(get("/api/calendar/data")).andExpect(status().isUnauthorized());
                mockMvc.perform(get("/api/tasks/options")).andExpect(status().isUnauthorized());
                mockMvc.perform(get("/api/search").param("q", "brick")).andExpect(status().isUnauthorized());
                mockMvc.perform(get("/api/inbox")).andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Invitation accept preserves existing cross-org password and blocks member token read")
        void testCrossOrgInvitationPasswordPreservationAndMemberRestriction() throws Exception {
                MvcResult invRes = mockMvc.perform(post("/api/employees/invitations")
                                .session(ownerAlphaSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "email": "existing@beta.app",
                                                  "firstName": "Beta",
                                                  "lastName": "Existing",
                                                  "jobTitle": "Partner Architect",
                                                  "orgRole": "MEMBER"
                                                }
                                                """))
                                .andExpect(status().isCreated())
                                .andReturn();
                String token = JsonPath.read(invRes.getResponse().getContentAsString(), "$.token");

                mockMvc.perform(get("/api/employees/invitations").session(memberAlphaSession))
                                .andExpect(status().isForbidden());

                // Wrong password for existing account must reject 401 without overwriting
                // password hash
                mockMvc.perform(post("/api/employees/invitations/accept")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "token": "%s",
                                                  "firstName": "Beta",
                                                  "lastName": "Existing",
                                                  "password": "AttackerOverridePassword99!",
                                                  "confirmPassword": "AttackerOverridePassword99!",
                                                  "termsAccepted": true
                                                }
                                                """.formatted(token)))
                                .andExpect(status().isUnauthorized());

                User afterRejectedAttempt = userRepository.findById(existingUserBeta.getId()).orElseThrow();
                assertThat(passwordEncoder.matches("ExistingPass123!", afterRejectedAttempt.getPasswordHash()))
                                .isTrue();
                assertThat(passwordEncoder.matches("AttackerOverridePassword99!",
                                afterRejectedAttempt.getPasswordHash())).isFalse();

                // Correct existing password accepts into new org while preserving original
                // password hash
                mockMvc.perform(post("/api/employees/invitations/accept")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "token": "%s",
                                                  "firstName": "Beta",
                                                  "lastName": "Existing",
                                                  "password": "ExistingPass123!",
                                                  "confirmPassword": "ExistingPass123!",
                                                  "termsAccepted": true
                                                }
                                                """.formatted(token)))
                                .andExpect(status().isCreated());

                User reloaded = userRepository.findById(existingUserBeta.getId()).orElseThrow();
                assertThat(passwordEncoder.matches("ExistingPass123!", reloaded.getPasswordHash())).isTrue();
        }

        @Test
        @DisplayName("DailyUpdateService rejects .svg upload and excludes DRAFT updates from team list")
        void testDailyUpdateSvgRejectionAndDraftExclusion() throws Exception {
                MockMultipartFile svgFile = new MockMultipartFile(
                                "file", "avatar.svg", "image/svg+xml",
                                "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>"
                                                .getBytes(StandardCharsets.UTF_8));

                mockMvc.perform(multipart("/api/daily-updates/upload-image")
                                .file(svgFile)
                                .session(memberAlphaSession))
                                .andExpect(status().isBadRequest());

                mockMvc.perform(post("/api/daily-updates")
                                .session(memberAlphaSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "workCompleted": "Private unfinished draft work",
                                                  "workPlanned": "More planning",
                                                  "blockers": "",
                                                  "status": "DRAFT",
                                                  "moodTag": "ON_TRACK"
                                                }
                                                """))
                                .andExpect(status().isCreated());

                mockMvc.perform(get("/api/daily-updates")
                                .param("date", LocalDate.now().toString())
                                .session(ownerAlphaSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$[?(@.workCompleted == 'Private unfinished draft work')]",
                                                hasSize(0)));
        }

        @Test
        @DisplayName("PersonalInboxService blocks SUBMITTED -> IN_PROGRESS and REJECTED transitions")
        void testPersonalRequestSubmittedTransitionGuard() throws Exception {
                MvcResult created = mockMvc.perform(post("/api/inbox/personal/requests")
                                .session(ownerAlphaSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "recipientIds": ["%s"],
                                                  "subject": "Security Audit Review",
                                                  "messageBody": "Please review audit checklist.",
                                                  "priority": "HIGH"
                                                }
                                                """.formatted(memberAlpha.getId())))
                                .andExpect(status().isCreated())
                                .andReturn();

                String requestId = JsonPath.read(created.getResponse().getContentAsString(), "$.requests[0].id");

                mockMvc.perform(patch("/api/inbox/personal/requests/" + requestId)
                                .session(memberAlphaSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"SUBMITTED\",\"comment\":\"Done\"}"))
                                .andExpect(status().isOk());

                mockMvc.perform(patch("/api/inbox/personal/requests/" + requestId)
                                .session(memberAlphaSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"IN_PROGRESS\",\"comment\":\"Reopening submitted\"}"))
                                .andExpect(status().isConflict());

                mockMvc.perform(patch("/api/inbox/personal/requests/" + requestId)
                                .session(memberAlphaSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"REJECTED\",\"comment\":\"Rejecting submitted\"}"))
                                .andExpect(status().isConflict());
        }

        @Test
        @DisplayName("CalendarEventMapper wraps overnight events and webhook requires valid channel token")
        void testCalendarOvernightMappingAndWebhookValidation() throws Exception {
                CalendarEvent overnight = CalendarEvent.builder()
                                .id(UUID.randomUUID())
                                .organization(orgAlpha)
                                .title("Late Deploy Window")
                                .eventDate(LocalDate.of(2026, 12, 4))
                                .startTime("23:00")
                                .endTime("01:00")
                                .startMinutes(1380)
                                .endMinutes(60)
                                .category("meeting")
                                .build();

                GoogleEventPayload mapped = calendarEventMapper.mapCalendarEvent(
                                overnight, SyncEntityType.MEETING, "UTC", false);
                assertThat(mapped).isNotNull();
                assertThat(OffsetDateTime.parse(mapped.endDateTime()))
                                .isAfter(OffsetDateTime.parse(mapped.startDateTime()));
                assertThat(mapped.endDateTime()).startsWith("2026-12-05T01:00");

                mockMvc.perform(post("/api/calendar/google/webhook")
                                .header("X-Goog-Channel-ID", "unknown-channel")
                                .header("X-Goog-Resource-State", "exists"))
                                .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Updated frontend pages and patched assets serve cleanly without removed legacy duplicates")
        void testPatchedStaticAssetsAndRoutes() throws Exception {
                String[] okPaths = {
                                "/pages/projects/project-tabs/project-daily-updates/create.html",
                                "/pages/discovery/discovery.html",
                                "/pages/activity/activity.html",
                                "/pages/settings/settings.html",
                                "/pages/inbox/deadlines/deadlines.html",
                                "/pages/calendar/calendar-page/calendar.html",
                                "/pages/projects/projects.html",
                                "/pages/workspace/departments/departments-page/departments.html",
                                "/pages/workspace/employees/employees.html",
                                "/shared/js/api.js",
                                "/fragments/fonts/fonts.css",
                                "/fragments/navbar/navbar.html"
                };
                for (String p : okPaths) {
                        mockMvc.perform(get(p)).andExpect(status().isOk());
                }

                mockMvc.perform(get("/pages/workspace/employees.html"))
                                .andExpect(status().isNotFound());

                MvcResult activityHtml = mockMvc.perform(get("/pages/activity/activity.html"))
                                .andExpect(status().isOk())
                                .andReturn();
                assertThat(activityHtml.getResponse().getContentAsString()).doesNotContain("/shared/api.js");
                assertThat(activityHtml.getResponse().getContentAsString()).contains("/shared/js/api.js");

                MvcResult fontsCss = mockMvc.perform(get("/fragments/fonts/fonts.css"))
                                .andExpect(status().isOk())
                                .andReturn();
                assertThat(fontsCss.getResponse().getContentAsString())
                                .doesNotContain("url('/fragments/fonts/SportBreak-ExtraBold");

                MvcResult settingsJs = mockMvc.perform(get("/pages/settings/settings.js"))
                                .andExpect(status().isOk())
                                .andReturn();
                assertThat(settingsJs.getResponse().getContentAsString()).contains("'notifications'");
        }
}
