package com.brick.profile;

import com.brick.employee.entity.Employee;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.*;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.user.entity.User;
import com.brick.user.entity.UserProfile;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserProfileRepository;
import com.brick.user.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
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

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
public class ProfileSharingIntegrationTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private OrganizationRepository organizationRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private UserProfileRepository userProfileRepository;
    @Autowired
    private OrganizationMembershipRepository membershipRepository;
    @Autowired
    private EmployeeRepository employeeRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;
    private Organization org;
    private User johnUser;
    private MockHttpSession johnSession;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .defaultRequest(get("/").with(csrf()))
                .build();

        cleanDatabase();

        org = organizationRepository.save(Organization.builder()
                .id(UUID.randomUUID())
                .name("Brick Sharing HQ")
                .status(OrganizationStatus.ACTIVE)
                .build());

        johnUser = userRepository.save(User.builder()
                .id(UUID.randomUUID())
                .email("john.share@brick.test")
                .passwordHash(passwordEncoder.encode("Password123!"))
                .fullName("John Carter")
                .status(UserStatus.ACTIVE)
                .build());

        userProfileRepository.save(UserProfile.builder()
                .user(johnUser)
                .jobTitle("Head of Engineering")
                .phoneNumber("+91 98450 10003")
                .bio("Head of Engineering overseeing backend architecture, platform resilience, and delivery velocity.")
                .build());

        membershipRepository.save(OrganizationMembership.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .user(johnUser)
                .role(MembershipRole.OWNER)
                .status(MembershipStatus.ACTIVE)
                .build());

        employeeRepository.save(Employee.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .user(johnUser)
                .employeeIdNumber("EMP-101")
                .fullName("John Carter")
                .initials(OrganizationAccessService.computeInitials("John Carter"))
                .email("john.share@brick.test")
                .jobTitle("Head of Engineering")
                .departmentName("Engineering")
                .companyName(org.getName())
                .roleTitle("Owner")
                .employmentType("Full-time")
                .workLocation("Bengaluru / Remote")
                .joiningDate(LocalDate.of(2026, 12, 9))
                .status("ACTIVE")
                .build());

        johnSession = login("john.share@brick.test");
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    @Test
    @DisplayName("Generates independent preview, valid Detailed Profile PDF, and Digital Card PNG/PDF")
    void shouldGenerateDocumentPdfAndCardAssets() throws Exception {
        // Preview separates document vs card field selections cleanly
        mockMvc.perform(post("/api/profile/me/share-preview")
                        .session(johnSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "documentFields": ["IDENTITY", "JOB_TITLE", "SUMMARY", "EMAIL", "PHONE"],
                                  "cardFields": ["IDENTITY", "JOB_TITLE", "ORGANIZATION", "QR_CODE"]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.documentPreview.phoneNumber", is("+91 98450 10003")))
                .andExpect(jsonPath("$.data.cardPreview.phoneNumber").value(nullValue()))
                .andExpect(jsonPath("$.data.cardPreview.accessRoleName").value(nullValue()));

        // Generate Detailed Document PDF
        MvcResult docRes = mockMvc.perform(post("/api/profile/me/share-document")
                        .session(johnSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "documentTitle": "John Carter Executive Profile",
                                  "theme": "EXECUTIVE_LIGHT",
                                  "pageFormat": "A4",
                                  "selectedFields": ["IDENTITY", "JOB_TITLE", "SUMMARY", "EMAIL", "WORK_SUMMARY"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.fileSizeBytes", greaterThan(200)))
                .andReturn();

        String docDownloadUrl = JsonPath.read(docRes.getResponse().getContentAsString(), "$.data.downloadUrl");
        MvcResult pdfDl = mockMvc.perform(get(docDownloadUrl).session(johnSession))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andReturn();
        String pdfHeader = new String(pdfDl.getResponse().getContentAsByteArray(), 0, 8, StandardCharsets.US_ASCII);
        assertThat(pdfHeader).startsWith("%PDF-1.4");

        // Generate Digital Card PNG + PDF + QR
        MvcResult cardRes = mockMvc.perform(post("/api/profile/me/share-card")
                        .session(johnSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "designTemplate": "BRICK_LIME",
                                  "selectedFields": ["IDENTITY", "JOB_TITLE", "ORGANIZATION", "EMAIL", "QR_CODE"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.qrSvg", containsString("<svg")))
                .andReturn();

        String pngUrl = JsonPath.read(cardRes.getResponse().getContentAsString(), "$.data.pngDownloadUrl");
        String cardPdfUrl = JsonPath.read(cardRes.getResponse().getContentAsString(), "$.data.pdfDownloadUrl");

        byte[] pngBytes = mockMvc.perform(get(pngUrl).session(johnSession))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(pngBytes[0]).isEqualTo((byte) 0x89);
        assertThat(pngBytes[1]).isEqualTo((byte) 'P');
        assertThat(pngBytes[2]).isEqualTo((byte) 'N');
        assertThat(pngBytes[3]).isEqualTo((byte) 'G');

        byte[] cardPdfBytes = mockMvc.perform(get(cardPdfUrl).session(johnSession))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(cardPdfBytes, 0, 8, StandardCharsets.US_ASCII)).startsWith("%PDF-1.4");
    }

    @Test
    @DisplayName("Creates secure snapshot link with password & recipient checks, public viewer, revoke & email sharing")
    void shouldManageSecureShareLinksPreferencesAndEmail() throws Exception {
        // Save share preferences
        mockMvc.perform(put("/api/profile/me/share-preferences")
                        .session(johnSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "defaultDocFields": ["IDENTITY", "JOB_TITLE", "SUMMARY"],
                                  "defaultCardFields": ["IDENTITY", "JOB_TITLE", "QR_CODE"],
                                  "defaultDocTheme": "SLATE_DARK",
                                  "defaultCardTheme": "MIDNIGHT_SLATE",
                                  "defaultPageFormat": "A4",
                                  "defaultAllowDownload": true,
                                  "defaultProfileMode": "SNAPSHOT"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.defaultDocTheme", is("SLATE_DARK")));

        // Create protected link for specific recipient with password
        MvcResult bundleRes = mockMvc.perform(post("/api/profile/me/share")
                        .session(johnSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "includeDocument": true,
                                  "includeCard": true,
                                  "accessType": "SPECIFIC_RECIPIENTS",
                                  "recipientEmails": ["partner@client.io"],
                                  "expiryPreset": "7_DAYS",
                                  "password": "SecretShare#26",
                                  "allowDownload": true,
                                  "profileMode": "SNAPSHOT"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.shareLink.passwordProtected", is(true)))
                .andReturn();

        String linkId = JsonPath.read(bundleRes.getResponse().getContentAsString(), "$.data.shareLink.id");
        String shareUrl = JsonPath.read(bundleRes.getResponse().getContentAsString(), "$.data.shareLink.shareUrl");
        String token = shareUrl.substring(shareUrl.lastIndexOf('/') + 1);

        // Unauthenticated GET requires password verification first
        mockMvc.perform(get("/api/shared/profile/" + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status", is("PASSWORD_REQUIRED")));

        // Verify with password + authorized recipient email grants public view
        mockMvc.perform(post("/api/shared/profile/" + token + "/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "password": "SecretShare#26",
                                  "recipientEmail": "partner@client.io"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status", is("ACTIVE")))
                .andExpect(jsonPath("$.data.documentProfile.fullName", is("John Carter")));

        // GET download with password in query param is rejected (AUDIT-006: no secrets in URL)
        mockMvc.perform(get("/api/shared/profile/" + token + "/download")
                        .param("type", "document")
                        .param("format", "pdf")
                        .param("password", "SecretShare#26")
                        .param("email", "partner@client.io"))
                .andExpect(status().isForbidden());

        // POST download WITHOUT CSRF token is rejected (403) — proving CSRF remains active
        MockMvc rawMockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        rawMockMvc.perform(post("/api/shared/profile/" + token + "/download")
                        .param("type", "document")
                        .param("format", "pdf")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"SecretShare#26\",\"recipientEmail\":\"partner@client.io\"}"))
                .andExpect(status().isForbidden());

        // POST download succeeds with verified credentials in request body and CSRF token
        mockMvc.perform(post("/api/shared/profile/" + token + "/download")
                        .param("type", "document")
                        .param("format", "pdf")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "password": "SecretShare#26",
                                  "recipientEmail": "partner@client.io"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"));

        // Email sharing workflow records link & history
        mockMvc.perform(post("/api/profile/me/share-email")
                        .session(johnSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "recipientEmail": "board@client.io",
                                  "message": "Please review my profile.",
                                  "includeDocument": true,
                                  "includeCard": true
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.sent", is(false)))
                .andExpect(jsonPath("$.data.deliveryStatus", is("NOT_CONFIGURED")))
                .andExpect(jsonPath("$.data.recipientEmail", is("board@client.io")));

        // Revoke first link -> becomes REVOKED immediately for public recipients
        mockMvc.perform(patch("/api/profile/me/share-links/" + linkId + "/revoke")
                        .session(johnSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status", is("REVOKED")));

        mockMvc.perform(get("/api/shared/profile/" + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status", is("REVOKED")));

        // Revoked and invalid tokens cannot download
        mockMvc.perform(post("/api/shared/profile/" + token + "/download")
                        .param("type", "document")
                        .param("format", "pdf")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"SecretShare#26\",\"recipientEmail\":\"partner@client.io\"}"))
                .andExpect(status().is4xxClientError());

        mockMvc.perform(post("/api/shared/profile/nonexistent-token-000/download")
                        .param("type", "document")
                        .param("format", "pdf")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().is4xxClientError());

        mockMvc.perform(get("/api/profile/me/share-history").session(johnSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(greaterThanOrEqualTo(3))));
    }

    private void cleanDatabase() {
        jdbcTemplate.execute("DELETE FROM profile_share_history");
        jdbcTemplate.execute("DELETE FROM profile_share_recipients");
        jdbcTemplate.execute("DELETE FROM profile_share_links");
        jdbcTemplate.execute("DELETE FROM profile_share_cards");
        jdbcTemplate.execute("DELETE FROM profile_share_documents");
        jdbcTemplate.execute("DELETE FROM profile_share_preferences");
        jdbcTemplate.execute("DELETE FROM employee_privacy_settings");
        jdbcTemplate.execute("DELETE FROM user_permission_overrides");
        jdbcTemplate.execute("DELETE FROM manager_scope_assignments");
        jdbcTemplate.execute("DELETE FROM role_permissions");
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
        jdbcTemplate.execute("DELETE FROM workspace_role_permissions");
        jdbcTemplate.execute("DELETE FROM workspace_security_policies");
        jdbcTemplate.execute("DELETE FROM workspace_integrations");
        jdbcTemplate.execute("DELETE FROM workspace_settings");
        jdbcTemplate.execute("DELETE FROM employee_shared_documents");
        jdbcTemplate.execute("DELETE FROM employee_collaborations");
        jdbcTemplate.execute("DELETE FROM employee_responsibilities");
        jdbcTemplate.execute("DELETE FROM workspace_roles");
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
        jdbcTemplate.execute("UPDATE departments SET head_employee_id = NULL, assistant_department_head_id = NULL, reporting_manager_id = NULL, parent_department_id = NULL");
        jdbcTemplate.execute("UPDATE employees SET reporting_manager_id = NULL, department_id = NULL");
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
        jdbcTemplate.execute("DELETE FROM user_login_events");
        jdbcTemplate.execute("DELETE FROM user_sessions");
        jdbcTemplate.execute("DELETE FROM user_profiles");
        jdbcTemplate.execute("DELETE FROM organization_addresses");
        jdbcTemplate.execute("DELETE FROM email_verifications");
        jdbcTemplate.execute("DELETE FROM users");
        jdbcTemplate.execute("DELETE FROM organizations");
    }

    private MockHttpSession login(String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Password123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }
}
