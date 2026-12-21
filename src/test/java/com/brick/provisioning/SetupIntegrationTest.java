package com.brick.provisioning;

import com.brick.common.validation.PasswordPolicyValidator;
import com.brick.organization.entity.Organization;
import com.brick.organization.repository.OrganizationAddressRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.security.SetupRateLimitFilter;
import com.brick.settings.repository.WorkspaceSettingRepository;
import com.brick.user.entity.User;
import com.brick.user.repository.UserProfileRepository;
import com.brick.user.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
public class SetupIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserProfileRepository userProfileRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private OrganizationAddressRepository organizationAddressRepository;

    @Autowired
    private WorkspaceSettingRepository workspaceSettingRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void cleanUp() {
        jdbcTemplate.execute("DELETE FROM legal_acceptances");
        jdbcTemplate.execute("DELETE FROM user_profiles");
        jdbcTemplate.execute("DELETE FROM user_addresses");
        jdbcTemplate.execute("DELETE FROM user_emergency_contacts");
        jdbcTemplate.execute("DELETE FROM deadline_reminders");
        jdbcTemplate.execute("DELETE FROM inbox_items");
        jdbcTemplate.execute("DELETE FROM notifications");
        jdbcTemplate.execute("DELETE FROM daily_updates");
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
        jdbcTemplate.execute("DELETE FROM activity_events");
        jdbcTemplate.execute("DELETE FROM tasks");
        jdbcTemplate.execute("DELETE FROM project_milestones");
        jdbcTemplate.execute("DELETE FROM project_health_history");
        jdbcTemplate.execute("DELETE FROM project_health_snapshots");
        jdbcTemplate.execute("DELETE FROM project_health_risks");
        jdbcTemplate.execute("DELETE FROM project_members");
        jdbcTemplate.execute("DELETE FROM projects");
        jdbcTemplate.execute("DELETE FROM employee_responsibilities");
        jdbcTemplate.execute("DELETE FROM organization_addresses");
        jdbcTemplate.execute("DELETE FROM user_preferences");
        jdbcTemplate.execute("DELETE FROM user_role_assignments");
        jdbcTemplate.execute("DELETE FROM team_members");
        jdbcTemplate.execute("DELETE FROM department_members");
        jdbcTemplate.execute("DELETE FROM team_lead_assignments");
        jdbcTemplate.execute("DELETE FROM department_head_assignments");
        jdbcTemplate.execute("UPDATE departments SET head_employee_id = NULL, assistant_department_head_id = NULL, reporting_manager_id = NULL, parent_department_id = NULL");
        jdbcTemplate.execute("UPDATE teams SET team_lead_id = NULL, assistant_team_lead_id = NULL");
        jdbcTemplate.execute("UPDATE employees SET reporting_manager_id = NULL, department_id = NULL");
        jdbcTemplate.execute("DELETE FROM employees");
        jdbcTemplate.execute("DELETE FROM activity_events WHERE actor_id IN (SELECT id FROM users WHERE email IN ('siva.personal@gmail.com', 'siva@haulo.com', 'bot@haulo.com', 'v2.personal@gmail.com', 'v2.org@haulo.com', 'race@haulo.com', 'csrf.flow@gmail.com', 'midfail@haulo.com', 'honeypot.v2@haulo.com'))");
        jdbcTemplate.execute("DELETE FROM workspace_settings WHERE organization_id IN (SELECT id FROM organizations WHERE name IN ('Siva''s Workspace', 'HAULO Technologies', 'HAULO Labs', 'Second Personal', 'V2 Personal Workspace', 'V2 HAULO Corp', 'Race Corp', 'CSRF Personal Workspace', 'CSRF Second Org', 'MidFail Corp', 'Honeypot V2 Corp'))");
        jdbcTemplate.execute("DELETE FROM organization_memberships WHERE user_id IN (SELECT id FROM users WHERE email IN ('siva.personal@gmail.com', 'siva@haulo.com', 'bot@haulo.com', 'v2.personal@gmail.com', 'v2.org@haulo.com', 'race@haulo.com', 'csrf.flow@gmail.com', 'midfail@haulo.com', 'honeypot.v2@haulo.com'))");
        jdbcTemplate.execute("DELETE FROM users WHERE email IN ('siva.personal@gmail.com', 'siva@haulo.com', 'bot@haulo.com', 'v2.personal@gmail.com', 'v2.org@haulo.com', 'race@haulo.com', 'csrf.flow@gmail.com', 'midfail@haulo.com', 'honeypot.v2@haulo.com')");
        jdbcTemplate.execute("DELETE FROM organizations WHERE name IN ('Siva''s Workspace', 'HAULO Technologies', 'HAULO Labs', 'Second Personal', 'V2 Personal Workspace', 'V2 HAULO Corp', 'Race Corp', 'CSRF Personal Workspace', 'CSRF Second Org', 'MidFail Corp', 'Honeypot V2 Corp')");
    }

    private void assertExactTenantCounts(UUID orgId, UUID userId) {
        Integer empCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM employees WHERE organization_id = ? AND user_id = ?",
                Integer.class, orgId, userId);
        Integer orgOwnerRoleCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_role_assignments ura JOIN org_roles r ON ura.role_id = r.id WHERE ura.organization_id = ? AND ura.user_id = ? AND r.code = 'ORG_OWNER' AND ura.status = 'ACTIVE'",
                Integer.class, orgId, userId);
        Integer prefCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_preferences WHERE user_id = ?",
                Integer.class, userId);
        Integer memCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM organization_memberships WHERE organization_id = ? AND user_id = ?",
                Integer.class, orgId, userId);
        assertThat(empCount).isEqualTo(1);
        assertThat(orgOwnerRoleCount).isEqualTo(1);
        assertThat(prefCount).isEqualTo(1);
        assertThat(memCount).isEqualTo(1);
    }

    @Test
    @DisplayName("Personal registration creates exactly one user, PERSONAL org, membership, employee, preference, and ORG_OWNER; duplicate email returns 409")
    void testRegisterPersonalAccount() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        String personalJson = """
                {
                  "accountType": "PERSONAL",
                  "fullName": "Siva Surya",
                  "email": "siva.personal@gmail.com",
                  "password": "SuperSecret123!",
                  "confirmPassword": "SuperSecret123!",
                  "timeZone": "Asia/Kolkata",
                  "theme": "dark",
                  "dateFormat": "DD/MM/YYYY",
                  "weekStartDay": "Monday",
                  "defaultView": "week",
                  "workspaceName": "Siva's Workspace",
                  "workspaceIcon": "SS",
                  "workspaceColor": "Purple",
                  "workspaceDescription": "My personal workspace",
                  "termsAccepted": true,
                  "privacyAccepted": true
                }
                """;
        mockMvc.perform(post("/api/setup/register-company")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(personalJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        Organization org = organizationRepository.findByName("Siva's Workspace").orElseThrow();
        assertThat(org.getAccountType()).isEqualTo("PERSONAL");
        assertThat(organizationAddressRepository.findByOrganizationId(org.getId())).isEmpty();

        User user = userRepository.findByEmailIgnoreCase("siva.personal@gmail.com").orElseThrow();
        assertThat(user.isMustChangePassword()).isFalse();
        assertThat(user.isOnboardingProfileRequired()).isFalse();
        assertExactTenantCounts(org.getId(), user.getId());

        assertThat(workspaceSettingRepository.findByOrganizationId(org.getId()))
                .isPresent()
                .hasValueSatisfying(ws -> {
                    assertThat(ws.getWorkspaceName()).isEqualTo("Siva's Workspace");
                    assertThat(ws.getWorkspaceType()).isEqualTo("Personal");
                    assertThat(ws.getWorkspaceVisibility()).isEqualTo("PRIVATE");
                    assertThat(ws.getWorkspaceColor()).isEqualTo("Purple");
                });

        // Case-insensitive duplicate email returns 409
        mockMvc.perform(post("/api/setup/register-company")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(personalJson.replace("siva.personal@gmail.com", "SIVA.PERSONAL@GMAIL.COM")))
                .andExpect(status().isConflict());

        // Second PERSONAL org for the same user must be rejected (400)
        MvcResult loginPersonal = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"siva.personal@gmail.com\",\"password\":\"SuperSecret123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession personalSession = (MockHttpSession) loginPersonal.getRequest().getSession(false);

        String secondPersonalJson = """
                {
                  "accountType": "PERSONAL",
                  "workspaceName": "Second Personal",
                  "workspaceColor": "Blue",
                  "termsAccepted": true,
                  "privacyAccepted": true
                }
                """;
        mockMvc.perform(post("/api/setup/organizations")
                        .with(csrf())
                        .session(personalSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondPersonalJson))
                .andExpect(status().isBadRequest());
        assertThat(organizationRepository.findByName("Second Personal")).isEmpty();

        // PERSONAL tenant rejects org-only actions with 403
        mockMvc.perform(post("/api/employees")
                        .with(csrf())
                        .session(personalSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Blocked Emp\",\"email\":\"blocked@gmail.com\",\"jobTitle\":\"Engineer\",\"password\":\"Secret123!\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/departments")
                        .with(csrf())
                        .session(personalSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Blocked Dept\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/teams")
                        .with(csrf())
                        .session(personalSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Blocked Team\",\"description\":\"Desc\",\"departmentId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/org-roles")
                        .with(csrf())
                        .session(personalSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Custom\",\"description\":\"Desc\",\"accessScope\":\"SELF\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/users/" + user.getId() + "/role")
                        .with(csrf())
                        .session(personalSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/settings/organization/transfer-ownership")
                        .with(csrf())
                        .session(personalSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetUserId\":\"" + UUID.randomUUID() + "\",\"currentPassword\":\"SuperSecret123!\",\"confirmationText\":\"TRANSFER\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/settings/overrides")
                        .with(csrf())
                        .session(personalSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + user.getId() + "\",\"moduleName\":\"Projects\",\"actionName\":\"CREATE\",\"effect\":\"DENY\",\"reason\":\"test\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/departments/" + UUID.randomUUID())
                        .with(csrf())
                        .session(personalSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Blocked Update\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/teams/" + UUID.randomUUID())
                        .with(csrf())
                        .session(personalSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Blocked Update\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/org-roles/" + UUID.randomUUID())
                        .with(csrf())
                        .session(personalSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Blocked Role\",\"description\":\"Desc\",\"accessScope\":\"SELF\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/org-roles/" + UUID.randomUUID() + "/archive")
                        .with(csrf())
                        .session(personalSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/employees/onboarding")
                        .session(personalSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/workspace/organization-directory")
                        .session(personalSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/workspace/organization-hierarchy")
                        .session(personalSession))
                .andExpect(status().isForbidden());

        // Unsupported HTTP method -> 405 JSON; unmatched API route -> 404 JSON
        mockMvc.perform(delete("/api/setup/register")
                        .with(csrf())
                        .session(personalSession))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.success").value(false));
        mockMvc.perform(get("/api/nonexistent-endpoint-check")
                        .session(personalSession))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false));

        // Failure inside transaction rolls back User and all related rows
        Integer usersBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Integer.class);
        Integer orgsBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM organizations", Integer.class);
        Integer memsBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM organization_memberships", Integer.class);
        Integer empsBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM employees", Integer.class);
        Integer rolesBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_role_assignments", Integer.class);
        Integer prefsBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_preferences", Integer.class);
        String rollbackJson = """
                {
                  "accountType": "ORGANIZATION",
                  "organizationName": "",
                  "fullName": "Rollback User",
                  "email": "rollback@haulo.com",
                  "password": "SuperSecret123!",
                  "confirmPassword": "SuperSecret123!",
                  "workspaceName": "Rollback Workspace",
                  "termsAccepted": true,
                  "privacyAccepted": true
                }
                """;
        mockMvc.perform(post("/api/setup/register-company")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(rollbackJson))
                .andExpect(status().isBadRequest());
        assertThat(userRepository.existsByEmailIgnoreCase("rollback@haulo.com")).isFalse();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isEqualTo(usersBefore);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM organizations", Integer.class)).isEqualTo(orgsBefore);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM organization_memberships", Integer.class)).isEqualTo(memsBefore);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM employees", Integer.class)).isEqualTo(empsBefore);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_role_assignments", Integer.class)).isEqualTo(rolesBefore);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_preferences", Integer.class)).isEqualTo(prefsBefore);
    }

    @Test
    @DisplayName("Organization registration works with optional address, blocks honeypot, and logged-in user can create a second org without changing password")
    void testRegisterOrganizationAccountAndCreateSecondOrg() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        // Honeypot filled -> 400 and no user created
        String honeypotJson = """
                {
                  "accountType": "ORGANIZATION",
                  "organizationName": "HAULO Technologies",
                  "organizationEmail": "admin@haulo.com",
                  "organizationType": "Private Limited",
                  "industry": "Information Technology",
                  "organizationSize": "1-10 Employees",
                  "fullName": "Bot User",
                  "email": "bot@haulo.com",
                  "password": "SuperSecret123!",
                  "confirmPassword": "SuperSecret123!",
                  "workspaceName": "Bot Workspace",
                  "honeypot": "spam-value",
                  "termsAccepted": true,
                  "privacyAccepted": true
                }
                """;
        mockMvc.perform(post("/api/setup/register-company")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(honeypotJson))
                .andExpect(status().isBadRequest());
        assertThat(userRepository.existsByEmailIgnoreCase("bot@haulo.com")).isFalse();

        // Missing CSRF token is rejected with 403
        mockMvc.perform(post("/api/setup/register-company")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(honeypotJson))
                .andExpect(status().isForbidden());

        String orgJson = """
                {
                  "accountType": "ORGANIZATION",
                  "organizationName": "HAULO Technologies",
                  "organizationEmail": "admin@haulo.com",
                  "contactNumber": "+91 98765 43210",
                  "organizationType": "Private Limited",
                  "industry": "Information Technology",
                  "organizationSize": "1-10 Employees",
                  "organizationDescription": "Product engineering team",
                  "fullName": "Siva Surya",
                  "email": "siva@haulo.com",
                  "password": "SuperSecret123!",
                  "confirmPassword": "SuperSecret123!",
                  "workspaceName": "HAULO Workspace",
                  "workspaceDescription": "Organization project management",
                  "termsAccepted": true,
                  "privacyAccepted": true
                }
                """;
        mockMvc.perform(post("/api/setup/register-company")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orgJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        Organization org = organizationRepository.findByName("HAULO Technologies").orElseThrow();
        assertThat(org.getAccountType()).isEqualTo("ORGANIZATION");
        assertThat(org.getDescription()).isNull();
        assertThat(organizationAddressRepository.findByOrganizationId(org.getId())).isEmpty();

        User user = userRepository.findByEmailIgnoreCase("siva@haulo.com").orElseThrow();
        String originalHash = user.getPasswordHash();
        String originalFullName = user.getFullName();
        UUID originalProfileId = userProfileRepository.findByUserId(user.getId())
                .map(p -> p.getId())
                .orElse(null);
        assertThat(user.isMustChangePassword()).isFalse();
        assertThat(user.isOnboardingProfileRequired()).isFalse();
        assertExactTenantCounts(org.getId(), user.getId());

        // Case-insensitive duplicate email for ORGANIZATION -> 409
        mockMvc.perform(post("/api/setup/register-company")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orgJson.replace("siva@haulo.com", "SIVA@HAULO.COM")))
                .andExpect(status().isConflict());

        // Sign in and create a second organization
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"siva@haulo.com\",\"password\":\"SuperSecret123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);

        String secondOrgJson = """
                {
                  "accountType": "ORGANIZATION",
                  "organizationName": "HAULO Labs",
                  "organizationEmail": "labs@haulo.com",
                  "organizationType": "Startup",
                  "industry": "Information Technology",
                  "organizationSize": "1-10 Employees",
                  "city": "Bengaluru",
                  "workspaceName": "HAULO Labs Workspace",
                  "termsAccepted": true,
                  "privacyAccepted": true
                }
                """;
        mockMvc.perform(post("/api/setup/organizations")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondOrgJson))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/setup/organizations")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondOrgJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("HAULO Labs"))
                .andExpect(jsonPath("$.data.active").value(true));

        User reloaded = userRepository.findById(user.getId()).orElseThrow();
        assertThat(reloaded.getPasswordHash()).isEqualTo(originalHash);
        assertThat(reloaded.getFullName()).isEqualTo(originalFullName);
        assertThat(userProfileRepository.findByUserId(user.getId()).map(p -> p.getId()).orElse(null))
                .isEqualTo(originalProfileId);

        Organization secondOrg = organizationRepository.findByName("HAULO Labs").orElseThrow();
        assertThat(organizationAddressRepository.findByOrganizationId(secondOrg.getId()))
                .isPresent()
                .hasValueSatisfying(a -> {
                    assertThat(a.getCity()).isEqualTo("Bengaluru");
                    assertThat(a.getCountry()).isNull();
                });

        mockMvc.perform(get("/api/auth/organizations").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(2)));

        // Positive ORGANIZATION checks for onboarding & organization directory
        mockMvc.perform(get("/api/employees/onboarding").session(session))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/workspace/organization-directory").session(session))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/workspace/organization-hierarchy").session(session))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Should publicly serve Terms of Service and Privacy Policy pages and clean route aliases")
    void testPublicLegalPagesAccessibleWithoutAuth() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        mockMvc.perform(get("/terms"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/pages/legal/terms.html"));
        mockMvc.perform(get("/privacy"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/pages/legal/privacy.html"));
    }

    @Test
    @DisplayName("SetupRateLimitFilter returns 429 with Retry-After after exceeding per-IP limit")
    void testSetupRateLimitFilterReturns429() throws Exception {
        SetupRateLimitFilter filter = new SetupRateLimitFilter(new ObjectMapper(), true, 2, 900);
        FilterChain passThrough = (req, res) -> ((MockHttpServletResponse) res).setStatus(200);

        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/setup/register-company");
            req.setRemoteAddr("203.0.113.10");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, passThrough);
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/setup/register-company");
        blockedReq.setRemoteAddr("203.0.113.10");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, passThrough);
        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getHeader("Retry-After")).isNotBlank();
        assertThat(blockedRes.getContentAsString()).contains("\"success\":false");

        // X-Forwarded-For separates clients behind a proxy on /api/setup/register and /api/setup/email-available
        MockHttpServletRequest xffReq1 = new MockHttpServletRequest("POST", "/api/setup/register");
        xffReq1.setRemoteAddr("10.0.0.1");
        xffReq1.addHeader("X-Forwarded-For", "198.51.100.20, 10.0.0.1");
        MockHttpServletResponse xffRes1 = new MockHttpServletResponse();
        filter.doFilter(xffReq1, xffRes1, passThrough);
        assertThat(xffRes1.getStatus()).isEqualTo(200);

        MockHttpServletRequest xffReq2 = new MockHttpServletRequest("GET", "/api/setup/email-available");
        xffReq2.setRemoteAddr("10.0.0.1");
        xffReq2.addHeader("X-Forwarded-For", "198.51.100.21");
        MockHttpServletResponse xffRes2 = new MockHttpServletResponse();
        filter.doFilter(xffReq2, xffRes2, passThrough);
        assertThat(xffRes2.getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("POST /api/setup/register PERSONAL creates session, ignores company/address, and exposes email-available + password-rules")
    void testRegisterV2PersonalAccountAndSession() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        mockMvc.perform(get("/api/setup/password-rules"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.minLength").value(8))
                .andExpect(jsonPath("$.data.maxLength").value(128));

        mockMvc.perform(get("/api/setup/email-available").param("email", "v2.personal@gmail.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.available").value(true));

        String personalPayload = """
                {
                  "accountType": "PERSONAL",
                  "account": {
                    "fullName": "V2 Personal",
                    "email": "v2.personal@gmail.com",
                    "password": "StrongPassword99!",
                    "confirmPassword": "StrongPassword99!",
                    "jobTitle": "Designer"
                  },
                  "workspace": {
                    "name": "V2 Personal Workspace",
                    "timezone": "Asia/Kolkata"
                  },
                  "company": {
                    "name": "Should Be Ignored"
                  },
                  "address": {
                    "street": "Ignored St",
                    "city": "Ignored",
                    "state": "Ignored",
                    "postalCode": "000000"
                  },
                  "acceptTerms": true
                }
                """;
        MvcResult result = mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(personalPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.redirectUrl").value("/pages/dashboard/dashboard.html"))
                .andExpect(jsonPath("$.data.user.accountType").value("PERSONAL"))
                .andExpect(jsonPath("$.data.user.mustChangePassword").value(false))
                .andExpect(jsonPath("$.data.user.mustCompleteProfile").value(false))
                .andReturn();

        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("v2.personal@gmail.com"));

        Organization org = organizationRepository.findByName("V2 Personal Workspace").orElseThrow();
        assertThat(org.getAccountType()).isEqualTo("PERSONAL");
        assertThat(organizationAddressRepository.findByOrganizationId(org.getId())).isEmpty();

        mockMvc.perform(get("/api/setup/email-available").param("email", "V2.PERSONAL@GMAIL.COM"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.available").value(false));
    }

    @Test
    @DisplayName("POST /api/setup/register ORGANIZATION validates per-type fields, maps Jackson/param errors, and handles concurrent duplicate race")
    void testRegisterV2OrganizationAndValidationAndRace() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        // Missing PERSONAL workspace.name and workspace.timezone -> field errors
        String invalidPersonal = """
                {
                  "accountType": "PERSONAL",
                  "account": {
                    "fullName": "Bad Personal",
                    "email": "bad.personal@gmail.com",
                    "password": "StrongPassword99!"
                  },
                  "workspace": {
                    "name": "",
                    "timezone": ""
                  },
                  "acceptTerms": true
                }
                """;
        mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPersonal))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['workspace.name']").exists())
                .andExpect(jsonPath("$.errors['workspace.timezone']").exists());

        // Missing ORGANIZATION company fields -> field errors
        String invalidOrg = """
                {
                  "accountType": "ORGANIZATION",
                  "account": {
                    "fullName": "Bad Org",
                    "email": "bad.org@haulo.com",
                    "password": "StrongPassword99!"
                  },
                  "company": {
                    "name": ""
                  },
                  "acceptTerms": true
                }
                """;
        mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidOrg))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['company.name']").exists());

        // Malformed JSON field type names offending field; missing ?email names parameter
        mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountType\":\"ORGANIZATION\",\"company\":{\"yearEstablished\":\"abc\"}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['company.yearEstablished']").exists());

        mockMvc.perform(get("/api/setup/email-available"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").exists());

        // Valid ORGANIZATION registration without address
        String validOrg = """
                {
                  "accountType": "ORGANIZATION",
                  "account": {
                    "fullName": "V2 Owner",
                    "email": "v2.org@haulo.com",
                    "password": "StrongPassword99!",
                    "jobTitle": "CEO"
                  },
                  "company": {
                    "name": "V2 HAULO Corp",
                    "legalName": "V2 HAULO Pvt Ltd",
                    "industry": "Information Technology",
                    "yearEstablished": 2024,
                    "timezone": "Asia/Kolkata"
                  },
                  "acceptTerms": true
                }
                """;
        mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validOrg))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user.accountType").value("ORGANIZATION"));

        Organization org = organizationRepository.findByName("V2 HAULO Corp").orElseThrow();
        User v2OrgOwner = userRepository.findByEmailIgnoreCase("v2.org@haulo.com").orElseThrow();
        assertExactTenantCounts(org.getId(), v2OrgOwner.getId());
        Integer legalCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM legal_acceptances WHERE organization_id = ? AND user_id = ?",
                Integer.class, org.getId(), v2OrgOwner.getId());
        assertThat(legalCount).isEqualTo(1);
        assertThat(organizationAddressRepository.findByOrganizationId(org.getId())).isEmpty();

        // /api/setup/password-rules matches PasswordPolicyValidator and rejects disallowed passwords
        MvcResult rulesRes = mockMvc.perform(get("/api/setup/password-rules"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode rulesData = new ObjectMapper().readTree(rulesRes.getResponse().getContentAsString()).path("data");
        assertThat(rulesData.path("minLength").asInt()).isEqualTo(PasswordPolicyValidator.MIN_LENGTH);
        assertThat(rulesData.path("maxLength").asInt()).isEqualTo(PasswordPolicyValidator.MAX_LENGTH);
        String disallowedPw = rulesData.path("disallowedPasswords").get(0).asText();
        mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validOrg.replace("StrongPassword99!", disallowedPw).replace("v2.org@haulo.com", "weakpw@haulo.com")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['account.password']").exists());

        // Honeypot filled on /api/setup/register -> no rows created
        Integer usersBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Integer.class);
        Integer orgsBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM organizations", Integer.class);
        Integer memsBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM organization_memberships", Integer.class);
        Integer empsBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM employees", Integer.class);
        Integer rolesBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_role_assignments", Integer.class);
        Integer prefsBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_preferences", Integer.class);
        String honeypotV2 = validOrg
                .replace("V2 HAULO Corp", "Honeypot V2 Corp")
                .replace("v2.org@haulo.com", "honeypot.v2@haulo.com")
                .replace("\"acceptTerms\": true", "\"honeypot\": \"bot-fill\", \"acceptTerms\": true");
        mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(honeypotV2))
                .andExpect(status().isBadRequest());
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isEqualTo(usersBefore);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM organizations", Integer.class)).isEqualTo(orgsBefore);

        // Forced mid-transaction failure (invalid workspace icon after user saveAndFlush) -> rolls back all rows
        String midTxFail = validOrg
                .replace("V2 HAULO Corp", "MidFail Corp")
                .replace("v2.org@haulo.com", "midfail@haulo.com")
                .replace("\"acceptTerms\": true", "\"workspace\": { \"name\": \"MidFail Workspace\", \"icon\": \"javascript:alert(1)\" }, \"acceptTerms\": true");
        mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(midTxFail))
                .andExpect(status().isBadRequest());
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isEqualTo(usersBefore);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM organizations", Integer.class)).isEqualTo(orgsBefore);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM organization_memberships", Integer.class)).isEqualTo(memsBefore);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM employees", Integer.class)).isEqualTo(empsBefore);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_role_assignments", Integer.class)).isEqualTo(rolesBefore);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_preferences", Integer.class)).isEqualTo(prefsBefore);

        // Concurrent duplicate registration race: only 1 succeeds (201) and 1 gets 409 with email field error
        String racePayload = validOrg
                .replace("V2 HAULO Corp", "Race Corp")
                .replace("v2.org@haulo.com", "race@haulo.com");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcResult>> futures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                return mockMvc.perform(post("/api/setup/register")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(racePayload))
                        .andReturn();
            }));
        }
        ready.await();
        start.countDown();
        int createdCount = 0;
        int conflictCount = 0;
        for (Future<MvcResult> f : futures) {
            MvcResult r = f.get();
            if (r.getResponse().getStatus() == 201) createdCount++;
            if (r.getResponse().getStatus() == 409) {
                conflictCount++;
                assertThat(r.getResponse().getContentAsString()).contains("account.email");
            }
        }
        pool.shutdown();
        assertThat(createdCount).isEqualTo(1);
        assertThat(conflictCount).isEqualTo(1);
    }

    @Test
    @DisplayName("GET /api/setup/config returns Turnstile public config without secret key")
    void testSetupConfigEndpoint() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        mockMvc.perform(get("/api/setup/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.turnstileEnabled").value(false))
                .andExpect(jsonPath("$.data.turnstileSiteKey").value(""))
                .andExpect(jsonPath("$.data.turnstileSecretKey").doesNotExist())
                .andExpect(jsonPath("$.data.secretKey").doesNotExist());
    }

    @Test
    @DisplayName("Table-driven: all restricted organization endpoints return 403 for a PERSONAL account")
    void testPersonalWorkspaceRestrictedEndpointsReturn403() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        String personalPayload = """
                {
                  "accountType": "PERSONAL",
                  "account": {
                    "fullName": "Table Guard User",
                    "email": "table.guard@gmail.com",
                    "password": "StrongPassword99!"
                  },
                  "workspace": {
                    "name": "Table Guard Workspace",
                    "timezone": "Asia/Kolkata"
                  },
                  "acceptTerms": true
                }
                """;
        MvcResult regRes = mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(personalPayload))
                .andExpect(status().isCreated())
                .andReturn();
        MockHttpSession session = (MockHttpSession) regRes.getRequest().getSession(false);
        assertThat(session).isNotNull();

        UUID dummyId = UUID.randomUUID();
        record EndpointCase(HttpMethod method, String path, String body) {}
        List<EndpointCase> cases = List.of(
                new EndpointCase(HttpMethod.GET, "/api/employees/onboarding", null),
                new EndpointCase(HttpMethod.GET, "/api/employees/structure", null),
                new EndpointCase(HttpMethod.POST, "/api/employees", "{\"fullName\":\"Emp\",\"email\":\"e@x.com\",\"jobTitle\":\"Engineer\",\"password\":\"StrongPass99!\"}"),
                new EndpointCase(HttpMethod.POST, "/api/employees/roles", "{\"name\":\"CustomRole\",\"employeeCount\":0,\"system\":false,\"sortOrder\":1}"),
                new EndpointCase(HttpMethod.POST, "/api/departments", "{\"name\":\"Dept\"}"),
                new EndpointCase(HttpMethod.PUT, "/api/departments/" + dummyId, "{\"name\":\"Dept2\"}"),
                new EndpointCase(HttpMethod.POST, "/api/teams", "{\"name\":\"Team\",\"description\":\"Desc\",\"departmentId\":\"" + dummyId + "\"}"),
                new EndpointCase(HttpMethod.PUT, "/api/teams/" + dummyId, "{\"name\":\"Team2\"}"),
                new EndpointCase(HttpMethod.POST, "/api/roles", "{\"roleName\":\"Custom\"}"),
                new EndpointCase(HttpMethod.PUT, "/api/roles/" + dummyId, "{\"roleName\":\"Custom2\"}"),
                new EndpointCase(HttpMethod.POST, "/api/roles/" + dummyId + "/archive", null),
                new EndpointCase(HttpMethod.POST, "/api/roles/" + dummyId + "/restore", null),
                new EndpointCase(HttpMethod.POST, "/api/roles/" + dummyId + "/duplicate", "{\"roleName\":\"Dup\"}"),
                new EndpointCase(HttpMethod.POST, "/api/settings/organization/transfer-ownership", "{\"targetUserId\":\"" + dummyId + "\",\"currentPassword\":\"StrongPassword99!\",\"confirmationText\":\"TRANSFER\"}"),
                new EndpointCase(HttpMethod.POST, "/api/settings/overrides", "{\"userId\":\"" + dummyId + "\",\"moduleName\":\"Projects\",\"actionName\":\"CREATE\",\"effect\":\"DENY\",\"reason\":\"test\"}"),
                new EndpointCase(HttpMethod.GET, "/api/workspace/organization-directory", null),
                new EndpointCase(HttpMethod.GET, "/api/workspace/organization-hierarchy", null),
                // Empty/invalid bodies must still authorize before @Valid -> 403
                new EndpointCase(HttpMethod.POST, "/api/employees", "{}"),
                new EndpointCase(HttpMethod.POST, "/api/departments", "{}"),
                new EndpointCase(HttpMethod.POST, "/api/teams", "{}")
        );

        for (EndpointCase c : cases) {
            var reqBuilder = request(c.method(), c.path()).session(session);
            if (c.method() != HttpMethod.GET) {
                reqBuilder.with(csrf()).contentType(MediaType.APPLICATION_JSON);
                if (c.body() != null) {
                    reqBuilder.content(c.body());
                }
            }
            mockMvc.perform(reqBuilder)
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    @DisplayName("Static JS and CSS under /shared/**, /pages/**, /fragments/** return Cache-Control: no-cache")
    void testStaticAssetsCacheControlNoCache() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        for (String asset : List.of(
                "/shared/js/api.js",
                "/pages/login-register/register/register.js",
                "/fragments/theme/theme.css"
        )) {
            mockMvc.perform(get(asset))
                    .andExpect(status().isOk())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                            .string("Cache-Control", org.hamcrest.Matchers.containsString("no-cache")));
        }
    }

    @Test
    @DisplayName("Malformed UUID in path variable or query parameter returns 400 naming the parameter")
    void testMalformedUuidTypeMismatchReturns400() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        String orgPayload = """
                {
                  "accountType": "ORGANIZATION",
                  "account": {
                    "fullName": "Type Mismatch Owner",
                    "email": "type.mismatch@haulo.com",
                    "password": "StrongPassword99!"
                  },
                  "company": {
                    "name": "Type Mismatch Corp"
                  },
                  "address": {
                    "street": "10 Main St",
                    "city": "Bengaluru",
                    "state": "Karnataka",
                    "postalCode": "560001"
                  },
                  "acceptTerms": true
                }
                """;
        MvcResult regRes = mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orgPayload))
                .andExpect(status().isCreated())
                .andReturn();
        MockHttpSession session = (MockHttpSession) regRes.getRequest().getSession(false);

        mockMvc.perform(get("/api/employees/not-a-uuid").session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors.id").exists());

        mockMvc.perform(get("/api/employees").param("teamId", "not-a-uuid").session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors.teamId").exists());
    }

    @Test
    @DisplayName("PersonalWorkspaceGuardInterceptor uses active org across organization switches")
    void testInterceptorUsesActiveOrgAcrossSwitch() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        // 1. Register PERSONAL account
        String personalPayload = """
                {
                  "accountType": "PERSONAL",
                  "account": {
                    "fullName": "Switch Guard User",
                    "email": "switch.guard@gmail.com",
                    "password": "StrongPassword99!"
                  },
                  "workspace": {
                    "name": "Switch Personal WS",
                    "timezone": "Asia/Kolkata"
                  },
                  "acceptTerms": true
                }
                """;
        MvcResult regRes = mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(personalPayload))
                .andExpect(status().isCreated())
                .andReturn();
        MockHttpSession session = (MockHttpSession) regRes.getRequest().getSession(false);
        Organization personalOrg = organizationRepository.findByName("Switch Personal WS").orElseThrow();

        // 2. Create a second ORGANIZATION workspace (switches session to ORGANIZATION)
        String secondOrgJson = """
                {
                  "accountType": "ORGANIZATION",
                  "organizationName": "Switch Org Corp",
                  "organizationEmail": "ops@switchorg.com",
                  "organizationType": "Startup",
                  "industry": "Information Technology",
                  "organizationSize": "1-10 Employees",
                  "workspaceName": "Switch Org WS",
                  "timeZone": "Asia/Kolkata",
                  "termsAccepted": true,
                  "privacyAccepted": true
                }
                """;
        MvcResult orgRes = mockMvc.perform(post("/api/setup/organizations")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondOrgJson))
                .andExpect(status().isOk())
                .andReturn();
        String orgIdStr = new ObjectMapper().readTree(orgRes.getResponse().getContentAsString())
                .path("data").path("organizationId").asText();

        // 3. In ORGANIZATION org -> /api/employees POST is allowed (201)
        mockMvc.perform(post("/api/employees")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Allowed Emp\",\"email\":\"allowed.switch@switchorg.com\",\"jobTitle\":\"Engineer\",\"password\":\"StrongPass99!\"}"))
                .andExpect(status().isCreated());

        // 4. Switch back to PERSONAL org -> /api/employees POST is 403
        mockMvc.perform(post("/api/auth/switch-organization")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"organizationId\":\"" + personalOrg.getId() + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/employees")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Blocked Emp\",\"email\":\"blocked.switch@gmail.com\",\"jobTitle\":\"Engineer\",\"password\":\"StrongPass99!\"}"))
                .andExpect(status().isForbidden());

        // 5. Switch back to ORGANIZATION org -> /api/employees/onboarding is 200
        mockMvc.perform(post("/api/auth/switch-organization")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"organizationId\":\"" + orgIdStr + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/employees/onboarding").session(session))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Positive PERSONAL flows: project, self-assigned task, meeting, daily update, profile edit, and picker endpoints")
    void testPersonalWorkspacePositiveFlows() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        String personalPayload = """
                {
                  "accountType": "PERSONAL",
                  "account": {
                    "fullName": "Solo Creator",
                    "email": "solo.creator@gmail.com",
                    "password": "StrongPassword99!"
                  },
                  "workspace": {
                    "name": "Solo Creator WS",
                    "timezone": "Asia/Kolkata"
                  },
                  "acceptTerms": true
                }
                """;
        MvcResult regRes = mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(personalPayload))
                .andExpect(status().isCreated())
                .andReturn();
        MockHttpSession session = (MockHttpSession) regRes.getRequest().getSession(false);
        User user = userRepository.findByEmailIgnoreCase("solo.creator@gmail.com").orElseThrow();
        ObjectMapper mapper = new ObjectMapper();

        // 1. Load picker endpoints used by project/task/meeting forms
        mockMvc.perform(get("/api/employees").session(session))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/projects").session(session))
                .andExpect(status().isOk());

        // 2. Create project
        MvcResult projRes = mockMvc.perform(post("/api/projects")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Solo Project\",\"projectCode\":\"SOLO-1\",\"description\":\"Personal project\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String projectId = mapper.readTree(projRes.getResponse().getContentAsString()).path("id").asText();

        // 3. Create task assigned to self
        mockMvc.perform(post("/api/tasks")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Solo Task\",\"description\":\"Do work\",\"projectId\":\"" + projectId + "\",\"assigneeId\":\"" + user.getId() + "\",\"priority\":\"MEDIUM\",\"column\":\"NOW\"}"))
                .andExpect(status().isCreated());

        // 4. Create meeting
        mockMvc.perform(post("/api/meetings")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Solo Review\",\"meetingType\":\"GENERAL\",\"meetingDate\":\"2026-12-20\",\"startTime\":\"10:00\",\"endTime\":\"10:30\",\"personal\":true}"))
                .andExpect(status().isCreated());

        // 5. Submit daily update
        mockMvc.perform(post("/api/daily-updates")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"projectId\":\"" + projectId + "\",\"workCompleted\":\"Initial setup\",\"completedSummary\":\"Initial setup\"}"))
                .andExpect(status().isCreated());

        // 6. Edit own profile
        mockMvc.perform(put("/api/me/profile")
                        .with(csrf())
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"Solo\",\"bio\":\"Building solo\",\"address\":null,\"emergencyContact\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
