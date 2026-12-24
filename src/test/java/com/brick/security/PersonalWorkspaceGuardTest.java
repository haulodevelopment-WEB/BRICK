package com.brick.security;

import com.brick.organization.entity.Organization;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.profile.entity.UserPreference;
import com.brick.profile.repository.UserPreferenceRepository;
import com.brick.user.entity.User;
import com.brick.user.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class PersonalWorkspaceGuardTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserPreferenceRepository userPreferenceRepository;

    private MockMvc buildMockMvc() {
        return MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    private MockHttpSession registerPersonal(MockMvc mockMvc, String emailPrefix, String wsName) throws Exception {
        String email = emailPrefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        String payload = """
                {
                  "accountType": "PERSONAL",
                  "account": {
                    "fullName": "Solo Tester",
                    "email": "%s",
                    "password": "StrongPassword99!",
                    "confirmPassword": "StrongPassword99!"
                  },
                  "workspace": {
                    "name": "%s",
                    "timezone": "Asia/Kolkata"
                  },
                  "acceptTerms": true
                }
                """.formatted(email, wsName);
        MvcResult res = mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();
        MockHttpSession session = (MockHttpSession) res.getRequest().getSession(false);
        assertThat(session).isNotNull();
        return session;
    }

    private MockHttpSession registerOrganization(MockMvc mockMvc, String emailPrefix, String orgName) throws Exception {
        String email = emailPrefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        String payload = """
                {
                  "accountType": "ORGANIZATION",
                  "account": {
                    "fullName": "Org Owner",
                    "email": "%s",
                    "password": "StrongPassword99!",
                    "confirmPassword": "StrongPassword99!"
                  },
                  "company": {
                    "name": "%s",
                    "organizationEmail": "hello+%s@example.com"
                  },
                  "acceptTerms": true
                }
                """.formatted(email, orgName, UUID.randomUUID().toString().substring(0, 6));
        MvcResult res = mockMvc.perform(post("/api/setup/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();
        MockHttpSession session = (MockHttpSession) res.getRequest().getSession(false);
        assertThat(session).isNotNull();
        return session;
    }

    @Test
    @DisplayName("PERSONAL restricted routes return 403 before validation (including newly added project/access/settings/timesheet routes)")
    void testPersonalRestrictedRoutesReturn403BeforeValidation() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "guard-p", "Guard Personal WS");
        UUID id = UUID.randomUUID();
        UUID grantId = UUID.randomUUID();

        record RouteCase(HttpMethod method, String path, String body) {}
        List<RouteCase> cases = List.of(
                new RouteCase(HttpMethod.GET, "/api/projects/" + id + "/access", null),
                new RouteCase(HttpMethod.GET, "/api/projects/" + id + "/team-transfer-preview", null),
                new RouteCase(HttpMethod.PUT, "/api/projects/" + id + "/team", "{}"),
                new RouteCase(HttpMethod.POST, "/api/projects/" + id + "/access-grants", "{}"),
                new RouteCase(HttpMethod.DELETE, "/api/projects/" + id + "/access-grants/" + grantId, null),
                new RouteCase(HttpMethod.GET, "/api/projects/" + id + "/members", null),
                new RouteCase(HttpMethod.POST, "/api/projects/" + id + "/members", "{}"),
                new RouteCase(HttpMethod.DELETE, "/api/projects/" + id + "/members/" + grantId, null),
                new RouteCase(HttpMethod.GET, "/api/projects/unassigned", null),
                new RouteCase(HttpMethod.PATCH, "/api/projects/" + id + "/assign", "{}"),
                new RouteCase(HttpMethod.PATCH, "/api/projects/" + id + "/lead", "{}"),
                new RouteCase(HttpMethod.GET, "/api/projects/" + id + "/teams", null),
                new RouteCase(HttpMethod.PUT, "/api/projects/" + id + "/teams", "{}"),
                new RouteCase(HttpMethod.GET, "/api/access-levels", null),
                new RouteCase(HttpMethod.GET, "/api/roles", null),
                new RouteCase(HttpMethod.GET, "/api/org-roles", null),
                new RouteCase(HttpMethod.GET, "/api/permissions", null),
                new RouteCase(HttpMethod.GET, "/api/users/" + id + "/access", null),
                new RouteCase(HttpMethod.PUT, "/api/users/" + id + "/access", "{}"),
                new RouteCase(HttpMethod.PUT, "/api/users/" + id + "/role", "{}"),
                new RouteCase(HttpMethod.GET, "/api/users/" + id + "/effective-permissions", null),
                new RouteCase(HttpMethod.POST, "/api/users/" + id + "/permission-overrides", "{}"),
                new RouteCase(HttpMethod.DELETE, "/api/users/" + id + "/permission-overrides/" + grantId, null),
                new RouteCase(HttpMethod.PUT, "/api/settings/organization", "{}"),
                new RouteCase(HttpMethod.PUT, "/api/settings/members/" + id + "/role", "{}"),
                new RouteCase(HttpMethod.DELETE, "/api/settings/members/" + id, null),
                new RouteCase(HttpMethod.PUT, "/api/settings/roles/" + id + "/permissions", "{}"),
                new RouteCase(HttpMethod.GET, "/api/settings/hierarchy-roles", null),
                new RouteCase(HttpMethod.PUT, "/api/settings/hierarchy-roles/role-admin/permissions", "{}"),
                new RouteCase(HttpMethod.POST, "/api/me/overview/timesheets/" + id + "/approve", "{}"),
                new RouteCase(HttpMethod.GET, "/api/me/role-context/team", null),
                new RouteCase(HttpMethod.GET, "/api/me/role-context/department", null),
                new RouteCase(HttpMethod.GET, "/api/me/role-context/organization", null),
                new RouteCase(HttpMethod.GET, "/api/me/role-context/hr", null)
        );

        for (RouteCase c : cases) {
            var builder = request(c.method(), c.path()).session(session);
            if (c.method() != HttpMethod.GET) {
                builder.with(csrf()).contentType(MediaType.APPLICATION_JSON);
                if (c.body() != null) {
                    builder.content(c.body());
                }
            }
            mockMvc.perform(builder)
                    .andExpect(status().isForbidden());
        }

        // Allowed project list endpoint must remain accessible
        mockMvc.perform(get("/api/projects").session(session))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("/api/auth/me hides role/level/scope fields for PERSONAL and keeps them for ORGANIZATION")
    void testAuthMeStripsRoleFieldsForPersonalOnly() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession personalSession = registerPersonal(mockMvc, "me-p", "Personal Identity WS");
        MockHttpSession orgSession = registerOrganization(mockMvc, "me-o", "Org Identity Corp");

        mockMvc.perform(get("/api/auth/me").session(personalSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountType").value("PERSONAL"))
                .andExpect(jsonPath("$.data.role").value(nullValue()))
                .andExpect(jsonPath("$.data.accessLevelCode").value(nullValue()))
                .andExpect(jsonPath("$.data.accessLevelName").value(nullValue()))
                .andExpect(jsonPath("$.data.roleTitle").value(nullValue()));

        mockMvc.perform(get("/api/auth/me").session(orgSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountType").value("ORGANIZATION"))
                .andExpect(jsonPath("$.data.role").value("OWNER"))
                .andExpect(jsonPath("$.data.accessLevelCode").value("L5"));
    }

    @Test
    @DisplayName("GET/PUT /api/me/workspace-settings works for caller PERSONAL workspace and returns 403 for ORGANIZATION")
    void testPersonalWorkspaceSettingsEndpoint() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession personalSession = registerPersonal(mockMvc, "ws-p", "Initial Personal WS");
        MockHttpSession orgSession = registerOrganization(mockMvc, "ws-o", "Org Settings Corp");

        // Personal can GET and PUT
        mockMvc.perform(get("/api/me/workspace-settings").session(personalSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.workspaceName").value("Initial Personal WS"))
                .andExpect(jsonPath("$.data.workingHoursStart").value("09:00"))
                .andExpect(jsonPath("$.data.workingHoursEnd").value("18:00"));

        mockMvc.perform(put("/api/me/workspace-settings")
                        .session(personalSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "workspaceName": "Renamed Personal WS",
                                  "timezone": "UTC (GMT+0:00)",
                                  "workingHoursStart": "08:30",
                                  "workingHoursEnd": "17:15"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.workspaceName").value("Renamed Personal WS"))
                .andExpect(jsonPath("$.data.timezone").value("UTC (GMT+0:00)"))
                .andExpect(jsonPath("$.data.workingHoursStart").value("08:30"))
                .andExpect(jsonPath("$.data.workingHoursEnd").value("17:15"));

        // Verify /api/auth/me reflects updated workspace name immediately
        mockMvc.perform(get("/api/auth/me").session(personalSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activeOrganizationName").value("Renamed Personal WS"));

        // Invalid working hours (end <= start) rejected
        mockMvc.perform(put("/api/me/workspace-settings")
                        .session(personalSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "workingHoursStart": "18:00",
                                  "workingHoursEnd": "09:00"
                                }
                                """))
                .andExpect(status().isBadRequest());

        // Organization caller gets 403 on both GET and PUT
        mockMvc.perform(get("/api/me/workspace-settings").session(orgSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/me/workspace-settings")
                        .session(orgSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workspaceName\":\"Should Fail\"}"))
                .andExpect(status().isForbidden());

        // Organization caller still allowed on GET /api/access-levels & /api/roles
        mockMvc.perform(get("/api/access-levels").session(orgSession))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/roles").session(orgSession))
                .andExpect(status().isOk());

        // Verify UserPreference timezone synced to IANA ID
        Organization org = organizationRepository.findByName("Renamed Personal WS").orElseThrow();
        assertThat(org.getAccountType()).isEqualTo("PERSONAL");
        User user = userRepository.findAll().stream()
                .filter(u -> u.getEmail().startsWith("ws-p-"))
                .findFirst()
                .orElseThrow();
        UserPreference pref = userPreferenceRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(pref.getTimezone()).isEqualTo("UTC");
    }

    @Test
    @DisplayName("Interceptor reads account_type from database on restricted routes so conversion takes effect without re-login")
    void testInterceptorReadsLiveAccountTypeFromDb() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "live-db", "Before Conversion WS");

        // Blocked while PERSONAL
        mockMvc.perform(get("/api/access-levels").session(session))
                .andExpect(status().isForbidden());

        // Flip account_type directly in DB (simulating conversion transaction)
        Organization org = organizationRepository.findByName("Before Conversion WS").orElseThrow();
        org.setAccountType("ORGANIZATION");
        organizationRepository.saveAndFlush(org);

        // Immediately allowed on the SAME session without re-login
        mockMvc.perform(get("/api/access-levels").session(session))
                .andExpect(status().isOk());
    }
}
