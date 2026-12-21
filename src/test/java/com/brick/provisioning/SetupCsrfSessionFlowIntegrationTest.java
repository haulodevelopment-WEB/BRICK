package com.brick.provisioning;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
public class SetupCsrfSessionFlowIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void cleanUp() {
        jdbcTemplate.execute("DELETE FROM legal_acceptances");
        jdbcTemplate.execute("DELETE FROM user_profiles");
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
        jdbcTemplate.execute("DELETE FROM activity_events WHERE actor_id IN (SELECT id FROM users WHERE email = 'csrf.flow@gmail.com')");
        jdbcTemplate.execute("DELETE FROM workspace_settings WHERE organization_id IN (SELECT id FROM organizations WHERE name IN ('CSRF Personal Workspace', 'CSRF Second Org'))");
        jdbcTemplate.execute("DELETE FROM organization_memberships WHERE user_id IN (SELECT id FROM users WHERE email = 'csrf.flow@gmail.com')");
        jdbcTemplate.execute("DELETE FROM users WHERE email = 'csrf.flow@gmail.com'");
        jdbcTemplate.execute("DELETE FROM organizations WHERE name IN ('CSRF Personal Workspace', 'CSRF Second Org')");
    }

    @Test
    @DisplayName("POST /api/setup/register creates session, rotates CSRF token, and authenticates /api/auth/me + subsequent POST")
    void testRegisterV2SessionAndRotatedCsrfTokenFlow() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        MvcResult csrfRes = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        String initialCsrfToken = new ObjectMapper()
                .readTree(csrfRes.getResponse().getContentAsString())
                .path("data").path("token").asText();
        assertThat(initialCsrfToken).isNotBlank();
        Cookie initialCsrfCookie = new Cookie("XSRF-TOKEN", initialCsrfToken);

        String regPayload = """
                {
                  "accountType": "PERSONAL",
                  "account": {
                    "fullName": "CSRF Flow User",
                    "email": "csrf.flow@gmail.com",
                    "password": "StrongPassword99!",
                    "confirmPassword": "StrongPassword99!"
                  },
                  "workspace": {
                    "name": "CSRF Personal Workspace",
                    "timezone": "Asia/Kolkata"
                  },
                  "acceptTerms": true
                }
                """;
        MvcResult regRes = mockMvc.perform(post("/api/setup/register")
                        .cookie(initialCsrfCookie)
                        .header("X-XSRF-TOKEN", initialCsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(regPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user.email").value("csrf.flow@gmail.com"))
                .andReturn();

        MockHttpSession session = (MockHttpSession) regRes.getRequest().getSession(false);
        assertThat(session).isNotNull();
        assertThat(session.getAttribute("SPRING_SECURITY_CONTEXT")).isNotNull();
        String rotatedCsrfToken = regRes.getResponse().getHeaders("Set-Cookie").stream()
                .filter(h -> h.startsWith("XSRF-TOKEN="))
                .map(h -> h.substring("XSRF-TOKEN=".length()).split(";", 2)[0])
                .filter(v -> !v.isBlank())
                .findFirst()
                .orElse(null);
        assertThat(rotatedCsrfToken).isNotBlank().isNotEqualTo(initialCsrfToken);
        Cookie rotatedCsrfCookie = new Cookie("XSRF-TOKEN", rotatedCsrfToken);

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("csrf.flow@gmail.com"))
                .andExpect(jsonPath("$.data.accountType").value("PERSONAL"));

        String secondOrgJson = """
                {
                  "accountType": "ORGANIZATION",
                  "organizationName": "CSRF Second Org",
                  "organizationEmail": "csrf2@haulo.com",
                  "organizationType": "Startup",
                  "industry": "Information Technology",
                  "organizationSize": "1-10 Employees",
                  "workspaceName": "CSRF Second Org Workspace",
                  "termsAccepted": true,
                  "privacyAccepted": true
                }
                """;
        mockMvc.perform(post("/api/setup/organizations")
                        .session(session)
                        .cookie(rotatedCsrfCookie)
                        .header("X-XSRF-TOKEN", initialCsrfToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondOrgJson))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/setup/organizations")
                        .session(session)
                        .cookie(rotatedCsrfCookie)
                        .header("X-XSRF-TOKEN", rotatedCsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondOrgJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("CSRF Second Org"));
    }
}
