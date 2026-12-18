package com.brick.provisioning;

import com.brick.organization.entity.Organization;
import com.brick.organization.repository.LegalAcceptanceRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.settings.repository.WorkspaceSettingRepository;
import com.brick.user.entity.User;
import com.brick.user.repository.UserProfileRepository;
import com.brick.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
    private WorkspaceSettingRepository workspaceSettingRepository;

    @Autowired
    private LegalAcceptanceRepository legalAcceptanceRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void cleanUp() {
        jdbcTemplate.execute("DELETE FROM legal_acceptances");
        jdbcTemplate.execute("DELETE FROM user_profiles");
        jdbcTemplate.execute("DELETE FROM activity_events WHERE actor_id IN (SELECT id FROM users WHERE email IN ('alice@acmeglobal.com', 'tony@stark.com'))");
        jdbcTemplate.execute("DELETE FROM workspace_settings WHERE organization_id IN (SELECT id FROM organizations WHERE name IN ('Acme Global Corp', 'Stark Industries'))");
        jdbcTemplate.execute("DELETE FROM organization_memberships WHERE user_id IN (SELECT id FROM users WHERE email IN ('alice@acmeglobal.com', 'tony@stark.com'))");
        jdbcTemplate.execute("DELETE FROM users WHERE email IN ('alice@acmeglobal.com', 'tony@stark.com')");
        jdbcTemplate.execute("DELETE FROM organizations WHERE name IN ('Acme Global Corp', 'Stark Industries')");
    }

    @Test
    @DisplayName("Should reject missing consent or password mismatch, and succeed with the 11 required registration fields")
    void testRegisterNewCompany() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        String missingConsentJson = """
                {
                  "organizationName": "Acme Global Corp",
                  "workspaceName": "Acme HQ",
                  "industry": "IT & Software",
                  "teamSize": "11-50",
                  "intendedUsage": "Project Management",
                  "fullName": "Alice Founder",
                  "email": "alice@acmeglobal.com",
                  "password": "SuperSecret123!",
                  "confirmPassword": "SuperSecret123!",
                  "termsAccepted": false,
                  "privacyAccepted": true
                }
                """;
        mockMvc.perform(post("/api/setup/register-company")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(missingConsentJson))
                .andExpect(status().isBadRequest());

        String passwordMismatchJson = """
                {
                  "organizationName": "Acme Global Corp",
                  "workspaceName": "Acme HQ",
                  "industry": "IT & Software",
                  "teamSize": "11-50",
                  "intendedUsage": "Project Management",
                  "fullName": "Alice Founder",
                  "email": "alice@acmeglobal.com",
                  "password": "SuperSecret123!",
                  "confirmPassword": "DifferentPassword123!",
                  "termsAccepted": true,
                  "privacyAccepted": true
                }
                """;
        mockMvc.perform(post("/api/setup/register-company")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(passwordMismatchJson))
                .andExpect(status().isBadRequest());

        String validJson = """
                {
                  "organizationName": "Acme Global Corp",
                  "workspaceName": "Acme HQ",
                  "industry": "IT & Software",
                  "teamSize": "11-50",
                  "intendedUsage": "Project Management",
                  "fullName": "Alice Founder",
                  "email": "alice@acmeglobal.com",
                  "password": "SuperSecret123!",
                  "confirmPassword": "SuperSecret123!",
                  "termsAccepted": true,
                  "privacyAccepted": true
                }
                """;
        mockMvc.perform(post("/api/setup/register-company")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        assertThat(userRepository.existsByEmailIgnoreCase("alice@acmeglobal.com")).isTrue();
        Optional<Organization> orgOpt = organizationRepository.findByName("Acme Global Corp");
        assertThat(orgOpt).isPresent();
        Organization org = orgOpt.get();
        assertThat(org.getIndustry()).isEqualTo("IT & Software");
        assertThat(org.getCompanySize()).isEqualTo("11-50");

        assertThat(workspaceSettingRepository.findByOrganizationId(org.getId()))
                .isPresent()
                .hasValueSatisfying(ws -> {
                    assertThat(ws.getWorkspaceName()).isEqualTo("Acme HQ");
                    assertThat(ws.getWorkspaceType()).isEqualTo("Project Management");
                });

        Optional<User> userOpt = userRepository.findByEmailIgnoreCase("alice@acmeglobal.com");
        assertThat(userOpt).isPresent();
        assertThat(userProfileRepository.findByUserId(userOpt.get().getId())).isPresent();
        assertThat(legalAcceptanceRepository.findByOrganizationId(org.getId()))
                .isNotEmpty()
                .anyMatch(legal -> Boolean.TRUE.equals(legal.getTermsAccepted()) && Boolean.TRUE.equals(legal.getPrivacyAccepted()));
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
        mockMvc.perform(get("/terms-of-service"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/pages/legal/terms.html"));
        mockMvc.perform(get("/privacy"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/pages/legal/privacy.html"));
        mockMvc.perform(get("/privacy-policy"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/pages/legal/privacy.html"));

        mockMvc.perform(get("/pages/legal/terms.html")).andExpect(status().isOk());
        mockMvc.perform(get("/pages/legal/privacy.html")).andExpect(status().isOk());
        mockMvc.perform(get("/pages/legal/legal.css")).andExpect(status().isOk());
    }
}
