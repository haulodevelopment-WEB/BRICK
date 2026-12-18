package com.brick.inbox;

import com.brick.inbox.entity.PersonalMessageRequest;
import com.brick.inbox.repository.PersonalMessageRequestRepository;
import com.brick.inbox.service.PersonalRequestScheduler;
import com.brick.organization.entity.*;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectMember;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectMemberRepository;
import com.brick.project.repository.ProjectRepository;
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
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
public class PersonalInboxIntegrationTest {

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
        private ProjectMemberRepository projectMemberRepository;
        @Autowired
        private PersonalMessageRequestRepository requestRepository;
        @Autowired
        private PersonalRequestScheduler personalRequestScheduler;

        private MockMvc mockMvc;
        private Organization org;
        private Organization otherOrg;
        private User senderUser;
        private User recipientUser;
        private User bystanderUser;
        private User outsiderUser;
        private MockHttpSession senderSession;
        private MockHttpSession recipientSession;
        private MockHttpSession bystanderSession;

        @BeforeEach
        void setUp() throws Exception {
                mockMvc = MockMvcBuilders.webAppContextSetup(context)
                                .apply(SecurityMockMvcConfigurers.springSecurity())
                                .defaultRequest(get("/").with(csrf()))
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
                                .name("Personal Studio")
                                .status(OrganizationStatus.ACTIVE)
                                .build());

                otherOrg = organizationRepository.save(Organization.builder()
                                .id(UUID.randomUUID())
                                .name("External Studio")
                                .status(OrganizationStatus.ACTIVE)
                                .build());

                senderUser = createUserAndMember(org, "Alex Johnson", "alex@studio.app", MembershipRole.MANAGER);
                recipientUser = createUserAndMember(org, "Sarah Williams", "sarah@studio.app", MembershipRole.MEMBER);
                bystanderUser = createUserAndMember(org, "David Thomas", "david@studio.app", MembershipRole.MEMBER);
                outsiderUser = createUserAndMember(otherOrg, "External User", "outsider@external.app",
                                MembershipRole.MEMBER);

                senderSession = login(senderUser.getEmail(), org.getId());
                recipientSession = login(recipientUser.getEmail(), org.getId());
                bystanderSession = login(bystanderUser.getEmail(), org.getId());
        }

        private User createUserAndMember(Organization targetOrg, String name, String email, MembershipRole role) {
                User u = userRepository.save(User.builder()
                                .id(UUID.randomUUID())
                                .fullName(name)
                                .email(email)
                                .passwordHash(passwordEncoder.encode("Password123!"))
                                .status(UserStatus.ACTIVE)
                                .build());
                membershipRepository.save(OrganizationMembership.builder()
                                .id(UUID.randomUUID())
                                .organization(targetOrg)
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
        @DisplayName("Security: Unauthenticated access returns 401 and cross-org / non-participant access is rejected")
        void testPersonalSecurityAndTenantIsolation() throws Exception {
                mockMvc.perform(get("/api/inbox/personal"))
                                .andExpect(status().isUnauthorized());

                // Cross-org recipient blocked
                mockMvc.perform(post("/api/inbox/personal")
                                .session(senderSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "recipientIds": ["%s"],
                                                  "messageType": "MESSAGE",
                                                  "subject": "External Ping",
                                                  "messageBody": "Should fail across orgs"
                                                }
                                                """.formatted(outsiderUser.getId())))
                                .andExpect(status().isBadRequest());

                // Create valid conversation between Alex and Sarah
                MvcResult created = mockMvc.perform(post("/api/inbox/personal")
                                .session(senderSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "recipientIds": ["%s"],
                                                  "messageType": "MESSAGE",
                                                  "subject": "Confidential Handoff",
                                                  "messageBody": "Please review internally."
                                                }
                                                """.formatted(recipientUser.getId())))
                                .andExpect(status().isCreated())
                                .andReturn();

                String convId = JsonPath.read(created.getResponse().getContentAsString(), "$.conversation.id");

                // Bystander in same org cannot read or reply
                mockMvc.perform(get("/api/inbox/personal/" + convId).session(bystanderSession))
                                .andExpect(status().isNotFound());
                mockMvc.perform(post("/api/inbox/personal/" + convId + "/messages")
                                .session(bystanderSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"messageBody\":\"Intruding\"}"))
                                .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Direct Message, Reply, Independent Read/Archive, Reactivation & Attachments")
        void testDirectMessageReplyArchiveAndAttachments() throws Exception {
                // 1. Alex sends direct message to Sarah
                MvcResult createRes = mockMvc.perform(post("/api/inbox/personal")
                                .session(senderSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "recipientIds": ["%s"],
                                                  "messageType": "MESSAGE",
                                                  "subject": "Q4 Design Signoff",
                                                  "messageBody": "Hi Sarah, can you check the Figma deck?",
                                                  "priority": "HIGH"
                                                }
                                                """.formatted(recipientUser.getId())))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.conversation.subject", is("Q4 Design Signoff")))
                                .andExpect(jsonPath("$.messages", hasSize(1)))
                                .andReturn();

                String convId = JsonPath.read(createRes.getResponse().getContentAsString(), "$.conversation.id");
                String msgId = JsonPath.read(createRes.getResponse().getContentAsString(), "$.messages[0].id");

                // 2. Upload real attachment to that message
                MockMultipartFile file = new MockMultipartFile(
                                "files", "design-spec.txt", "text/plain",
                                "Final design checklist v2".getBytes(StandardCharsets.UTF_8));
                MvcResult attachRes = mockMvc.perform(multipart("/api/inbox/personal/" + convId + "/attachments")
                                .file(file)
                                .param("messageId", msgId)
                                .session(senderSession))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$[0].fileName", is("design-spec.txt")))
                                .andReturn();
                String attachId = JsonPath.read(attachRes.getResponse().getContentAsString(), "$[0].id");

                // Sarah can download attachment; David (bystander) cannot
                mockMvc.perform(get("/api/inbox/personal/attachments/" + attachId + "/download")
                                .session(recipientSession))
                                .andExpect(status().isOk())
                                .andExpect(content().string(containsString("Final design checklist v2")));
                mockMvc.perform(get("/api/inbox/personal/attachments/" + attachId + "/download")
                                .session(bystanderSession))
                                .andExpect(status().isForbidden());

                // 3. Direct message appears in Sarah's Personal (ALL + UNREAD) & Inbox ALL, NOT
                // Needs Action, NOT Updates
                mockMvc.perform(get("/api/inbox/personal?filter=ALL").session(recipientSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.conversations", hasSize(1)))
                                .andExpect(jsonPath("$.conversations[0].unread", is(true)))
                                .andExpect(jsonPath("$.conversations[0].hasAttachments", is(true)))
                                .andExpect(jsonPath("$.counts.all", is(1)))
                                .andExpect(jsonPath("$.counts.unread", is(1)));

                mockMvc.perform(get("/api/inbox?tab=ALL").session(recipientSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.counts.personal", is(1)))
                                .andExpect(jsonPath("$.counts.needsAction", is(0)))
                                .andExpect(jsonPath("$.counts.updates", is(0)))
                                .andExpect(jsonPath("$.items", hasSize(1)));

                // Appears in Alex's SENT filter
                mockMvc.perform(get("/api/inbox/personal?filter=SENT").session(senderSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.conversations", hasSize(1)));

                // 4. Sarah marks read -> marks unread -> archives independently
                mockMvc.perform(patch("/api/inbox/personal/" + convId + "/read").session(recipientSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.unread", is(false)));

                mockMvc.perform(patch("/api/inbox/personal/" + convId + "/unread").session(recipientSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.unread", is(true)));

                mockMvc.perform(patch("/api/inbox/personal/" + convId + "/archive").session(recipientSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.archived", is(true)));

                // Hidden from Sarah's active Personal, still visible in Alex's SENT
                mockMvc.perform(get("/api/inbox/personal?filter=ALL").session(recipientSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.conversations", hasSize(0)));
                mockMvc.perform(get("/api/inbox/personal?filter=ARCHIVED").session(recipientSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.conversations", hasSize(1)));
                mockMvc.perform(get("/api/inbox/personal?filter=SENT").session(senderSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.conversations", hasSize(1)));

                // 5. Alex sends a reply -> reactivates conversation for Sarah & marks unread
                mockMvc.perform(post("/api/inbox/personal/" + convId + "/messages")
                                .session(senderSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"messageBody\":\"Following up before EOD!\"}"))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.messageBody", is("Following up before EOD!")));

                mockMvc.perform(get("/api/inbox/personal?filter=ALL").session(recipientSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.conversations", hasSize(1)))
                                .andExpect(jsonPath("$.conversations[0].unread", is(true)))
                                .andExpect(jsonPath("$.conversations[0].archived", is(false)));
        }

        @Test
        @DisplayName("Personal Request Workflow: Personal + Needs Action -> Accept -> Submit -> Changes -> Complete & Overdue")
        void testPersonalRequestWorkflowAndNeedsActionIntegration() throws Exception {
                Project proj = projectRepository.save(Project.builder()
                                .id(UUID.randomUUID())
                                .organization(org)
                                .name("Website Redesign")
                                .owner(senderUser)
                                .status(ProjectStatus.ACTIVE)
                                .build());
                projectMemberRepository.save(ProjectMember.builder()
                                .id(UUID.randomUUID())
                                .organization(org)
                                .project(proj)
                                .user(recipientUser)
                                .role("CONTRIBUTOR")
                                .build());

                Instant due = Instant.now().plus(2, ChronoUnit.DAYS);
                MvcResult createReq = mockMvc.perform(post("/api/inbox/personal/requests")
                                .session(senderSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "recipientIds": ["%s"],
                                                  "subject": "Submit updated project spec",
                                                  "messageBody": "Please submit the updated architecture PDF before Friday.",
                                                  "priority": "URGENT",
                                                  "dueAt": "%s",
                                                  "requiresDueDate": true,
                                                  "relatedEntityType": "PROJECT",
                                                  "relatedEntityId": "%s"
                                                }
                                                """
                                                .formatted(recipientUser.getId(), due.toString(), proj.getId())))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.requests", hasSize(1)))
                                .andExpect(jsonPath("$.requests[0].status", is("PENDING")))
                                .andExpect(jsonPath("$.conversation.relatedEntityTitle", is("Website Redesign")))
                                .andReturn();

                String requestId = JsonPath.read(createReq.getResponse().getContentAsString(), "$.requests[0].id");
                String convId = JsonPath.read(createReq.getResponse().getContentAsString(), "$.conversation.id");

                // Appears in BOTH Personal (REQUESTS) and Inbox Needs Action
                mockMvc.perform(get("/api/inbox/personal?filter=REQUESTS").session(recipientSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.conversations", hasSize(1)))
                                .andExpect(jsonPath("$.conversations[0].hasRequest", is(true)))
                                .andExpect(jsonPath("$.conversations[0].requestStatus", is("PENDING")));

                mockMvc.perform(get("/api/inbox?tab=NEEDS_ACTION").session(recipientSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.counts.needsAction", is(1)))
                                .andExpect(jsonPath("$.counts.personal", is(1)));

                // Recipient accepts and submits
                mockMvc.perform(patch("/api/inbox/personal/requests/" + requestId)
                                .session(recipientSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"ACCEPTED\",\"comment\":\"On it\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status", is("ACCEPTED")));

                mockMvc.perform(patch("/api/inbox/personal/requests/" + requestId)
                                .session(recipientSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"SUBMITTED\",\"comment\":\"Uploaded v1\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status", is("SUBMITTED")));

                // Once submitted, leaves recipient's Needs Action queue
                mockMvc.perform(get("/api/inbox?tab=NEEDS_ACTION").session(recipientSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.counts.needsAction", is(0)));

                // Sender requests changes -> re-enters Needs Action
                mockMvc.perform(patch("/api/inbox/personal/requests/" + requestId)
                                .session(senderSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"CHANGES_REQUESTED\",\"comment\":\"Please add security diagram\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status", is("CHANGES_REQUESTED")));

                mockMvc.perform(get("/api/inbox?tab=NEEDS_ACTION").session(recipientSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.counts.needsAction", is(1)));

                // Recipient submits again and sender confirms completion
                mockMvc.perform(patch("/api/inbox/personal/requests/" + requestId)
                                .session(recipientSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"SUBMITTED\",\"comment\":\"Added security diagram\"}"))
                                .andExpect(status().isOk());

                mockMvc.perform(patch("/api/inbox/personal/requests/" + requestId)
                                .session(senderSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"COMPLETED\",\"comment\":\"Looks great!\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status", is("COMPLETED")));

                // Terminal state rejects duplicate completion with 409 Conflict
                mockMvc.perform(patch("/api/inbox/personal/requests/" + requestId)
                                .session(senderSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"COMPLETED\"}"))
                                .andExpect(status().isConflict());

                // Remains in Personal history, disappears from Needs Action, appears in Updates
                mockMvc.perform(get("/api/inbox/personal/" + convId).session(recipientSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.requests[0].status", is("COMPLETED")))
                                .andExpect(jsonPath("$.requests[0].history", hasSize(6)));

                mockMvc.perform(get("/api/inbox?tab=NEEDS_ACTION").session(recipientSession))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.counts.needsAction", is(0)))
                                .andExpect(jsonPath("$.counts.updates", greaterThanOrEqualTo(1)));

                // Overdue scheduler test on a separate past-due request
                MvcResult overdueReqRes = mockMvc.perform(post("/api/inbox/personal/requests")
                                .session(senderSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "recipientIds": ["%s"],
                                                  "subject": "Past due compliance signoff",
                                                  "messageBody": "Need audit log check",
                                                  "priority": "HIGH",
                                                  "dueAt": "%s"
                                                }
                                                """.formatted(recipientUser.getId(),
                                                Instant.now().minus(1, ChronoUnit.HOURS).toString())))
                                .andExpect(status().isCreated())
                                .andReturn();
                UUID overdueId = UUID.fromString(
                                JsonPath.read(overdueReqRes.getResponse().getContentAsString(), "$.requests[0].id"));
                int marked = personalRequestScheduler.markOverdueRequests();
                assertEquals(1, marked);
                PersonalMessageRequest reloaded = requestRepository.findById(overdueId).orElseThrow();
                assertEquals("OVERDUE", reloaded.getStatus());
        }
}
