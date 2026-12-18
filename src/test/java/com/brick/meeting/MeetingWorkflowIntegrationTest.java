package com.brick.meeting;

import com.brick.calendar.entity.CalendarEvent;
import com.brick.calendar.enums.SyncEntityType;
import com.brick.calendar.repository.CalendarEventRepository;
import com.brick.calendar.service.CalendarEventMapper;
import com.brick.calendar.service.GoogleCalendarApiClient.GoogleEventPayload;
import com.brick.department.entity.DepartmentMember;
import com.brick.department.repository.DepartmentMemberRepository;
import com.brick.employee.entity.Department;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.DepartmentRepository;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.inbox.entity.InboxAction;
import com.brick.inbox.entity.InboxItem;
import com.brick.inbox.repository.InboxActionRepository;
import com.brick.inbox.repository.InboxItemRepository;
import com.brick.meeting.repository.*;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.entity.OrganizationStatus;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.team.entity.Team;
import com.brick.team.entity.TeamMember;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.team.repository.TeamRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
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

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
public class MeetingWorkflowIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationMembershipRepository membershipRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private DepartmentMemberRepository departmentMemberRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private TeamMemberRepository teamMemberRepository;
    @Autowired private CalendarEventRepository calendarEventRepository;
    @Autowired private InboxItemRepository inboxItemRepository;
    @Autowired private InboxActionRepository inboxActionRepository;
    @Autowired private MeetingParticipantRepository participantRepository;
    @Autowired private CalendarEventMapper calendarEventMapper;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private Organization org;
    private Organization otherOrg;
    private User organizer;
    private User sarah;
    private User david;
    private User emma;
    private User mentionedOnlyUser;
    private User inactiveUser;
    private User outsider;

    private MockHttpSession organizerSession;
    private MockHttpSession sarahSession;
    private MockHttpSession davidSession;
    private MockHttpSession emmaSession;
    private MockHttpSession mentionedOnlySession;
    private MockHttpSession outsiderSession;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .defaultRequest(get("/").with(csrf()))
                .build();

        cleanDatabase();

        org = organizationRepository.save(Organization.builder()
                .name("Brick Studio " + UUID.randomUUID().toString().substring(0, 6))
                .status(OrganizationStatus.ACTIVE)
                .build());
        otherOrg = organizationRepository.save(Organization.builder()
                .name("External Org " + UUID.randomUUID().toString().substring(0, 6))
                .status(OrganizationStatus.ACTIVE)
                .build());

        organizer = createOrgMember(org, "Alex Organizer", "alex@brick.test", MembershipRole.OWNER, UserStatus.ACTIVE, "ACTIVE");
        sarah = createOrgMember(org, "Sarah Williams", "sarah@brick.test", MembershipRole.MEMBER, UserStatus.ACTIVE, "ACTIVE");
        david = createOrgMember(org, "David Thomas", "david@brick.test", MembershipRole.MEMBER, UserStatus.ACTIVE, "ACTIVE");
        emma = createOrgMember(org, "Emma Brown", "emma@brick.test", MembershipRole.MEMBER, UserStatus.ACTIVE, "ACTIVE");
        mentionedOnlyUser = createOrgMember(org, "Olivia Observer", "olivia@brick.test", MembershipRole.MEMBER, UserStatus.ACTIVE, "ACTIVE");
        inactiveUser = createOrgMember(org, "Suspended Sam", "sam@brick.test", MembershipRole.MEMBER, UserStatus.ACTIVE, "SUSPENDED");
        outsider = createOrgMember(otherOrg, "Outsider Pat", "pat@other.test", MembershipRole.OWNER, UserStatus.ACTIVE, "ACTIVE");

        organizerSession = login(organizer.getEmail(), org.getId());
        sarahSession = login(sarah.getEmail(), org.getId());
        davidSession = login(david.getEmail(), org.getId());
        emmaSession = login(emma.getEmail(), org.getId());
        mentionedOnlySession = login(mentionedOnlyUser.getEmail(), org.getId());
        outsiderSession = login(outsider.getEmail(), otherOrg.getId());
    }

    @org.junit.jupiter.api.AfterEach
    void tearDown() {
        cleanDatabase();
    }

    private void cleanDatabase() {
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
        jdbcTemplate.execute("DELETE FROM inbox_action_history");
        jdbcTemplate.execute("DELETE FROM inbox_items");
        jdbcTemplate.execute("DELETE FROM inbox_actions");
        jdbcTemplate.execute("DELETE FROM calendar_events");
        jdbcTemplate.execute("DELETE FROM activity_events");
        jdbcTemplate.execute("DELETE FROM tasks");
        jdbcTemplate.execute("UPDATE departments SET head_employee_id = NULL, assistant_department_head_id = NULL, reporting_manager_id = NULL, parent_department_id = NULL");
        jdbcTemplate.execute("UPDATE employees SET department_id = NULL");
        jdbcTemplate.execute("DELETE FROM team_members");
        jdbcTemplate.execute("DELETE FROM department_members");
        jdbcTemplate.execute("DELETE FROM teams");
        jdbcTemplate.execute("DELETE FROM departments");
        jdbcTemplate.execute("DELETE FROM employees");
        jdbcTemplate.execute("DELETE FROM organization_memberships");
        jdbcTemplate.execute("DELETE FROM audit_logs");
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
    }

    private User createOrgMember(Organization targetOrg, String fullName, String email, MembershipRole role,
                                 UserStatus userStatus, String empStatus) {
        User user = userRepository.save(User.builder()
                .fullName(fullName)
                .email(email)
                .passwordHash(passwordEncoder.encode("Pass123!"))
                .status(userStatus)
                .build());
        membershipRepository.save(OrganizationMembership.builder()
                .organization(targetOrg)
                .user(user)
                .role(role)
                .status(MembershipStatus.ACTIVE)
                .build());
        employeeRepository.save(Employee.builder()
                .id(UUID.randomUUID())
                .organization(targetOrg)
                .user(user)
                .fullName(fullName)
                .initials(fullName.substring(0, 2).toUpperCase())
                .email(email)
                .jobTitle("Engineer")
                .departmentName("Product")
                .status(empStatus)
                .build());
        return user;
    }

    private MockHttpSession login(String email, UUID orgId) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "Pass123!",
                                "organizationId", orgId.toString()))))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    @Test
    void testMeetingValidationRejectsPastEndBeforeStartNoAttendeesAndInactiveEmployees() throws Exception {
        String tomorrow = LocalDate.now().plusDays(2).toString();
        String yesterday = LocalDate.now().minusDays(2).toString();

        // Past meeting date
        mockMvc.perform(post("/api/meetings").with(csrf()).session(organizerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Past Meeting",
                                "meetingDate", yesterday,
                                "startTime", "10:00",
                                "endTime", "11:00",
                                "timezone", "Asia/Kolkata",
                                "requiredAttendeeIds", List.of(sarah.getId())))))
                .andExpect(status().isBadRequest());

        // End time <= Start time
        mockMvc.perform(post("/api/meetings").with(csrf()).session(organizerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Reversed Time",
                                "meetingDate", tomorrow,
                                "startTime", "14:00",
                                "endTime", "13:00",
                                "timezone", "Asia/Kolkata",
                                "requiredAttendeeIds", List.of(sarah.getId())))))
                .andExpect(status().isBadRequest());

        // Missing required attendees when not personal
        mockMvc.perform(post("/api/meetings").with(csrf()).session(organizerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Empty Invite",
                                "meetingDate", tomorrow,
                                "startTime", "10:00",
                                "endTime", "11:00",
                                "timezone", "Asia/Kolkata",
                                "personal", false))))
                .andExpect(status().isBadRequest());

        // Inactive/suspended employee blocked
        mockMvc.perform(post("/api/meetings").with(csrf()).session(organizerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Suspended Invite",
                                "meetingDate", tomorrow,
                                "startTime", "10:00",
                                "endTime", "11:00",
                                "timezone", "Asia/Kolkata",
                                "requiredAttendeeIds", List.of(inactiveUser.getId())))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testEmployeeMentionSearchExcludesSuspendedAndSeparateMentionFromFormalInvite() throws Exception {
        // Mention search returns active employees matching "Sarah" / all active, excludes suspended Sam
        mockMvc.perform(get("/api/employees/mention-search").param("q", "Sam").session(organizerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(get("/api/employees/mention-search").param("q", "Sarah").session(organizerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fullName", is("Sarah Williams")));

        String nextWeek = LocalDate.now().plusDays(5).toString();
        String createBody = objectMapper.writeValueAsString(Map.of(
                "title", "Dashboard Review",
                "description", "Hi @Olivia Observer and @Sarah Williams please review.",
                "descriptionMentions", List.of(
                        Map.of("userId", mentionedOnlyUser.getId(), "fullName", mentionedOnlyUser.getFullName()),
                        Map.of("userId", sarah.getId(), "fullName", sarah.getFullName())),
                "meetingType", "DESIGN_REVIEW",
                "meetingDate", nextWeek,
                "startTime", "10:00",
                "endTime", "11:00",
                "timezone", "Asia/Kolkata",
                "requiredAttendeeIds", List.of(sarah.getId(), organizer.getId()), // organizer auto-added once
                "optionalAttendeeIds", List.of(emma.getId())
        ));

        MvcResult createRes = mockMvc.perform(post("/api/meetings").with(csrf()).session(organizerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.organizer.userId", is(organizer.getId().toString())))
                .andExpect(jsonPath("$.responseSummary.totalInvited", is(2))) // Sarah + Emma (not Olivia, no dup Organizer)
                .andReturn();

        JsonNode createdJson = objectMapper.readTree(createRes.getResponse().getContentAsString());
        UUID meetingId = UUID.fromString(createdJson.get("id").asText());

        // Olivia (@mentioned only) is NOT a formal participant
        assertThat(participantRepository.findActiveByMeetingIdAndUserId(meetingId, mentionedOnlyUser.getId())).isEmpty();

        // Olivia cannot respond or post formal public comment even though she can view mention context
        mockMvc.perform(get("/api/meetings/" + meetingId).session(mentionedOnlySession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myParticipantRole", nullValue()))
                .andExpect(jsonPath("$.canCommentPublic", is(false)));

        mockMvc.perform(post("/api/meetings/" + meetingId + "/accept").with(csrf()).session(mentionedOnlySession)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());

        // Check Inbox items: Sarah got 1 formal invitation (no duplicate mention notification),
        // Olivia got 1 mention notification in UPDATES
        List<InboxItem> sarahItems = inboxItemRepository.findAllForUser(org.getId(), sarah.getId());
        assertThat(sarahItems).hasSize(1);
        assertThat(sarahItems.get(0).getNotificationType()).isEqualTo("MEETING_INVITATION");
        assertThat(sarahItems.get(0).getInboxSection()).isEqualTo("NEEDS_ACTION");

        List<InboxItem> oliviaItems = inboxItemRepository.findAllForUser(org.getId(), mentionedOnlyUser.getId());
        assertThat(oliviaItems).hasSize(1);
        assertThat(oliviaItems.get(0).getNotificationType()).isEqualTo("MEETING_MENTION");
        assertThat(oliviaItems.get(0).getInboxSection()).isEqualTo("UPDATES");
    }

    @Test
    void testAttendeeAcceptRejectRescheduleAndInboxSyncDoNotCancelMeeting() throws Exception {
        String nextWeek = LocalDate.now().plusDays(6).toString();
        String createBody = objectMapper.writeValueAsString(Map.of(
                "title", "Backend API Sign-off",
                "description", "API design & endpoints review",
                "meetingType", "PLANNING",
                "meetingDate", nextWeek,
                "startTime", "15:00",
                "endTime", "16:00",
                "timezone", "Asia/Kolkata",
                "requiredAttendeeIds", List.of(sarah.getId(), david.getId())
        ));

        MvcResult res = mockMvc.perform(post("/api/meetings").with(csrf()).session(organizerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andReturn();
        UUID meetingId = UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());

        // Sarah accepts via InboxAction (verifying bidirectional Inbox <-> Meeting sync!)
        List<InboxAction> sarahActions = inboxActionRepository.findByOrganizationIdAndRelatedEntityTypeAndRelatedEntityIdAndStatusAndDeletedAtIsNull(
                org.getId(), "MEETING", meetingId, "PENDING");
        InboxAction sarahInviteAction = sarahActions.stream()
                .filter(a -> a.getAssignedToUser().getId().equals(sarah.getId()))
                .findFirst().orElseThrow();

        mockMvc.perform(post("/api/inbox/actions/" + sarahInviteAction.getId() + "/approve").with(csrf()).session(sarahSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"See you there!\"}"))
                .andExpect(status().isOk());

        // David rejects with a reason -> meeting stays SCHEDULED and Sarah stays ACCEPTED
        mockMvc.perform(post("/api/meetings/" + meetingId + "/reject").with(csrf()).session(davidSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Conflict with client call\",\"notifyOrganizer\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseStatus", is("REJECTED")));

        mockMvc.perform(get("/api/meetings/" + meetingId + "/responses").session(organizerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acceptedCount", is(1)))
                .andExpect(jsonPath("$.rejectedCount", is(1)))
                .andExpect(jsonPath("$.pendingCount", is(0)));

        // David proposes reschedule; Organizer confirms -> meeting moves & reconfirmation resets Sarah to PENDING
        String newDay = LocalDate.now().plusDays(8).toString();
        MvcResult rrRes = mockMvc.perform(post("/api/meetings/" + meetingId + "/reschedule-requests").with(csrf()).session(davidSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "proposedDate", newDay,
                                "proposedStartTime", "11:00",
                                "proposedEndTime", "12:00",
                                "proposedTimezone", "Asia/Kolkata",
                                "reason", "Free slot for everyone"))))
                .andExpect(status().isCreated())
                .andReturn();
        String rrId = objectMapper.readTree(rrRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/meetings/" + meetingId + "/reschedule-requests/" + rrId + "/review").with(csrf()).session(organizerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\",\"requireReconfirmation\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meetingDate", is(newDay)))
                .andExpect(jsonPath("$.startTime", is("11:00")))
                .andExpect(jsonPath("$.responseSummary.pendingCount", is(2)));
    }

    @Test
    void testPrivateCommentsStrictIsolationSearchExclusionAttachmentSecurityAndGoogleSync() throws Exception {
        String nextWeek = LocalDate.now().plusDays(4).toString();
        MvcResult createRes = mockMvc.perform(post("/api/meetings").with(csrf()).session(organizerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Architecture Sync",
                                "description", "Public overview",
                                "meetingType", "TEAM_SYNC",
                                "meetingDate", nextWeek,
                                "startTime", "10:00",
                                "endTime", "11:00",
                                "timezone", "Asia/Kolkata",
                                "requiredAttendeeIds", List.of(sarah.getId(), david.getId()),
                                "optionalAttendeeIds", List.of(emma.getId()),
                                "agendaItems", List.of(Map.of("title", "Prepare API docs", "decisionText", "Ship v2"))))))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode created = objectMapper.readTree(createRes.getResponse().getContentAsString());
        UUID meetingId = UUID.fromString(created.get("id").asText());
        String agendaId = created.get("agendaItems").get(0).get("id").asText();

        // 1. Public comment by Sarah is visible to Organizer, David, Emma (NOT outsider org)
        mockMvc.perform(post("/api/meetings/" + meetingId + "/comments").with(csrf()).session(sarahSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "commentType", "PUBLIC",
                                "content", "PublicNoteToken everyone can read"))))
                .andExpect(status().isCreated());

        // 2. Private comment by Sarah addressed ONLY to David (NOT Organizer, NOT Emma!)
        MvcResult privRes = mockMvc.perform(post("/api/meetings/" + meetingId + "/comments").with(csrf()).session(sarahSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "commentType", "PRIVATE",
                                "content", "UltraSecretSalaryNote strictly for David",
                                "recipientUserIds", List.of(david.getId())))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.commentType", is("PRIVATE")))
                .andReturn();
        UUID privCommentId = UUID.fromString(objectMapper.readTree(privRes.getResponse().getContentAsString()).get("id").asText());

        // Attach a private file to that private comment
        MockMultipartFile privFile = new MockMultipartFile("file", "secret-budget.txt", "text/plain", "confidential".getBytes());
        MvcResult attRes = mockMvc.perform(multipart("/api/meetings/" + meetingId + "/attachments")
                        .file(privFile)
                        .param("commentId", privCommentId.toString())
                        .with(csrf())
                        .session(sarahSession))
                .andExpect(status().isCreated())
                .andReturn();
        String attId = objectMapper.readTree(attRes.getResponse().getContentAsString()).get("id").asText();

        // David (selected recipient) CAN see private comment, CAN download attachment, CAN search it, and CAN reply privately
        mockMvc.perform(get("/api/meetings/" + meetingId + "/comments").session(davidSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].content", hasItem("UltraSecretSalaryNote strictly for David")));
        mockMvc.perform(get("/api/meetings/" + meetingId + "/attachments/" + attId + "/download").session(davidSession))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/search").param("q", "UltraSecretSalaryNote").param("category", "MEETINGS").session(davidSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results", hasSize(1)));

        // Even Organizer AND Emma MUST NOT see the private comment, attachment, search result, or reply
        mockMvc.perform(get("/api/meetings/" + meetingId + "/comments").session(organizerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].content", not(hasItem("UltraSecretSalaryNote strictly for David"))))
                .andExpect(jsonPath("$[*].content", hasItem("PublicNoteToken everyone can read")));
        mockMvc.perform(get("/api/meetings/" + meetingId + "/comments").session(emmaSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].content", not(hasItem("UltraSecretSalaryNote strictly for David"))));
        mockMvc.perform(get("/api/meetings/" + meetingId + "/attachments/" + attId + "/download").session(organizerSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/meetings/" + meetingId + "/comments/" + privCommentId + "/replies")
                        .with(csrf()).session(organizerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"commentType\":\"PRIVATE\",\"content\":\"Trying to peek\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/search").param("q", "UltraSecretSalaryNote").param("category", "MEETINGS").session(organizerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results", hasSize(0)));

        // Activity log must never contain private comment content
        mockMvc.perform(get("/api/meetings/" + meetingId + "/activity").session(organizerSession))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("UltraSecretSalaryNote"))));

        // Outsider organization gets 404 Not Found without leaking meeting existence across tenants
        mockMvc.perform(get("/api/meetings/" + meetingId).session(outsiderSession))
                .andExpect(status().isNotFound());

        // Removing David revokes his access to the meeting and its private discussions
        mockMvc.perform(delete("/api/meetings/" + meetingId + "/participants/" + david.getId())
                        .param("reason", "Role changed").with(csrf()).session(organizerSession))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/meetings/" + meetingId + "/comments").session(davidSession))
                .andExpect(status().isForbidden());

        // Agenda item conversion creates a real BRICK Task
        mockMvc.perform(post("/api/meetings/" + meetingId + "/agenda/" + agendaId + "/convert-task")
                        .with(csrf()).session(organizerSession)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.linkedTaskId", notNullValue()))
                .andExpect(jsonPath("$.completed", is(true)));

        // Google Calendar payload contains attendees & NO comments (neither public nor private)
        CalendarEvent linkedCe = calendarEventRepository.findById(UUID.fromString(created.get("calendarEventId").asText())).orElseThrow();
        GoogleEventPayload gPayload = calendarEventMapper.mapCalendarEvent(linkedCe, SyncEntityType.MEETING, "Asia/Kolkata", false);
        assertThat(gPayload.attendees()).isNotEmpty();
        assertThat(gPayload.description()).doesNotContain("UltraSecretSalaryNote");
        assertThat(gPayload.description()).doesNotContain("PublicNoteToken");
    }

    @Test
    void testInviteCompleteTeamAndCompleteDepartmentExpandsActiveMembersOnly() throws Exception {
        Employee orgEmp = employeeRepository.findByOrganizationIdAndUserId(org.getId(), organizer.getId()).orElseThrow();
        Employee sarahEmp = employeeRepository.findByOrganizationIdAndUserId(org.getId(), sarah.getId()).orElseThrow();
        Employee davidEmp = employeeRepository.findByOrganizationIdAndUserId(org.getId(), david.getId()).orElseThrow();
        Employee emmaEmp = employeeRepository.findByOrganizationIdAndUserId(org.getId(), emma.getId()).orElseThrow();
        Employee inactiveEmp = employeeRepository.findByOrganizationIdAndUserId(org.getId(), inactiveUser.getId()).orElseThrow();

        Department engDept = departmentRepository.save(Department.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .departmentCode("ENG")
                .name("Engineering")
                .build());
        departmentMemberRepository.save(DepartmentMember.builder()
                .id(UUID.randomUUID()).organization(org).department(engDept).employee(emmaEmp).membershipStatus("ACTIVE").build());
        departmentMemberRepository.save(DepartmentMember.builder()
                .id(UUID.randomUUID()).organization(org).department(engDept).employee(inactiveEmp).membershipStatus("ACTIVE").build());

        Team coreTeam = teamRepository.save(Team.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .department(engDept)
                .name("Core Platform Team")
                .code("CORE")
                .description("Platform engineers")
                .teamLead(orgEmp)
                .status("ACTIVE")
                .build());
        teamMemberRepository.save(TeamMember.builder()
                .id(UUID.randomUUID()).organization(org).team(coreTeam).employee(sarahEmp).status("ACTIVE").build());
        teamMemberRepository.save(TeamMember.builder()
                .id(UUID.randomUUID()).organization(org).team(coreTeam).employee(davidEmp).status("ACTIVE").build());
        teamMemberRepository.save(TeamMember.builder()
                .id(UUID.randomUUID()).organization(org).team(coreTeam).employee(inactiveEmp).status("ACTIVE").build());

        // Invite options exposes Teams and Departments with active member counts (excluding suspended inactiveEmp)
        mockMvc.perform(get("/api/meetings/invite-options").session(organizerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teams[0].name", is("Core Platform Team")))
                .andExpect(jsonPath("$.teams[0].memberCount", is(3))) // orgEmp + sarahEmp + davidEmp (not inactiveEmp)
                .andExpect(jsonPath("$.departments[0].name", is("Engineering")))
                .andExpect(jsonPath("$.departments[0].memberCount", is(1))); // emmaEmp only

        // Create meeting selecting complete Core Team (Required) + complete Engineering Dept (Optional)
        String nextWeek = LocalDate.now().plusDays(3).toString();
        MvcResult createRes = mockMvc.perform(post("/api/meetings").with(csrf()).session(organizerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "All-Hands Alignment",
                                "meetingType", "TEAM_SYNC",
                                "meetingDate", nextWeek,
                                "startTime", "11:00",
                                "endTime", "12:00",
                                "timezone", "Asia/Kolkata",
                                "requiredTeamIds", List.of(coreTeam.getId()),
                                "optionalDepartmentIds", List.of(engDept.getId())))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.responseSummary.totalInvited", is(3))) // Sarah, David (REQUIRED) + Emma (OPTIONAL)
                .andReturn();

        JsonNode created = objectMapper.readTree(createRes.getResponse().getContentAsString());
        UUID meetingId = UUID.fromString(created.get("id").asText());
        assertThat(participantRepository.findActiveByMeetingIdAndUserId(meetingId, inactiveUser.getId())).isEmpty();
        assertThat(participantRepository.findActiveByMeetingIdAndUserId(meetingId, sarah.getId())).isPresent();
        assertThat(participantRepository.findActiveByMeetingIdAndUserId(meetingId, david.getId())).isPresent();
        assertThat(participantRepository.findActiveByMeetingIdAndUserId(meetingId, emma.getId())).isPresent();

        // Adding another complete department to an existing meeting also works cleanly
        Department opsDept = departmentRepository.save(Department.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .departmentCode("OPS")
                .name("Operations")
                .build());
        Employee oliviaEmp = employeeRepository.findByOrganizationIdAndUserId(org.getId(), mentionedOnlyUser.getId()).orElseThrow();
        departmentMemberRepository.save(DepartmentMember.builder()
                .id(UUID.randomUUID()).organization(org).department(opsDept).employee(oliviaEmp).membershipStatus("ACTIVE").build());

        mockMvc.perform(post("/api/meetings/" + meetingId + "/participants").with(csrf()).session(organizerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "requiredDepartmentIds", List.of(opsDept.getId())))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalInvited", is(4)));
        assertThat(participantRepository.findActiveByMeetingIdAndUserId(meetingId, mentionedOnlyUser.getId())).isPresent();
    }
}
