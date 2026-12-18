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
        jdbcTemplate.execute("DELETE FROM activity_events WHERE actor_id IN (SELECT id FROM users WHERE email IN ('siva.personal@gmail.com', 'siva@haulo.com'))");
        jdbcTemplate.execute("DELETE FROM workspace_settings WHERE organization_id IN (SELECT id FROM organizations WHERE name IN ('Siva''s Workspace', 'HAULO Technologies'))");
        jdbcTemplate.execute("DELETE FROM organization_memberships WHERE user_id IN (SELECT id FROM users WHERE email IN ('siva.personal@gmail.com', 'siva@haulo.com'))");
        jdbcTemplate.execute("DELETE FROM users WHERE email IN ('siva.personal@gmail.com', 'siva@haulo.com')");
        jdbcTemplate.execute("DELETE FROM organizations WHERE name IN ('Siva''s Workspace', 'HAULO Technologies')");
    }

    @Test
    @DisplayName("Should register a Personal Account with private personal workspace settings")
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
                  "workspaceName": "Siva's Workspace",
                  "workspaceIcon": "SS",
                  "workspaceColor": "Purple",
                  "workspaceDescription": "My personal workspace",
                  "termsAccepted": true,
                  "privacyAccepted": true
                }
                """;
        mockMvc.perform(post("/api/setup/register-company")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(personalJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        Optional<Organization> orgOpt = organizationRepository.findByName("Siva's Workspace");
        assertThat(orgOpt).isPresent();
        Organization org = orgOpt.get();
        assertThat(org.getAccountType()).isEqualTo("PERSONAL");

        assertThat(workspaceSettingRepository.findByOrganizationId(org.getId()))
                .isPresent()
                .hasValueSatisfying(ws -> {
                    assertThat(ws.getWorkspaceName()).isEqualTo("Siva's Workspace");
                    assertThat(ws.getWorkspaceType()).isEqualTo("Personal");
                    assertThat(ws.getWorkspaceVisibility()).isEqualTo("PRIVATE");
                    assertThat(ws.getWorkspaceColor()).isEqualTo("Purple");
                    assertThat(ws.getWorkspaceIcon()).isEqualTo("SS");
                    assertThat(ws.getWorkspaceDescription()).isEqualTo("My personal workspace");
                    assertThat(ws.getTimezone()).isEqualTo("Asia/Kolkata");
                });
    }

    @Test
    @DisplayName("Should validate and register an Organization Account with organization & workspace details")
    void testRegisterOrganizationAccount() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        String passwordMismatchJson = """
                {
                  "accountType": "ORGANIZATION",
                  "organizationName": "HAULO Technologies",
                  "organizationEmail": "admin@haulo.com",
                  "organizationType": "Private Limited",
                  "industry": "Information Technology",
                  "organizationSize": "1-10 Employees",
                  "fullName": "Siva Surya",
                  "email": "siva@haulo.com",
                  "password": "SuperSecret123!",
                  "confirmPassword": "WrongPassword123!",
                  "workspaceName": "HAULO Workspace",
                  "termsAccepted": true,
                  "privacyAccepted": true
                }
                """;
        mockMvc.perform(post("/api/setup/register-company")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(passwordMismatchJson))
                .andExpect(status().isBadRequest());

        String orgJson = """
                {
                  "accountType": "ORGANIZATION",
                  "organizationName": "HAULO Technologies",
                  "organizationEmail": "admin@haulo.com",
                  "contactNumber": "+91 98765 43210",
                  "organizationType": "Private Limited",
                  "industry": "Information Technology",
                  "organizationSize": "1-10 Employees",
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
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orgJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        Optional<Organization> orgOpt = organizationRepository.findByName("HAULO Technologies");
        assertThat(orgOpt).isPresent();
        Organization org = orgOpt.get();
        assertThat(org.getAccountType()).isEqualTo("ORGANIZATION");
        assertThat(org.getOrganizationEmail()).isEqualTo("admin@haulo.com");
        assertThat(org.getContactNumber()).isEqualTo("+91 98765 43210");
        assertThat(org.getCompanyType()).isEqualTo("Private Limited");
        assertThat(org.getIndustry()).isEqualTo("Information Technology");
        assertThat(org.getCompanySize()).isEqualTo("1-10 Employees");

        assertThat(workspaceSettingRepository.findByOrganizationId(org.getId()))
                .isPresent()
                .hasValueSatisfying(ws -> {
                    assertThat(ws.getWorkspaceName()).isEqualTo("HAULO Workspace");
                    assertThat(ws.getWorkspaceType()).isEqualTo("Organization");
                    assertThat(ws.getWorkspaceVisibility()).isEqualTo("PRIVATE");
                    assertThat(ws.getWorkspaceDescription()).isEqualTo("Organization project management");
                });

        Optional<User> userOpt = userRepository.findByEmailIgnoreCase("siva@haulo.com");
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
