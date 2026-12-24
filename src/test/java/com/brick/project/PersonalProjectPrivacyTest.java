package com.brick.project;

import com.brick.project.entity.Project;
import com.brick.project.repository.ProjectRepository;
import com.brick.testsupport.TestOrgCleanup;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class PersonalProjectPrivacyTest {

    @Autowired private WebApplicationContext context;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    private final ObjectMapper mapper = new ObjectMapper();
    private final List<UUID> createdOrgIds = new CopyOnWriteArrayList<>();

    @AfterEach
    void cleanupOrgs() {
        TestOrgCleanup.deleteOrganizations(jdbcTemplate, createdOrgIds);
        createdOrgIds.clear();
    }

    private MockMvc buildMockMvc() {
        return MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    private MockHttpSession registerPersonal(MockMvc mockMvc, String prefix) throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 8);
        MvcResult res = mockMvc.perform(post("/api/setup/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountType": "PERSONAL",
                                  "account": {
                                    "fullName": "Solo Project User",
                                    "email": "%s-%s@example.com",
                                    "password": "StrongPassword99!",
                                    "confirmPassword": "StrongPassword99!"
                                  },
                                  "workspace": { "name": "Solo WS %s", "timezone": "UTC" },
                                  "acceptTerms": true
                                }
                                """.formatted(prefix, s, s)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode user = mapper.readTree(res.getResponse().getContentAsString()).get("data").get("user");
        createdOrgIds.add(UUID.fromString(user.get("activeOrganizationId").asText()));
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    private MockHttpSession registerOrg(MockMvc mockMvc, String prefix) throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 8);
        MvcResult res = mockMvc.perform(post("/api/setup/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountType": "ORGANIZATION",
                                  "account": {
                                    "fullName": "Org Project User",
                                    "email": "%s-%s@example.com",
                                    "password": "StrongPassword99!",
                                    "confirmPassword": "StrongPassword99!"
                                  },
                                  "company": {
                                    "name": "Proj Org %s",
                                    "organizationEmail": "po-%s@example.com"
                                  },
                                  "acceptTerms": true
                                }
                                """.formatted(prefix, s, s, s)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode user = mapper.readTree(res.getResponse().getContentAsString()).get("data").get("user");
        createdOrgIds.add(UUID.fromString(user.get("activeOrganizationId").asText()));
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    @Test
    @DisplayName("PERSONAL /api/projects/options returns empty departments/teams and null owner role")
    void personalProjectOptionsExcludeDeptTeamAndRole() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "pp-opts");

        mockMvc.perform(get("/api/projects/options").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.departments.length()").value(0))
                .andExpect(jsonPath("$.teams.length()").value(0))
                .andExpect(jsonPath("$.allActiveTeams.length()").value(0))
                .andExpect(jsonPath("$.owners[0].role").value(nullValue()));
    }

    @Test
    @DisplayName("PERSONAL project creation ignores forged dept/team IDs and /api/projects/data returns null dept/team fields")
    void personalProjectCreateAndDataStripDeptAndTeam() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerPersonal(mockMvc, "pp-data");

        MvcResult created = mockMvc.perform(post("/api/projects").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Solo App",
                                  "description": "Personal project",
                                  "departmentId": "%s",
                                  "teamId": "%s"
                                }
                                """.formatted(UUID.randomUUID(), UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andReturn();
        UUID projectId = UUID.fromString(mapper.readTree(created.getResponse().getContentAsString()).get("id").asText());

        Project saved = projectRepository.findById(projectId).orElseThrow();
        assertThat(saved.getDepartmentId()).isNull();
        assertThat(saved.getTeamId()).isNull();
        assertThat(saved.getTeamName()).isNull();

        mockMvc.perform(get("/api/projects/data").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.featuredProject.team").value(nullValue()))
                .andExpect(jsonPath("$.featuredProject.teamId").value(nullValue()))
                .andExpect(jsonPath("$.featuredProject.departmentId").value(nullValue()))
                .andExpect(jsonPath("$.projects[0].team").value(nullValue()))
                .andExpect(jsonPath("$.projects[0].teamId").value(nullValue()))
                .andExpect(jsonPath("$.projects[0].departmentId").value(nullValue()))
                .andExpect(jsonPath("$.projects[0].departmentName").value(nullValue()));
    }

    @Test
    @DisplayName("ORGANIZATION /api/projects/options and /api/projects/data keep departments, teams, and owner role unchanged")
    void organizationProjectOptionsAndDataUnchanged() throws Exception {
        MockMvc mockMvc = buildMockMvc();
        MockHttpSession session = registerOrg(mockMvc, "pp-org");

        MvcResult deptRes = mockMvc.perform(post("/api/departments").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Eng Dept\",\"code\":\"ENG\",\"description\":\"Engineering\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String deptId = mapper.readTree(deptRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/projects/options").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.departments.length()").value(1))
                .andExpect(jsonPath("$.owners[0].role").value("OWNER"));

        mockMvc.perform(post("/api/projects").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Org App",
                                  "description": "Org project",
                                  "departmentId": "%s"
                                }
                                """.formatted(deptId)))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/projects/data").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projects[0].departmentId").value(deptId))
                .andExpect(jsonPath("$.projects[0].departmentName").value("Eng Dept"));
    }
}
