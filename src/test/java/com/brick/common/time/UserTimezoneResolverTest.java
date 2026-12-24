package com.brick.common.time;

import com.brick.employee.entity.Employee;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.Organization;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.profile.entity.UserPreference;
import com.brick.profile.repository.UserPreferenceRepository;
import com.brick.settings.entity.WorkspaceSetting;
import com.brick.settings.repository.WorkspaceSettingRepository;
import com.brick.user.entity.User;
import com.brick.user.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class UserTimezoneResolverTest {

    @Autowired private WebApplicationContext context;
    @Autowired private UserTimezoneResolver resolver;
    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private UserPreferenceRepository userPreferenceRepository;
    @Autowired private WorkspaceSettingRepository workspaceSettingRepository;
    @Autowired private EmployeeRepository employeeRepository;

    @Test
    @DisplayName("Fallback chain: user_preferences.timezone -> workspace_settings.timezone -> UTC")
    void testFallbackChain() {
        User user = userRepository.save(User.builder()
                .fullName("TZ Tester")
                .email("tz-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com")
                .passwordHash("hash")
                .build());
        Organization org = organizationRepository.save(Organization.builder()
                .name("TZ Org " + UUID.randomUUID().toString().substring(0, 6))
                .accountType("PERSONAL")
                .build());

        // 1. Neither set -> UTC
        assertThat(resolver.resolveZoneId(user.getId(), org.getId())).isEqualTo(ZoneOffset.UTC);

        // 2. Workspace setting only (with display suffix) -> parsed workspace TZ
        WorkspaceSetting ws = workspaceSettingRepository.save(WorkspaceSetting.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .workspaceName(org.getName())
                .timezone("America/New_York (EST/EDT)")
                .build());
        assertThat(resolver.resolveZoneId(user.getId(), org.getId())).isEqualTo(ZoneId.of("America/New_York"));

        // 3. UserPreference set -> overrides workspace TZ
        UserPreference pref = userPreferenceRepository.save(UserPreference.builder()
                .id(UUID.randomUUID())
                .user(user)
                .timezone("Asia/Kolkata")
                .build());
        assertThat(resolver.resolveZoneId(user.getId(), org.getId())).isEqualTo(ZoneId.of("Asia/Kolkata"));

        // 4. Invalid UserPreference -> falls back to workspace TZ
        pref.setTimezone("Not/A_Zone");
        userPreferenceRepository.save(pref);
        assertThat(resolver.resolveZoneId(user.getId(), org.getId())).isEqualTo(ZoneId.of("America/New_York"));

        // 5. Invalid workspace TZ too -> falls back to UTC
        ws.setTimezone("Invalid/Zone");
        workspaceSettingRepository.save(ws);
        assertThat(resolver.resolveZoneId(user.getId(), org.getId())).isEqualTo(ZoneOffset.UTC);
    }

    @Test
    @DisplayName("PERSONAL registration populates both user_preferences.timezone and workspace_settings.timezone and omits Owner jobTitle")
    void testPersonalRegistrationPopulatesBothTimezones() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String email = "tz-reg-" + suffix + "@example.com";
        String wsName = "TZ Reg WS " + suffix;
        mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountType": "PERSONAL",
                                  "account": {
                                    "fullName": "TZ Reg User",
                                    "email": "%s",
                                    "password": "StrongPassword99!",
                                    "confirmPassword": "StrongPassword99!"
                                  },
                                  "workspace": {
                                    "name": "%s",
                                    "timezone": "Europe/London"
                                  },
                                  "acceptTerms": true
                                }
                                """.formatted(email, wsName)))
                .andExpect(status().isCreated());

        User user = userRepository.findAll().stream()
                .filter(u -> email.equalsIgnoreCase(u.getEmail())).findFirst().orElseThrow();
        Organization org = organizationRepository.findByName(wsName).orElseThrow();
        UserPreference pref = userPreferenceRepository.findByUserId(user.getId()).orElseThrow();
        WorkspaceSetting ws = workspaceSettingRepository.findByOrganizationId(org.getId()).orElseThrow();
        Employee emp = employeeRepository.findByOrganizationIdAndUserId(org.getId(), user.getId()).orElseThrow();

        assertThat(pref.getTimezone()).isEqualTo("Europe/London");
        assertThat(ws.getTimezone()).isEqualTo("Europe/London");
        assertThat(emp.getJobTitle()).isBlank();
    }
}
